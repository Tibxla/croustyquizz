package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.karaoke.Chanson;
import fr.croustyquizz.karaoke.ContenuKaraoke;
import fr.croustyquizz.karaoke.EtatParoles;
import fr.croustyquizz.karaoke.IdentifiantsChanson;
import fr.croustyquizz.karaoke.LigneParoles;
import fr.croustyquizz.karaoke.SourceDeParoles;
import fr.croustyquizz.tempsreel.RegistreAbonnements;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LibreServiceHttpTest {
	@LocalServerPort private int port;
	@Autowired private JsonMapper json;
	@Autowired private RegistreAbonnements abonnements;
	@MockitoBean private SourceDeParoles paroles;
	private SessionAnimateurHttp animateur;
	private RestClient client;

	@BeforeEach
	void ouvrirUneSession() throws Exception {
		animateur = SessionAnimateurHttp.ouvrir(port, json);
		client = RestClient.create("http://localhost:" + port);
	}

	@Test
	void creeEtRelitUneSoireeEnLibreService() throws Exception {
		var soiree = creer("LIBRE_SERVICE");
		var description = envoyer("consulterSoiree", HttpMethod.GET, route(soiree.path("id").asString()),
				animateur.entetes(), null, 200);
		assertThat(description.path("pilotage").asString()).isEqualTo("LIBRE_SERVICE");
	}

	@Test
	void deuxJoueursVisantLaMemeMancheNeDemarrentQuUneManche() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		var tom = rejoindre(chemin, "Tom");
		String premiere = ajouter(chemin, lea);
		String suivante = ajouter(chemin, tom);
		String derniere = ajouter(chemin, tom);
		piloter(chemin, lea, "LANCER", premiere, 200);
		intervenir(chemin, premiere, lea, Map.of("action", "TERMINER"), 200);
		var entreManches = manette(chemin, lea);
		assertThat(entreManches.path("transitionManche").isNull()).isTrue();
		assertThat(entreManches.at("/libreService/prochaineMancheId").asString()).isEqualTo(suivante);

		var depart = new CountDownLatch(1);
		try (var executeur = Executors.newVirtualThreadPerTaskExecutor()) {
			var envoiLea = executeur.submit(() -> {
				assertThat(depart.await(5, TimeUnit.SECONDS)).isTrue();
				return piloter(chemin, lea, "MANCHE_SUIVANTE", suivante, 0);
			});
			var envoiTom = executeur.submit(() -> {
				assertThat(depart.await(5, TimeUnit.SECONDS)).isTrue();
				return piloter(chemin, tom, "MANCHE_SUIVANTE", suivante, 0);
			});
			depart.countDown();
			var resultats = List.of(envoiLea.get(5, TimeUnit.SECONDS), envoiTom.get(5, TimeUnit.SECONDS));
			assertThat(resultats).filteredOn(recu -> recu.has("envoiId")).hasSize(1);
			assertThat(resultats).filteredOn(refus -> "COMMANDE_PERIMEE".equals(refus.path("code").asString())).hasSize(1);
		}
		var vue = manette(chemin, lea);
		assertThat(vue.at("/mancheActive/id").asString()).isEqualTo(suivante);
		assertThat(vue.at("/libreService/prochaineMancheId").asString()).isEqualTo(derniere);
	}

	@Test
	void annonceLeJoueurQuiLancePuisCeluiQuiPasseDansLeFluxSalle() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		var tom = rejoindre(chemin, "Tom");
		String manche = ajouter(chemin, lea);
		String soiree = chemin.substring(chemin.lastIndexOf('/') + 1);
		var reception = new TramesStomp();
		try (var transport = HttpClient.newHttpClient()) {
			var socket = abonnerSalle(transport, lea, soiree, reception);
			try {
				piloter(chemin, lea, "LANCER", manche, 200);
				verifierAnnonce(reception.message(json), "manche-demarree", "Léa", "LANCER_MANCHE");
				var chanson = new Chanson(IdentifiantsChanson.encoder(315), 315L, "Le dernier métro", "Les Néons",
						null, 90_000L, EtatParoles.SYNCHRONISEES);
				when(paroles.charger(315)).thenReturn(Optional.of(new ContenuKaraoke(chanson, List.of(new LigneParoles(0, "Sur le quai")))));
				envoyer("inscrirePassage", HttpMethod.POST, chemin + "/manches/" + manche + "/passages", lea,
						Map.of("envoiId", UUID.randomUUID(), "chansonId", chanson.chansonId()), 201);
				assertThat(reception.message(json).path("type").asString()).isEqualTo("passage-appele");
				String etape = manette(chemin, tom).at("/karaoke/courant/etapeId").asString();
				assertThat(etape).isNotBlank();
				var passer = Map.of("action", "PASSER_ETAPE", "etapeId", etape);
				intervenir(chemin, manche, tom, passer, 200);
				verifierAnnonce(reception.message(json), "passage-saute", "Tom", "PASSER_PASSAGE");
				assertThat(intervenir(chemin, manche, lea, passer, 409).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
				assertThat(envoyer("retrouverEtatSalle", HttpMethod.GET, chemin + "/etat/salle", lea, null, 200)
						.at("/vue/annoncePilotage").isMissingNode()).isTrue();
			} finally {
				socket.abort();
			}
		}
	}

	@Test
	void ajoutePendantLaSoireeEtRejoueLesRecusDesMemesGestes() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		String premiere = ajouter(chemin, lea);
		piloter(chemin, lea, "LANCER", premiere, 200);
		var avecCle = avecCle(lea);
		var ajout = Map.of("mode", "KARAOKE");
		var recu = envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle, ajout, 201);
		assertThat(recu.at("/reglages/limitePassagesEnAttente").asInt()).isBetween(1, 20);
		assertThat(envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle, ajout, 201)).isEqualTo(recu);
		var couper = Map.of("etat", "COUPEE", "etatAttendu", "JOUE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle, couper, 200)
				.path("etat").asString()).isEqualTo("COUPEE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle, couper, 200)
				.path("etat").asString()).isEqualTo("COUPEE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle(lea), couper, 409)
				.path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
		assertThat(manette(chemin, lea).at("/libreService/musiqueAttente").asString()).isEqualTo("COUPEE");
		intervenir(chemin, premiere, animateur.entetes(), Map.of("action", "METTRE_EN_PAUSE"), 200);
		intervenir(chemin, premiere, lea, Map.of("action", "REPRENDRE"), 200);
		intervenir(chemin, premiere, lea, Map.of("action", "TERMINER"), 200);
		String seconde = recu.path("id").asString();
		piloter(chemin, lea, "MANCHE_SUIVANTE", seconde, 200);
		intervenir(chemin, seconde, lea, Map.of("action", "TERMINER"), 200);
		assertThat(piloter(chemin, lea, "MANCHE_SUIVANTE", seconde, 409).path("code").asString())
				.isEqualTo("COMMANDE_PERIMEE");
		assertThat(manette(chemin, lea).at("/soiree/etat").asString()).isEqualTo("EN_COURS");
		piloter(chemin, animateur.entetes(), "TERMINER", null, 200);
	}

	@Test
	void refuseLePilotageEnManuelEtReserveLaFinEtLeRetraitALAnimateur() throws Exception {
		String manuel = preparer("MANUEL");
		var joueur = rejoindre(manuel, "Léa");
		assertThat(piloter(manuel, joueur, "LANCER", UUID.randomUUID().toString(), 403).path("code").asString())
				.isEqualTo("ACCES_REFUSE");
		assertThat(envoyer("ajouterManche", HttpMethod.POST, manuel + "/manches", avecCle(joueur), Map.of("mode", "KARAOKE"), 403)
				.path("code").asString()).isEqualTo("ACCES_REFUSE");
		assertThat(intervenir(manuel, UUID.randomUUID().toString(), joueur, Map.of("action", "TERMINER"), 403)
				.path("code").asString()).isEqualTo("ACCES_REFUSE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, manuel + "/musique-attente", avecCle(joueur),
				Map.of("etat", "COUPEE", "etatAttendu", "JOUE"), 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
		assertThat(manette(manuel, joueur).has("libreService")).isFalse();

		// La Salle par défaut reste occupée par la Soirée manuelle ouverte (SALLE_OCCUPEE) : la box a sa propre Salle.
		String box = envoyer("declarerSalle", HttpMethod.POST, "/api/salles", animateur.entetes(), Map.of("nom", "Box 2"), 201)
				.path("id").asString();
		String libre = preparer("LIBRE_SERVICE", box);
		var lea = rejoindre(libre, "Léa");
		String manche = ajouter(libre, lea);
		assertThat(envoyer("retirerManche", HttpMethod.DELETE, libre + "/manches/" + manche, lea, null, 403)
				.path("code").asString()).isEqualTo("ACCES_REFUSE");
		piloter(libre, lea, "LANCER", manche, 200);
		assertThat(piloter(libre, lea, "TERMINER", null, 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
	}

	private String preparer(String pilotage) throws Exception {
		return preparer(pilotage, null);
	}

	private String preparer(String pilotage, String salleId) throws Exception {
		String chemin = route(creer(pilotage, salleId).path("id").asString());
		envoyer("ouvrirSoiree", HttpMethod.POST, chemin + "/ouverture", avecCle(animateur.entetes()), null, 200);
		return chemin;
	}

	private HttpHeaders rejoindre(String chemin, String pseudo) throws Exception {
		var soiree = envoyer("consulterSoiree", HttpMethod.GET, chemin, animateur.entetes(), null, 200);
		var joueur = envoyer("rejoindreSoiree", HttpMethod.POST, "/api/soirees/rejoindre", new HttpHeaders(),
				Map.of("codeAcces", soiree.path("codeAcces").asString(), "pseudo", pseudo), 201);
		var entetes = new HttpHeaders();
		entetes.setBearerAuth(joueur.path("jetonReconnexion").asString());
		return entetes;
	}

	private String ajouter(String chemin, HttpHeaders joueur) throws Exception {
		return envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle(joueur), Map.of("mode", "KARAOKE"), 201)
				.path("id").asString();
	}

	private JsonNode piloter(String chemin, HttpHeaders acteur, String action, String manche, int statut) throws Exception {
		var corps = manche == null ? Map.of("action", action) : Map.of("action", action, "mancheId", manche);
		return envoyer("piloterSoiree", HttpMethod.POST, chemin + "/commandes", avecCle(acteur), corps, statut);
	}

	private JsonNode intervenir(String chemin, String manche, HttpHeaders acteur, Object corps, int statut) throws Exception {
		return envoyer("piloterManche", HttpMethod.POST, chemin + "/manches/" + manche + "/commandes", avecCle(acteur), corps, statut);
	}

	private JsonNode manette(String chemin, HttpHeaders joueur) throws Exception {
		return envoyer("retrouverEtatManette", HttpMethod.GET, chemin + "/etat/manette", joueur, null, 200).path("vue");
	}

	private static HttpHeaders avecCle(HttpHeaders acteur) {
		var entetes = new HttpHeaders();
		entetes.addAll(acteur);
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		return entetes;
	}

	private WebSocket abonnerSalle(HttpClient transport, HttpHeaders joueur, String soiree, TramesStomp reception)
			throws Exception {
		var socket = transport.newWebSocketBuilder().subprotocols("v12.stomp")
				.buildAsync(URI.create("ws://localhost:" + port + "/ws"), reception).get(5, TimeUnit.SECONDS);
		try {
			socket.sendText("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:"
					+ joueur.getFirst(HttpHeaders.AUTHORIZATION) + "\n\n\0", true).join();
			assertThat(reception.trames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
			UUID id = UUID.randomUUID();
			String canal = "/topic/soirees/" + soiree + "/salle";
			socket.sendText("SUBSCRIBE\nid:" + id + "\ndestination:" + canal + "\n\n\0", true).join();
			await().atMost(Duration.ofSeconds(5)).until(() -> abonnements.estInstalle(id, canal));
			return socket;
		} catch (RuntimeException | AssertionError erreur) {
			socket.abort();
			throw erreur;
		}
	}

	private static void verifierAnnonce(JsonNode evenement, String type, String pseudo, String geste) {
		assertThat(evenement.path("type").asString()).isEqualTo(type);
		var annonce = evenement.at("/donnees/annoncePilotage");
		assertThat(annonce.size()).isEqualTo(2);
		assertThat(annonce.path("pseudo").asString()).isEqualTo(pseudo);
		assertThat(annonce.path("action").asString()).isEqualTo(geste);
	}

	private static final class TramesStomp implements WebSocket.Listener {
		private final LinkedBlockingQueue<String> trames = new LinkedBlockingQueue<>();
		private final StringBuilder tampon = new StringBuilder();

		@Override
		public CompletionStage<?> onText(WebSocket socket, CharSequence fragment, boolean fin) {
			tampon.append(fragment);
			if (fin) {
				trames.add(tampon.toString());
				tampon.setLength(0);
			}
			return WebSocket.Listener.super.onText(socket, fragment, fin);
		}

		JsonNode message(JsonMapper json) throws InterruptedException {
			String trame = trames.poll(5, TimeUnit.SECONDS);
			assertThat(trame).startsWith("MESSAGE\n");
			return json.readTree(trame.substring(trame.indexOf("\n\n") + 2, trame.lastIndexOf('\0')));
		}
	}

	private JsonNode creer(String pilotage) throws Exception {
		return creer(pilotage, null);
	}

	private JsonNode creer(String pilotage, String salleId) throws Exception {
		var description = new HashMap<String, Object>(
				Map.of("titre", "Soirée en box", "format", "SOLO", "pilotage", pilotage));
		if (salleId != null) {
			description.put("salleId", salleId);
		}
		return envoyer("creerSoiree", HttpMethod.POST, "/api/soirees", animateur.entetes(), description, 201);
	}

	private JsonNode envoyer(String operation, HttpMethod methode, String chemin, HttpHeaders entetes,
			Object corps, int statut) throws Exception {
		var requete = client.method(methode).uri(chemin).headers(valeurs -> valeurs.addAll(entetes));
		if (corps != null) {
			requete.body(corps);
		}
		var reponse = requete.retrieve().onStatus(code -> code.isError(), (demande, resultat) -> { }).toEntity(String.class);
		ContratApi.verifier("docs/api/openapi.yaml", operation, reponse);
		if (statut == 0) {
			assertThat(reponse.getStatusCode().value()).as(operation).isIn(200, 409);
		} else {
			assertThat(reponse.getStatusCode().value()).as(operation).isEqualTo(statut);
		}
		return json.readTree(reponse.getBody());
	}

	private static String route(String soireeId) {
		return "/api/soirees/" + soireeId;
	}
}
