package fr.croustyquizz.soiree;

import static fr.croustyquizz.Attentes.PLAFOND;
import static fr.croustyquizz.Attentes.PLAFOND_SECONDES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.apache.tomcat.websocket.WsWebSocketContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.RegistreServicesDeManche;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Exclusion d'un Joueur par l'Animateur (#11), de la commande à la Manette qui ne peut plus revenir. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class ExclusionHttpTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoSpyBean
	private RegistreServicesDeManche manches;

	private SessionAnimateurHttp animateur;
	private final WsWebSocketContainer conteneur = new WsWebSocketContainer();
	private final SimpleAsyncTaskExecutor executeur = new SimpleAsyncTaskExecutor("exclusion-test-");
	private final List<WebSocketStompClient> clients = new ArrayList<>();

	@BeforeEach
	void connecterLAnimateur() throws Exception {
		animateur = SessionAnimateurHttp.ouvrir(port, json);
	}

	@AfterEach
	void toutFermer() {
		clients.forEach(WebSocketStompClient::stop);
		clients.clear();
		executeur.close();
		jdbc.update("delete from tempsreel_delegation");
		jdbc.update("delete from acces_ecran");
		jdbc.update("delete from joueur");
		jdbc.update("delete from soiree");
	}

	@Test
	void lAnimateurExclutUnJoueurQuiDisparaitEtPerdSaDelegation() throws Exception {
		JsonNode soiree = soireeOuverte();
		String soireeId = soiree.path("id").asString();
		JsonNode lea = rejoindre(soiree.path("codeAcces").asString(), "Léa", null);
		JsonNode tom = rejoindre(soiree.path("codeAcces").asString(), "Tom", null);
		String tomId = tom.at("/joueur/id").asString();
		var delegation = envoyer(HttpMethod.PUT, "/api/soirees/" + soireeId + "/delegations/" + tomId,
				Map.of("pouvoirs", List.of("PHOTOS")), null);
		assertThat(delegation.getStatusCode().value()).isEqualTo(200);

		var exclusion = exclure(soireeId, tomId, null);
		ContratApi.verifier(CONTRAT, "exclureJoueur", exclusion);
		assertThat(exclusion.getStatusCode().value()).isEqualTo(204);

		JsonNode console = json.readTree(envoyer(HttpMethod.GET, "/api/soirees/" + soireeId + "/etat/console", null, null)
				.getBody()).path("vue");
		assertThat(console.path("joueurs").valueStream().map(joueur -> joueur.path("id").asString()))
				.containsExactly(lea.at("/joueur/id").asString());
		assertThat(jdbc.queryForObject("select count(*) from tempsreel_delegation", Integer.class)).isZero();
		verify(manches).retirerJoueurParti(UUID.fromString(soireeId), UUID.fromString(tomId));

		// Réglée par valeur : une Exclusion répétée réussit sans publier, et relance le retrait des Manches, idempotent.
		var repetee = exclure(soireeId, tomId, null);
		ContratApi.verifier(CONTRAT, "exclureJoueur", repetee);
		assertThat(repetee.getStatusCode().value()).isEqualTo(204);
		verify(manches, times(2)).retirerJoueurParti(UUID.fromString(soireeId), UUID.fromString(tomId));
	}

	@Test
	void laManetteExclueEstDeconnecteeEtNePeutRevenirNiSeReconnecter() throws Exception {
		JsonNode soiree = soireeOuverte();
		String soireeId = soiree.path("id").asString();
		String code = soiree.path("codeAcces").asString();
		JsonNode lea = rejoindre(code, "Léa", null);
		JsonNode tom = rejoindre(code, "Tom", null);
		String jetonTom = tom.path("jetonReconnexion").asString();
		StompSession connexion = connecter(jetonTom);

		assertThat(exclure(soireeId, tom.at("/joueur/id").asString(), null).getStatusCode().value()).isEqualTo(204);

		await().atMost(PLAFOND).until(() -> !connexion.isConnected());
		StompHeaders refus = refusDeConnexion(jetonTom);
		assertThat(refus.getFirst("code")).isEqualTo("JOUEUR_EXCLU");
		assertThat(refus.getFirst("message")).isEqualTo(JoueurExclu.MOTIF);

		// Depuis la même Manette, un autre pseudo ne fait pas revenir le Joueur exclu.
		var retour = envoyer(HttpMethod.POST, "/api/soirees/rejoindre", Map.of("codeAcces", code, "pseudo", "Thomas"),
				jetonTom);
		ContratApi.verifier(CONTRAT, "rejoindreSoiree", retour);
		assertThat(retour.getStatusCode().value()).isEqualTo(403);
		assertThat(json.readTree(retour.getBody()).path("code").asString()).isEqualTo("JOUEUR_EXCLU");

		// Le jeton d'un Joueur présent ne rejoint rien de lui-même : l'arrivée suit son code et son pseudo.
		var autreManette = envoyer(HttpMethod.POST, "/api/soirees/rejoindre", Map.of("codeAcces", code, "pseudo", "Nina"),
				lea.path("jetonReconnexion").asString());
		ContratApi.verifier(CONTRAT, "rejoindreSoiree", autreManette);
		assertThat(autreManette.getStatusCode().value()).isEqualTo(201);
		assertThat(json.readTree(autreManette.getBody()).at("/joueur/pseudo").asString()).isEqualTo("Nina");
	}

	@Test
	void lExclusionResteALAnimateurDUneSoireeOuverteOuEnCours() throws Exception {
		JsonNode soiree = soireeOuverte();
		String soireeId = soiree.path("id").asString();
		JsonNode lea = rejoindre(soiree.path("codeAcces").asString(), "Léa", null);
		JsonNode tom = rejoindre(soiree.path("codeAcces").asString(), "Tom", null);
		String tomId = tom.at("/joueur/id").asString();

		var parUnJoueur = exclure(soireeId, tomId, lea.path("jetonReconnexion").asString());
		ContratApi.verifier(CONTRAT, "exclureJoueur", parUnJoueur);
		assertThat(parUnJoueur.getStatusCode().value()).isEqualTo(403);

		var inconnu = exclure(soireeId, UUID.randomUUID().toString(), null);
		ContratApi.verifier(CONTRAT, "exclureJoueur", inconnu);
		assertThat(inconnu.getStatusCode().value()).isEqualTo(404);

		jdbc.update("update soiree set etat = 'TERMINEE' where id = ?::uuid", soireeId);
		var terminee = exclure(soireeId, tomId, null);
		ContratApi.verifier(CONTRAT, "exclureJoueur", terminee);
		assertThat(terminee.getStatusCode().value()).isEqualTo(409);
		assertThat(jdbc.queryForObject("select exclu from joueur where id = ?::uuid", Boolean.class, tomId)).isFalse();
	}

	private ResponseEntity<String> exclure(String soireeId, String joueurId, String jeton) {
		return envoyer(HttpMethod.PUT, "/api/soirees/" + soireeId + "/exclusions/" + joueurId, null, jeton);
	}

	private StompSession connecter(String jeton) throws Exception {
		return client().connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), bearer(jeton),
				new StompSessionHandlerAdapter() {
				}).get(PLAFOND_SECONDES, TimeUnit.SECONDS);
	}

	/** Trame ERROR reçue par un CONNECT refusé, avant toute connexion établie. */
	private StompHeaders refusDeConnexion(String jeton) throws InterruptedException {
		BlockingQueue<StompHeaders> erreurs = new ArrayBlockingQueue<>(1);
		client().connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), bearer(jeton),
				new StompSessionHandlerAdapter() {
					@Override
					public Type getPayloadType(StompHeaders entetes) {
						return byte[].class;
					}

					@Override
					public void handleFrame(StompHeaders entetes, Object contenu) {
						erreurs.offer(entetes);
					}
				});
		StompHeaders refus = erreurs.poll(PLAFOND_SECONDES, TimeUnit.SECONDS);
		assertThat(refus).as("trame ERROR du CONNECT refusé").isNotNull();
		return refus;
	}

	private WebSocketStompClient client() {
		StandardWebSocketClient webSocket = new StandardWebSocketClient(conteneur);
		webSocket.setTaskExecutor(executeur);
		WebSocketStompClient client = new WebSocketStompClient(webSocket);
		clients.add(client);
		client.setMessageConverter(new JacksonJsonMessageConverter());
		return client;
	}

	private static StompHeaders bearer(String jeton) {
		StompHeaders entetes = new StompHeaders();
		entetes.set("Authorization", "Bearer " + jeton);
		return entetes;
	}

	private JsonNode soireeOuverte() {
		String id = json.readTree(envoyer(HttpMethod.POST, "/api/soirees",
				Map.of("titre", "Quiz du jeudi", "format", "SOLO", "pilotage", "MANUEL"), null).getBody())
				.path("id").asString();
		return json.readTree(envoyer(HttpMethod.POST, "/api/soirees/" + id + "/ouverture", null, null).getBody());
	}

	private JsonNode rejoindre(String code, String pseudo, String jeton) {
		var reponse = envoyer(HttpMethod.POST, "/api/soirees/rejoindre", Map.of("codeAcces", code, "pseudo", pseudo),
				jeton);
		assertThat(reponse.getStatusCode().value()).as("arrivée de " + pseudo).isEqualTo(201);
		return json.readTree(reponse.getBody());
	}

	/** Sans jeton, la requête part avec la session de l'Animateur ; une arrivée n'en porte aucune. */
	private ResponseEntity<String> envoyer(HttpMethod methode, String route, Object corps, String jeton) {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
		if (jeton != null) {
			requete.header("Authorization", "Bearer " + jeton);
		} else if (!route.endsWith("/rejoindre")) {
			requete.headers(entetes -> entetes.addAll(animateur.entetes()));
		}
		if (route.endsWith("/ouverture")) {
			requete.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		return requete.retrieve().onStatus(statut -> statut.isError(), (demande, reponse) -> { })
				.toEntity(String.class);
	}

}
