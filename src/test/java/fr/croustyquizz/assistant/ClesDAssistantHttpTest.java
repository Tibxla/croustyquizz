package fr.croustyquizz.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.HorlogeFactice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ClesDAssistantHttpTest.Temps.class})
class ClesDAssistantHttpTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";
	private static final String CLES = "/api/assistant/cles";
	private static final String MCP = "/mcp";
	private static final String LISTER = "listerClesDAssistant";
	private static final String GENERER = "genererCleDAssistant";
	private static final String REVOQUER = "revoquerCleDAssistant";
	private static final Instant DEPART = Instant.parse("2026-11-30T18:00:30Z");

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private HorlogeFactice horloge;

	@TestConfiguration(proxyBeanMethods = false)
	static class Temps {
		@Bean
		@Primary
		HorlogeFactice horlogeDesCles() {
			return new HorlogeFactice(DEPART);
		}
	}

	@Test
	void unAnimateurGenereUneCleQueToutAnimateurDuLieuVoitSansSecretEtRevoque() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var tom = rejoindreLeLieu(rayen);
		var autreLieu = SessionAnimateurHttp.ouvrir(port, json);

		var reponse = generer(rayen, "  Claude de Rayen  ");
		var generee = verifier(GENERER, 201, reponse);
		String cle = generee.path("cle").asString();
		var fiche = generee.path("fiche");
		assertThat(reponse.getHeaders().getLocation()).hasToString(CLES + "/" + fiche.path("id").asString());
		assertThat(fiche.path("nom").asString()).isEqualTo("Claude de Rayen");
		assertThat(fiche.path("prefixe").asString()).isEqualTo(cle.substring(0, 6));
		assertThat(fiche.path("creePar").asString()).isEqualTo("Camille");
		assertThat(fiche.path("creeeLe").asString()).isEqualTo("2026-11-30T18:00:30Z");
		assertThat(fiche.path("derniereUtilisation").isNull()).isTrue();

		var vueParTom = verifier(LISTER, 200, lister(tom));
		assertThat(vueParTom.path("cles")).hasSize(1);
		assertThat(vueParTom.path("cles").get(0)).isEqualTo(fiche);
		assertThat(vueParTom.toString()).doesNotContain(cle);
		assertThat(verifier(LISTER, 200, lister(autreLieu)).path("cles")).isEmpty();

		String id = fiche.path("id").asString();
		verifierRefus(REVOQUER, 404, "RESSOURCE_INTROUVABLE", revoquer(autreLieu, id));
		verifier(REVOQUER, 204, revoquer(tom, id));
		assertThat(verifier(LISTER, 200, lister(rayen)).path("cles")).isEmpty();
		verifierRefus(REVOQUER, 404, "RESSOURCE_INTROUVABLE", revoquer(rayen, id));
	}

	@Test
	void refuseUnNomInvalideEtPlafonneAVingtClesParLieu() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		verifierRefus(GENERER, 422, "DONNEES_INVALIDES", generer(rayen, "   "));
		verifierRefus(GENERER, 422, "DONNEES_INVALIDES", generer(rayen, "x".repeat(61)));
		verifierRefus(GENERER, 400, "REQUETE_INVALIDE", envoyer(HttpMethod.POST, CLES, rayen.entetes(), Map.of()));
		verifier(GENERER, 201, generer(rayen, "x".repeat(60)));
		for (int numero = 2; numero <= 20; numero++) {
			verifier(GENERER, 201, generer(rayen, "Assistant " + numero));
		}
		verifierRefus(GENERER, 409, "LIMITE_ATTEINTE", generer(rayen, "Assistant 21"));
		assertThat(verifier(LISTER, 200, lister(rayen)).path("cles")).hasSize(20);
		verifier(GENERER, 201, generer(SessionAnimateurHttp.ouvrir(port, json), "Assistant 21"));
	}

	@Test
	void exigeLaSessionEtLeCsrfPourGererLesCles() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		verifierRefus(LISTER, 401, "AUTHENTIFICATION_REQUISE", envoyer(HttpMethod.GET, CLES, HttpHeaders.EMPTY, null));
		var sansCsrf = new HttpHeaders();
		sansCsrf.set(HttpHeaders.COOKIE, rayen.cookie());
		verifierRefus(GENERER, 403, "CSRF_INVALIDE", envoyer(HttpMethod.POST, CLES, sansCsrf, Map.of("nom", "Claude")));
		assertThat(verifier(LISTER, 200, lister(rayen)).path("cles")).isEmpty();
	}

	@Test
	void leServeurMcpNAccepteQueLesClesValidesEtNoteLeurDerniereUtilisation() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var generee = verifier(GENERER, 201, generer(rayen, "Claude de Rayen")).path("cle").asString();

		verifierRefusMcp(envoyer(HttpMethod.POST, MCP, HttpHeaders.EMPTY, Map.of()));
		verifierRefusMcp(envoyer(HttpMethod.POST, MCP, rayen.entetes(), Map.of()));
		verifierRefusMcp(envoyer(HttpMethod.POST, MCP, bearer("A".repeat(43)), Map.of()));
		verifierRefusMcp(envoyer(HttpMethod.POST, MCP, bearer("pas une clé"), Map.of()));

		horloge.avancer(Duration.ofMinutes(12));
		assertThat(envoyer(HttpMethod.POST, MCP, bearer(generee), Map.of()).getStatusCode().value()).isNotEqualTo(401);
		var fiche = verifier(LISTER, 200, lister(rayen)).path("cles").get(0);
		assertThat(fiche.path("derniereUtilisation").asString()).isEqualTo("2026-11-30T18:12:00Z");

		String id = fiche.path("id").asString();
		verifier(REVOQUER, 204, revoquer(rayen, id));
		verifierRefusMcp(envoyer(HttpMethod.POST, MCP, bearer(generee), Map.of()));
	}

	@Test
	void uneCleDAssistantNOuvreAucuneRouteDeLApi() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var cle = verifier(GENERER, 201, generer(rayen, "Claude de Rayen")).path("cle").asString();
		assertThat(envoyer(HttpMethod.GET, CLES, bearer(cle), null).getStatusCode().value()).isEqualTo(401);
		assertThat(envoyer(HttpMethod.GET, "/api/soirees", bearer(cle), null).getStatusCode().value()).isEqualTo(401);
		assertThat(envoyer(HttpMethod.POST, "/api/soirees", bearer(cle),
				Map.of("titre", "Quiz", "format", "SOLO", "pilotage", "MANUEL")).getStatusCode().value()).isEqualTo(401);
	}

	private SessionAnimateurHttp rejoindreLeLieu(SessionAnimateurHttp invitant) throws Exception {
		var invitation = envoyer(HttpMethod.POST, "/api/animateurs/invitations", invitant.entetes(),
				Map.of("email", java.util.UUID.randomUUID() + "@exemple.test"));
		String cle = json.readTree(invitation.getBody()).path("cle").asString();
		var csrf = client().get().uri("/api/csrf").retrieve().toEntity(String.class);
		var anonyme = new SessionAnimateurHttp(cookie(csrf), json.readTree(csrf.getBody()).path("token").asString());
		var acceptation = envoyer(HttpMethod.POST, "/api/animateurs/invitations/acceptation", anonyme.entetes(),
				Map.of("cle", cle, "nom", "Tom", "motDePasse", "un mot de passe de test"));
		assertThat(acceptation.getStatusCode().value()).isEqualTo(201);
		String session = cookie(acceptation);
		var renouvellement = client().get().uri("/api/csrf").header(HttpHeaders.COOKIE, session)
				.retrieve().toEntity(String.class);
		return new SessionAnimateurHttp(session, json.readTree(renouvellement.getBody()).path("token").asString());
	}

	private ResponseEntity<String> generer(SessionAnimateurHttp session, String nom) {
		return envoyer(HttpMethod.POST, CLES, session.entetes(), Map.of("nom", nom));
	}

	private ResponseEntity<String> lister(SessionAnimateurHttp session) {
		return envoyer(HttpMethod.GET, CLES, session.entetes(), null);
	}

	private ResponseEntity<String> revoquer(SessionAnimateurHttp session, String id) {
		return envoyer(HttpMethod.DELETE, CLES + "/" + id, session.entetes(), null);
	}

	private static HttpHeaders bearer(String cle) {
		var entetes = new HttpHeaders();
		entetes.setBearerAuth(cle);
		return entetes;
	}

	private ResponseEntity<String> envoyer(HttpMethod methode, String route, HttpHeaders entetes, Object corps) {
		var requete = client().method(methode).uri(route).headers(copie -> copie.addAll(entetes));
		if (corps != null) {
			requete = requete.body(corps);
		}
		return requete.retrieve().onStatus(HttpStatusCode::isError, (demande, reponse) -> { }).toEntity(String.class);
	}

	private RestClient client() {
		return RestClient.create("http://localhost:" + port);
	}

	private JsonNode verifier(String operation, int statut, ResponseEntity<String> reponse) throws Exception {
		assertThat(reponse.getStatusCode().value()).as(operation + " : " + reponse.getBody()).isEqualTo(statut);
		ContratApi.verifier(CONTRAT, operation, reponse);
		assertThat(reponse.getHeaders().getCacheControl()).isEqualTo("no-store");
		return reponse.getBody() == null ? json.nullNode() : json.readTree(reponse.getBody());
	}

	private void verifierRefus(String operation, int statut, String code, ResponseEntity<String> reponse) throws Exception {
		assertThat(verifier(operation, statut, reponse).path("code").asString()).isEqualTo(code);
	}

	private void verifierRefusMcp(ResponseEntity<String> reponse) throws Exception {
		assertThat(reponse.getStatusCode().value()).as(reponse.getBody()).isEqualTo(401);
		assertThat(reponse.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");
		assertThat(reponse.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(json.readTree(reponse.getBody()).path("code").asString()).isEqualTo("AUTHENTIFICATION_REQUISE");
	}

	private static String cookie(ResponseEntity<?> reponse) {
		return reponse.getHeaders().getFirst(HttpHeaders.SET_COOKIE).split(";", 2)[0];
	}
}
