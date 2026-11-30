package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;

import java.util.Map;
import java.util.UUID;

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
class SallesDuLieuHttpTest {

	private static final String SALLES = "/api/salles";
	private static final String SOIREES = "/api/soirees";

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
	void lInscriptionFournitUneSalleParDefautUtiliseePourCreerUneSoiree() throws Exception {
		JsonNode commune = salles().get(0);
		assertThat(commune.path("nom").asString()).isEqualTo("Salle commune");
		verifierSalle(creerSoiree(null), commune);
	}

	@Test
	void uneSalleEstDeclareeRenommeeEtChoisiePourUneSoiree() throws Exception {
		String salleId = declarer("  Box 1  ").path("id").asString();
		assertThat(salles().get(1).path("nom").asString()).isEqualTo("Box 1");
		String route = SALLES + "/" + salleId;
		JsonNode salle = envoyer(PATCH, route, Map.of("nom", "Box du fond"), "renommerSalle", 200);
		assertThat(salle.path("id").asString()).isEqualTo(salleId);
		assertThat(salle.path("nom").asString()).isEqualTo("Box du fond");
		verifierSalle(creerSoiree(salleId), salle);
		assertThat(envoyer(GET, SOIREES, null, "listerSoirees", 200).path("soirees").get(0).path("salle"))
				.isEqualTo(salle);
	}

	@Test
	void uneSalleDUnAutreLieuEstInvisibleEtInutilisable() throws Exception {
		JsonNode autreSalle = declarer("Box privée");
		String id = autreSalle.path("id").asString();
		session = SessionAnimateurHttp.ouvrir(port, json);
		assertThat(salles().valueStream().toList()).doesNotContain(autreSalle);
		assertCode(envoyer(PATCH, SALLES + "/" + id, Map.of("nom", "Intrusion"), "renommerSalle", 404),
				"RESSOURCE_INTROUVABLE");
		assertCode(envoyer(DELETE, SALLES + "/" + id, null, "retirerSalle", 404), "RESSOURCE_INTROUVABLE");
		assertCode(envoyer(POST, SOIREES, creation(id), "creerSoiree", 404), "RESSOURCE_INTROUVABLE");
	}

	@Test
	void retirerLaSalleParDefautFaitDeLaSuivanteLaSalleParDefaut() throws Exception {
		JsonNode commune = salles().get(0);
		JsonNode box = declarer("Box 1");
		String route = SALLES + "/" + commune.path("id").asString();
		envoyer(DELETE, route, null, "retirerSalle", 204);
		assertThat(salles().valueStream().toList()).containsExactly(box);
		assertCode(envoyer(DELETE, route, null, "retirerSalle", 404), "RESSOURCE_INTROUVABLE");
		assertCode(envoyer(DELETE, SALLES + "/" + box.path("id").asString(), null, "retirerSalle", 409),
				"DERNIERE_SALLE");
		verifierSalle(creerSoiree(null), box);
	}

	@Test
	void leRetraitCompteLesSoireesEnPreparationDansLaSalle() throws Exception {
		String salleId = declarer("Box 1").path("id").asString();
		String autreSalleId = salles().get(0).path("id").asString();
		creerSoiree(autreSalleId);
		creerSoiree(salleId);
		creerSoiree(salleId);

		JsonNode probleme = envoyer(DELETE, SALLES + "/" + salleId, null, "retirerSalle", 409);
		assertCode(probleme, "SALLE_OCCUPEE");
		assertThat(probleme.path("detail").asString()).isEqualTo("2 Soirées sont en préparation dans cette Salle.");
		assertThat(salles()).hasSize(2);
	}

	@Test
	void uneSecondeSoireeAttendQueSaSalleSeLiberePourOuvrir() throws Exception {
		String salleId = declarer("Box 1").path("id").asString();
		String premiere = SOIREES + "/" + creerSoiree(salleId).path("id").asString();
		String seconde = SOIREES + "/" + creerSoiree(salleId).path("id").asString();
		String autre = SOIREES + "/" + creerSoiree(null).path("id").asString();
		envoyer(POST, premiere + "/manches", Map.of("mode", "KARAOKE", "reglages", Map.of()), "ajouterManche", 201);
		String code = envoyer(POST, premiere + "/ouverture", null, "ouvrirSoiree", 200).path("codeAcces").asString();

		assertCode(envoyer(POST, seconde + "/ouverture", null, "ouvrirSoiree", 409), "SALLE_OCCUPEE");
		assertThat(envoyer(POST, premiere + "/ouverture", null, "ouvrirSoiree", 200).path("codeAcces").asString())
				.isEqualTo(code);
		envoyer(POST, autre + "/ouverture", null, "ouvrirSoiree", 200);
		envoyer(POST, premiere + "/commandes", Map.of("action", "LANCER"), "piloterSoiree", 200);
		assertCode(envoyer(POST, seconde + "/ouverture", null, "ouvrirSoiree", 409), "SALLE_OCCUPEE");
		JsonNode preparation = envoyer(GET, seconde, null, "consulterSoiree", 200);
		assertThat(preparation.path("etat").asString()).isEqualTo("PREPARATION");
		assertThat(preparation.path("codeAcces").isNull()).isTrue();

		envoyer(POST, premiere + "/commandes", Map.of("action", "TERMINER"), "piloterSoiree", 200);
		envoyer(POST, seconde + "/ouverture", null, "ouvrirSoiree", 200);
	}

	@Test
	void uneSalleOccupeeNePeutEtreRetireeQuApresLaSoiree() throws Exception {
		String salleId = declarer("Box 1").path("id").asString();
		String soireeId = creerSoiree(salleId).path("id").asString();
		String routeSoiree = SOIREES + "/" + soireeId;
		String routeSalle = SALLES + "/" + salleId;
		envoyer(POST, routeSoiree + "/manches", Map.of("mode", "KARAOKE", "reglages", Map.of()), "ajouterManche", 201);
		envoyer(POST, routeSoiree + "/ouverture", null, "ouvrirSoiree", 200);
		assertCode(envoyer(DELETE, routeSalle, null, "retirerSalle", 409), "SALLE_OCCUPEE");
		envoyer(POST, routeSoiree + "/commandes", Map.of("action", "LANCER"), "piloterSoiree", 200);
		assertCode(envoyer(DELETE, routeSalle, null, "retirerSalle", 409), "SALLE_OCCUPEE");
		envoyer(POST, routeSoiree + "/commandes", Map.of("action", "TERMINER"), "piloterSoiree", 200);
		envoyer(DELETE, routeSalle, null, "retirerSalle", 204);
		assertThat(envoyer(GET, routeSoiree, null, "consulterSoiree", 200).path("salle").path("nom").asString())
				.isEqualTo("Box 1");
	}

	@Test
	void lesMutationsExigentUnJetonCsrfEtLaListeUneSession() throws Exception {
		var sansCsrf = new HttpHeaders();
		sansCsrf.set(HttpHeaders.COOKIE, session.cookie());
		String id = salles().get(0).path("id").asString();
		assertCode(envoyer(POST, SALLES, Map.of("nom", "Box 1"), sansCsrf, "declarerSalle", 403), "CSRF_INVALIDE");
		assertCode(envoyer(PATCH, SALLES + "/" + id, Map.of("nom", "Box 1"), sansCsrf, "renommerSalle", 403),
				"CSRF_INVALIDE");
		assertCode(envoyer(DELETE, SALLES + "/" + id, null, sansCsrf, "retirerSalle", 403), "CSRF_INVALIDE");
		assertCode(envoyer(GET, SALLES, null, new HttpHeaders(), "listerSalles", 401), "AUTHENTIFICATION_REQUISE");
	}

	@Test
	void lesNomsManquantsOuVidesSontRefuses() throws Exception {
		assertCode(envoyer(POST, SALLES, Map.of(), "declarerSalle", 400), "REQUETE_INVALIDE");
		assertCode(envoyer(POST, SALLES, Map.of("nom", " "), "declarerSalle", 422), "DONNEES_INVALIDES");
	}

	private void verifierSalle(JsonNode soiree, JsonNode salle) throws Exception {
		assertThat(soiree.path("salle")).isEqualTo(salle);
		assertThat(envoyer(GET, SOIREES + "/" + soiree.path("id").asString(), null, "consulterSoiree", 200)
				.path("salle")).isEqualTo(salle);
	}

	private JsonNode salles() throws Exception {
		return envoyer(GET, SALLES, null, "listerSalles", 200).path("salles");
	}

	private JsonNode declarer(String nom) throws Exception {
		return envoyer(POST, SALLES, Map.of("nom", nom), "declarerSalle", 201);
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
}
