package fr.croustyquizz.quiz;

import static org.assertj.core.api.Assertions.assertThat;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.HorlogeFactice;
import fr.croustyquizz.manche.RegistreDesDeroulements;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Parcours complet d'une Manche de Quiz de trois Questions sur PostgreSQL avec la vraie
 * {@link ConfigurationQuiz} (migrations Flyway, {@link PersistanceQuizJdbc}, {@link SourceDeQuestionsJdbc}),
 * éviction du déroulement et restauration depuis {@code quiz_etat_manche}, et validation {@link ContratApi}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("recette")
@Import({TestcontainersConfiguration.class, QuizPersistancePostgresTest.Environnement.class})
class QuizPersistancePostgresTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";
	private static final String ROUTE_SOIREES = "/api/soirees/";

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private HorlogeFactice horloge;

	@Autowired
	private RegistreDesDeroulements registre;

	@Autowired
	private ServiceQuiz serviceQuiz;

	@Autowired
	private JdbcClient jdbc;

	private SessionAnimateurHttp proprietaire;

	@TestConfiguration(proxyBeanMethods = false)
	static class Environnement {
		@Bean
		@Primary
		HorlogeFactice horlogeDuQuiz() {
			return new HorlogeFactice();
		}
	}

	@BeforeEach
	void connecterLAnimateur() throws Exception {
		proprietaire = SessionAnimateurHttp.ouvrir(port, json);
	}

	@Test
	void joueTroisQuestionsSurPostgresEvinceRestaureEtAttribueLesPoints() throws Exception {
		// 1. Créer une Soirée Solo, ajouter une Manche de Quiz de 3 Questions, ouvrir et lancer
		var creation = envoyer(HttpMethod.POST, "/api/soirees",
				Map.of("titre", "Soirée Quiz Postgres", "format", "SOLO", "pilotage", "MANUEL"), null, null);
		assertThat(creation.getStatusCode().value()).isEqualTo(201);
		String soireeId = json.readTree(creation.getBody()).path("id").asString();

		var ajoutManche = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/manches",
				Map.of("mode", "QUIZ", "reglages", Map.of("nombreEtapes", 3, "tempsParEtapeSecondes", 20)), null, null);
		ContratApi.verifier(CONTRAT, "ajouterManche", ajoutManche);
		assertThat(ajoutManche.getStatusCode().value()).isEqualTo(201);
		String mancheId = json.readTree(ajoutManche.getBody()).path("id").asString();

		var ouverture = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/ouverture", null, null, UUID.randomUUID());
		assertThat(ouverture.getStatusCode().value()).isEqualTo(200);
		String codeAcces = json.readTree(ouverture.getBody()).path("codeAcces").asString();

		var arriveeAlice = envoyer(HttpMethod.POST, "/api/soirees/rejoindre",
				Map.of("codeAcces", codeAcces, "pseudo", "Alice"), null, null);
		assertThat(arriveeAlice.getStatusCode().value()).isEqualTo(201);
		String jetonAlice = json.readTree(arriveeAlice.getBody()).path("jetonReconnexion").asString();

		var lancement = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/commandes",
				Map.of("action", "LANCER"), null, UUID.randomUUID());
		ContratApi.verifier(CONTRAT, "piloterSoiree", lancement);
		assertThat(lancement.getStatusCode().value()).isEqualTo(200);

		// 2. Question 1 : Alice répond, puis éviction du déroulement en mémoire et recapture depuis quiz_etat_manche
		var captureQ1 = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonAlice, null);
		ContratApi.verifier(CONTRAT, "retrouverEtatManette", captureQ1);
		JsonNode vueQ1 = json.readTree(captureQ1.getBody()).path("vue");
		assertThat(vueQ1.at("/quiz/phase").asString()).isEqualTo("QUESTION_OUVERTE");
		assertThat(vueQ1.at("/quiz/question/numero").asInt()).isEqualTo(1);
		assertThat(vueQ1.at("/quiz/question/total").asInt()).isEqualTo(3);

		String etape1 = vueQ1.at("/quiz/question/etapeId").asString();
		String questionId1 = vueQ1.at("/quiz/question/questionId").asString();
		String propChoisie = jdbc.sql("SELECT proposition_juste_id::text FROM quiz_question WHERE id = CAST(:id AS uuid)")
				.param("id", questionId1)
				.query(String.class)
				.single();
		UUID envoi1 = UUID.randomUUID();
		var rep1 = envoyer(HttpMethod.POST,
				ROUTE_SOIREES + soireeId + "/manches/" + mancheId + "/questions/" + etape1 + "/reponses",
				Map.of("envoiId", envoi1.toString(), "propositionId", propChoisie), jetonAlice, envoi1);
		ContratApi.verifier(CONTRAT, "envoyerReponse", rep1);
		assertThat(rep1.getStatusCode().value()).isEqualTo(200);

		// Éviction complète du déroulement : la lecture restaure depuis quiz_etat_manche en base PostgreSQL
		// et reprogramme le minuteur de clôture.
		registre.retirer(UUID.fromString(mancheId));
		InstantaneQuiz restaure = (InstantaneQuiz) serviceQuiz.instantane(UUID.fromString(soireeId), UUID.fromString(mancheId));
		assertThat(restaure.phase()).isEqualTo(PhaseQuiz.QUESTION_OUVERTE);
		assertThat(restaure.question().etapeId().toString()).isEqualTo(etape1);
		assertThat(restaure.etatPersiste().reponsesParJoueur()).hasSize(1);

		var recaptureQ1 = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonAlice, null);
		ContratApi.verifier(CONTRAT, "retrouverEtatManette", recaptureQ1);
		JsonNode vueRecapture = json.readTree(recaptureQ1.getBody()).path("vue");
		assertThat(vueRecapture.at("/quiz/question/etapeId").asString()).isEqualTo(etape1);
		assertThat(vueRecapture.at("/derniereReponse/envoiId").asString()).isEqualTo(envoi1.toString());
		assertThat(vueRecapture.at("/derniereReponse/propositionId").asString()).isEqualTo(propChoisie);

		// Clôture Q1 -> Correction -> Passer à Q2
		horloge.avancer(Duration.ofSeconds(21));
		var captureCorr1 = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonAlice, null);
		ContratApi.verifier(CONTRAT, "retrouverEtatManette", captureCorr1);
		JsonNode vueCorr1 = json.readTree(captureCorr1.getBody()).path("vue");
		assertThat(vueCorr1.at("/quiz/phase").asString()).isEqualTo("CORRECTION");
		assertThat(vueCorr1.at("/resultatPersonnel/etapeId").asString()).isEqualTo(etape1);
		assertThat(vueCorr1.at("/resultatPersonnel/juste").asBoolean()).isTrue();
		assertThat(vueCorr1.at("/resultatPersonnel/pointsGagnes").asInt()).isBetween(50, 100);

		var versQ2 = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/manches/" + mancheId + "/commandes",
				Map.of("action", "PASSER_ETAPE", "etapeId", etape1, "phase", "CORRECTION"), null, UUID.randomUUID());
		ContratApi.verifier(CONTRAT, "piloterManche", versQ2);
		assertThat(versQ2.getStatusCode().value()).isEqualTo(200);

		// 3. Question 2 -> Correction -> Question 3 -> Correction -> Fin de Manche
		var captureQ2 = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/console", null, null, null);
		ContratApi.verifier(CONTRAT, "retrouverEtatConsole", captureQ2);
		assertThat(json.readTree(captureQ2.getBody()).at("/vue/quiz/question/numero").asInt()).isEqualTo(2);
		String etape2 = json.readTree(captureQ2.getBody()).at("/vue/quiz/question/etapeId").asString();

		horloge.avancer(Duration.ofSeconds(21));
		var versQ3 = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/manches/" + mancheId + "/commandes",
				Map.of("action", "PASSER_ETAPE", "etapeId", etape2, "phase", "CORRECTION"), null, UUID.randomUUID());
		assertThat(versQ3.getStatusCode().value()).isEqualTo(200);

		var captureQ3 = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/console", null, null, null);
		assertThat(json.readTree(captureQ3.getBody()).at("/vue/quiz/question/numero").asInt()).isEqualTo(3);
		String etape3 = json.readTree(captureQ3.getBody()).at("/vue/quiz/question/etapeId").asString();

		horloge.avancer(Duration.ofSeconds(21));
		var finManche = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/manches/" + mancheId + "/commandes",
				Map.of("action", "PASSER_ETAPE", "etapeId", etape3, "phase", "CORRECTION"), null, UUID.randomUUID());
		assertThat(finManche.getStatusCode().value()).isEqualTo(200);

		var captureFin = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/console", null, null, null);
		ContratApi.verifier(CONTRAT, "retrouverEtatConsole", captureFin);
		assertThat(json.readTree(captureFin.getBody()).at("/vue/mancheActive").isNull()).isTrue();
	}

	@Test
	void refuseUnJoueurSansEquipeEnFormatEquipe() throws Exception {
		var creation = envoyer(HttpMethod.POST, "/api/soirees",
				Map.of("titre", "Soirée Quiz Équipe", "format", "EQUIPE", "pilotage", "MANUEL"), null, null);
		assertThat(creation.getStatusCode().value()).isEqualTo(201);
		String soireeId = json.readTree(creation.getBody()).path("id").asString();

		var ajoutManche = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/manches",
				Map.of("mode", "QUIZ", "reglages", Map.of("nombreEtapes", 1, "tempsParEtapeSecondes", 20)), null, null);
		assertThat(ajoutManche.getStatusCode().value()).isEqualTo(201);
		String mancheId = json.readTree(ajoutManche.getBody()).path("id").asString();

		var ouverture = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/ouverture", null, null, UUID.randomUUID());
		String codeAcces = json.readTree(ouverture.getBody()).path("codeAcces").asString();

		var arriveeBob = envoyer(HttpMethod.POST, "/api/soirees/rejoindre",
				Map.of("codeAcces", codeAcces, "pseudo", "Bob"), null, null);
		String jetonBob = json.readTree(arriveeBob.getBody()).path("jetonReconnexion").asString();

		assertThat(envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/commandes",
				Map.of("action", "LANCER"), null, UUID.randomUUID()).getStatusCode().value()).isEqualTo(200);

		var capture = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonBob, null);
		JsonNode vue = json.readTree(capture.getBody()).path("vue");
		String etape1 = vue.at("/quiz/question/etapeId").asString();
		String prop = vue.at("/quiz/question/propositions/0/id").asString();

		UUID envoi = UUID.randomUUID();
		var refus = envoyer(HttpMethod.POST,
				ROUTE_SOIREES + soireeId + "/manches/" + mancheId + "/questions/" + etape1 + "/reponses",
				Map.of("envoiId", envoi.toString(), "propositionId", prop), jetonBob, envoi);
		ContratApi.verifier(CONTRAT, "envoyerReponse", refus);
		assertThat(refus.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(refus.getBody()).path("code").asString()).isEqualTo("EQUIPE_REQUISE");
	}

	private ResponseEntity<String> envoyer(HttpMethod methode, String route, Object corps, String jeton, UUID idempotencyKey) {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
		if (jeton != null) {
			requete.header("Authorization", "Bearer " + jeton);
		} else if (!route.endsWith("/rejoindre")) {
			requete.headers(entetes -> entetes.addAll(proprietaire.entetes()));
		}
		if (idempotencyKey != null) {
			requete.header("Idempotency-Key", idempotencyKey.toString());
		}
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		return requete.retrieve().onStatus(statut -> statut.isError(), (demande, rep) -> {}).toEntity(String.class);
	}
}
