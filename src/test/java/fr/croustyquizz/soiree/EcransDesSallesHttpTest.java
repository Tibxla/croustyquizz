package fr.croustyquizz.soiree;

import static fr.croustyquizz.Attentes.PLAFOND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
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
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class EcransDesSallesHttpTest {

	private static final String SALLES = "/api/salles";
	private static final String SOIREES = "/api/soirees";
	private static final String INSTRUMENTALES = "/freestyle/instrumentales";

	@LocalServerPort
	private int port;
	@Autowired
	private JsonMapper json;
	private SessionAnimateurHttp session;

	@BeforeEach
	void inscrireUnLieu() throws Exception {
		session = SessionAnimateurHttp.ouvrir(port, json);
	}

	@Test
	void installeUneFoisSuitLaSoireeEtRevoqueHttpEtStomp() throws Exception {
		String salleId = salles().get(0).path("id").asString();
		String gestion = SALLES + "/" + salleId + "/ecran";
		String cle = envoyer(POST, gestion + "/appairage", null, "creerAppairageEcranDeSalle", 200)
				.path("cle").asString();
		String jeton = appairer(cle, 200).path("jeton").asString();
		assertCode(appairer(cle, 404), "RESSOURCE_INTROUVABLE");
		assertThat(etatEcran().path("installe").asBoolean()).isTrue();
		assertThat(etatEcran().path("connecte").asBoolean()).isFalse();
		var bearer = new HttpHeaders();
		bearer.setBearerAuth(jeton);
		assertThat(suivre(bearer, 200).path("soireeId").isNull()).isTrue();
		assertThat(etatEcran().path("lecteur").path("sonAutorise").asBoolean()).isTrue();
		assertThat(etatEcran().path("connecte").asBoolean()).isTrue();

		String soiree = ouvrirSoiree(salleId);
		assertThat(suivre(bearer, 200).path("soireeId").asString()).isEqualTo(soiree);
		envoyer(GET, SOIREES + "/" + soiree + "/etat/salle", null, bearer, "retrouverEtatSalle", 200);
		envoyer(GET, SOIREES + "/" + soiree + "/etat/console", null, bearer, "retrouverEtatConsole", 403);
		declarerInstrumentales(soiree, bearer, 200);
		envoyer(POST, SOIREES + "/" + soiree + "/commandes", Map.of("action", "LANCER"), bearer,
				"piloterSoiree", 403);

		try (var client = HttpClient.newHttpClient()) {
			var reception = new TramesStomp();
			var socket = connecter(client, jeton, reception);
			try {
				String canal = "/topic/soirees/" + soiree + "/salle";
				String abonnement = UUID.randomUUID().toString();
				socket.sendText("SUBSCRIBE\nid:" + abonnement + "\ndestination:" + canal + "\n\n\0", true).join();
				var capture = SOIREES + "/" + soiree + "/etat/salle?abonnementId=" + abonnement;
				await().atMost(PLAFOND).until(() -> RestClient.create("http://localhost:" + port)
						.get().uri(capture).header(HttpHeaders.AUTHORIZATION, "Bearer " + jeton)
						.retrieve().onStatus(code -> code.isError(), (demande, refus) -> { })
						.toBodilessEntity().getStatusCode().is2xxSuccessful());
				envoyer(GET, capture, null, bearer, "retrouverEtatSalle", 200);
				envoyer(DELETE, gestion, null, "revoquerEcranDeSalle", 204);
				assertThat(reception.fermeture.get(5, TimeUnit.SECONDS)).isEqualTo(1008);
			} finally {
				socket.abort();
			}
		}
		assertThat(etatEcran().path("installe").asBoolean()).isFalse();
		assertCode(suivre(bearer, 401), "AUTHENTIFICATION_REQUISE");
		envoyer(GET, SOIREES + "/" + soiree + "/etat/salle", null, bearer, "retrouverEtatSalle", 401);
	}

	@Test
	void refuseUneSalleDUnAutreLieuEnHttpEtStomp() throws Exception {
		String salleId = salles().get(0).path("id").asString();
		String gestion = SALLES + "/" + salleId + "/ecran";
		var sansCsrf = new HttpHeaders();
		sansCsrf.set(HttpHeaders.COOKIE, session.cookie());
		envoyer(POST, gestion + "/appairage", null, sansCsrf, "creerAppairageEcranDeSalle", 403);
		String jeton = appairer(envoyer(POST, gestion + "/appairage", null, "creerAppairageEcranDeSalle", 200)
				.path("cle").asString(), 200).path("jeton").asString();
		ouvrirSoiree(salleId);
		session = SessionAnimateurHttp.ouvrir(port, json);
		String autreSoiree = ouvrirSoiree(salles().get(0).path("id").asString());
		envoyer(POST, gestion + "/appairage", null, "creerAppairageEcranDeSalle", 404);
		envoyer(DELETE, gestion, null, "revoquerEcranDeSalle", 404);
		var bearer = new HttpHeaders();
		bearer.setBearerAuth(jeton);
		envoyer(GET, SOIREES + "/" + autreSoiree + "/etat/salle", null, bearer, "retrouverEtatSalle", 404);
		declarerInstrumentales(autreSoiree, bearer, 404);
		try (var client = HttpClient.newHttpClient()) {
			var reception = new TramesStomp();
			var socket = connecter(client, jeton, reception);
			try {
				socket.sendText("SUBSCRIBE\nid:" + UUID.randomUUID()
						+ "\ndestination:/topic/soirees/" + autreSoiree + "/salle\n\n\0", true).join();
				assertThat(reception.fermeture.get(5, TimeUnit.SECONDS)).isEqualTo(1008);
			} finally {
				socket.abort();
			}
		}
	}

	@Test
	void unRemplacementOuLeRetraitInvalideLesAccesPrecedents() throws Exception {
		String salleId = envoyer(POST, SALLES, Map.of("nom", "Salle du piano"), "declarerSalle", 201)
				.path("id").asString();
		String route = SALLES + "/" + salleId;
		String routeAppairage = route + "/ecran/appairage";
		String premiereCle = envoyer(POST, routeAppairage, null, "creerAppairageEcranDeSalle", 200)
				.path("cle").asString();
		var ancien = new HttpHeaders();
		ancien.setBearerAuth(appairer(premiereCle, 200).path("jeton").asString());

		String cleAnnulee = envoyer(POST, routeAppairage, null, "creerAppairageEcranDeSalle", 200)
				.path("cle").asString();
		String nouvelleCle = envoyer(POST, routeAppairage, null, "creerAppairageEcranDeSalle", 200)
				.path("cle").asString();
		appairer(cleAnnulee, 404);
		suivre(ancien, 200);

		var nouveau = new HttpHeaders();
		nouveau.setBearerAuth(appairer(nouvelleCle, 200).path("jeton").asString());
		suivre(ancien, 401);
		suivre(nouveau, 200);
		envoyer(DELETE, route, null, "retirerSalle", 204);
		suivre(nouveau, 401);
	}

	private JsonNode etatEcran() throws Exception {
		return envoyer(GET, SALLES + "/ecrans", null, "listerEcransDesSalles", 200).path("ecrans").get(0);
	}

	@Test
	void laConsoleDuLieuVoitLesIncidentsDesDeuxTypesDEcran() throws Exception {
		String salle = salles().get(0).path("id").asString();
		String soiree = ouvrirSoiree(salle);
		String suivi = SOIREES + "/" + soiree + "/suivi-ecrans";
		String lire = "listerEcransParCleDeSoiree";
		String signaler = "signalerLecteurParCleDeSoiree";
		var informe = Map.of("sonAutorise", false, "sourceMusique", "DOSSIER_DU_LIEU",
				"etatDossier", "ATTENTE_ILLISIBLE", "incidentManche", "AUTRE_LECTEUR_INSTRUMENTALE",
				"instrumentalesDeclarees", 3);
		String cle = envoyer(POST, SOIREES + "/" + soiree + "/acces-ecran", null, "creerAccesEcran", 200)
				.path("cleEcran").asString();
		var parCle = new HttpHeaders();
		parCle.setBearerAuth(cle);
		assertThat(envoyer(GET, suivi, null, lire, 200).path("ecrans").isEmpty()).isTrue();
		envoyer(HttpMethod.PUT, suivi, informe, parCle, signaler, 204);
		envoyer(GET, suivi, null, parCle, lire, 401);
		var lecteur = envoyer(GET, suivi, null, lire, 200).path("ecrans").get(0).path("lecteur");
		assertThat(lecteur).isEqualTo(json.valueToTree(informe));
		var installe = new HttpHeaders();
		String appairage = envoyer(POST, SALLES + "/" + salle + "/ecran/appairage", null, "creerAppairageEcranDeSalle", 200)
				.path("cle").asString();
		installe.setBearerAuth(appairer(appairage, 200).path("jeton").asString());
		envoyer(HttpMethod.PUT, "/api/ecrans-de-salle/suivi", informe, installe, "suivreSalleInstallee", 200);
		assertThat(etatEcran().path("lecteur")).isEqualTo(lecteur);
		envoyer(GET, SALLES + "/ecrans", null, installe, "listerEcransDesSalles", 401);
		envoyer(HttpMethod.PUT, suivi, informe, installe, signaler, 401);
		suivre(installe, 200);
		assertThat(etatEcran().path("lecteur").path("sonAutorise").asBoolean()).isTrue();
		assertThat(etatEcran().path("lecteur").path("incidentManche").isNull()).isTrue();

		session = SessionAnimateurHttp.ouvrir(port, json);
		String autre = ouvrirSoiree(salles().get(0).path("id").asString());
		envoyer(GET, suivi, null, lire, 404);
		envoyer(HttpMethod.PUT, SOIREES + "/" + autre + "/suivi-ecrans", informe, parCle, signaler, 404);
	}

	private JsonNode appairer(String cle, int statut) throws Exception {
		return envoyer(POST, "/api/ecrans-de-salle/appairage", Map.of("cle", cle), new HttpHeaders(),
				"appairerEcranDeSalle", statut);
	}

	private JsonNode suivre(HttpHeaders bearer, int statut) throws Exception {
		return envoyer(HttpMethod.PUT, "/api/ecrans-de-salle/suivi",
				Map.of("sonAutorise", true, "sourceMusique", "BIBLIOTHEQUE_DE_BASE"), bearer,
				"suivreSalleInstallee", statut);
	}

	private void declarerInstrumentales(String soireeId, HttpHeaders bearer, int statut) throws Exception {
		var entetes = new HttpHeaders();
		entetes.addAll(bearer);
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		var fiche = Map.of("instrumentaleId", UUID.randomUUID().toString(), "titre", "Premières lueurs",
				"tempoBpm", 120, "departBeatMs", 0, "dureeMs", 120000);
		envoyer(PUT, SOIREES + "/" + soireeId + INSTRUMENTALES,
				Map.of("lecteurId", UUID.randomUUID().toString(), "instrumentales", List.of(fiche)),
				entetes, "declarerInstrumentales", statut);
	}

	private String ouvrirSoiree(String salleId) throws Exception {
		String soiree = creerSoiree(salleId).path("id").asString();
		envoyer(POST, SOIREES + "/" + soiree + "/ouverture", null, "ouvrirSoiree", 200);
		return soiree;
	}

	private WebSocket connecter(HttpClient client, String jeton, TramesStomp reception)
			throws Exception {
		var socket = client.newWebSocketBuilder().subprotocols("v12.stomp")
				.buildAsync(URI.create("ws://localhost:" + port + "/ws"), reception)
				.get(5, TimeUnit.SECONDS);
		socket.sendText("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer " + jeton + "\n\n\0", true).join();
		assertThat(reception.trames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
		return socket;
	}

	private JsonNode salles() throws Exception {
		return envoyer(GET, SALLES, null, "listerSalles", 200).path("salles");
	}

	private JsonNode creerSoiree(String salleId) throws Exception {
		return envoyer(POST, SOIREES, creation(salleId), "creerSoiree", 201);
	}

	private static Map<String, String> creation(String salleId) {
		return salleId == null ? Map.of("titre", "Quiz du jeudi", "format", "SOLO", "pilotage", "MANUEL")
				: Map.of("titre", "Quiz du jeudi", "format", "SOLO", "pilotage", "MANUEL", "salleId", salleId);
	}

	private JsonNode envoyer(HttpMethod methode, String route, Map<?, ?> corps, String operation, int statut)
			throws Exception {
		return envoyer(methode, route, corps, session.entetes(), operation, statut);
	}

	private JsonNode envoyer(HttpMethod methode, String route, Map<?, ?> corps, HttpHeaders entetes,
			String operation, int statut) throws Exception {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route)
				.headers(envoi -> envoi.addAll(entetes));
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		if (route.endsWith("/ouverture") || route.endsWith("/commandes")) {
			requete.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		var reponse = requete.retrieve().onStatus(code -> code.isError(), (demande, refus) -> { })
				.toEntity(String.class);
		ContratApi.verifier("docs/api/openapi.yaml", operation, reponse);
		assertThat(reponse.getStatusCode().value()).as(operation).isEqualTo(statut);
		assertThat(reponse.getHeaders().getCacheControl()).isEqualTo("no-store");
		return reponse.getBody() == null ? null : json.readTree(reponse.getBody());
	}

	private static void assertCode(JsonNode probleme, String code) {
		assertThat(probleme.path("code").asString()).isEqualTo(code);
	}

	private static final class TramesStomp implements WebSocket.Listener {
		private final LinkedBlockingQueue<String> trames = new LinkedBlockingQueue<>();
		private final CompletableFuture<Integer> fermeture = new CompletableFuture<>();
		private final StringBuilder trame = new StringBuilder();

		@Override
		public CompletionStage<?> onText(WebSocket socket, CharSequence fragment, boolean fin) {
			trame.append(fragment);
			if (fin) {
				trames.add(trame.toString());
				trame.setLength(0);
			}
			return WebSocket.Listener.super.onText(socket, fragment, fin);
		}

		@Override
		public CompletionStage<?> onClose(WebSocket socket, int statut, String raison) {
			fermeture.complete(statut);
			return WebSocket.Listener.super.onClose(socket, statut, raison);
		}
		@Override
		public void onError(WebSocket socket, Throwable erreur) {
			fermeture.completeExceptionally(erreur);
		}

	}
}
