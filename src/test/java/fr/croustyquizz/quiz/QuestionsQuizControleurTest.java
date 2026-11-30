package fr.croustyquizz.quiz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.ErreursHttp;
import fr.croustyquizz.tempsreel.ConfigurationActeurHttp;
import fr.croustyquizz.tempsreel.FournisseurCommunDemonstration;
import fr.croustyquizz.tempsreel.ResolveurDActeur;
import fr.croustyquizz.tempsreel.ResolveurDActeurDemonstration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;

@SpringBootTest(
		webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		classes = QuestionsQuizControleurTest.Configuration.class,
		properties = "spring.docker.compose.enabled=false"
)
@ActiveProfiles({"recette", "questions-quiz-test"})
class QuestionsQuizControleurTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";

	@LocalServerPort
	int port;

	@Test
	void crudEtImportCsvDesQuestionsRespetentLeContratApi() throws Exception {
		UUID soiree = UUID.randomUUID();

		// 1. Lister (GET /api/quiz/questions)
		ResponseEntity<String> liste = envoyer(HttpMethod.GET, "/api/quiz/questions", soiree, Acteur.Type.ANIMATEUR, null);
		ContratApi.verifier(CONTRAT, "listerQuestionsBanque", liste);
		assertThat(liste.getStatusCode().value()).isEqualTo(200);

		// 2. Créer (POST /api/quiz/questions)
		Map<String, Object> nouvelleQuestion = Map.of(
				"enonce", "Combien font 3 + 3 ?",
				"categorie", "Calcul",
				"difficulte", "FACILE",
				"propositions", List.of("5", "6", "7", "8"),
				"indexPropositionJuste", 1
		);
		ResponseEntity<String> creee = envoyer(HttpMethod.POST, "/api/quiz/questions", soiree, Acteur.Type.ANIMATEUR, nouvelleQuestion);
		ContratApi.verifier(CONTRAT, "creerQuestionBanque", creee);
		assertThat(creee.getStatusCode().value()).isEqualTo(201);

		// 3. Modifier (PUT /api/quiz/questions/{id})
		UUID qId = UUID.randomUUID();
		ResponseEntity<String> modifiee = envoyer(HttpMethod.PUT, "/api/quiz/questions/" + qId, soiree, Acteur.Type.ANIMATEUR, nouvelleQuestion);
		ContratApi.verifier(CONTRAT, "modifierQuestionBanque", modifiee);
		assertThat(modifiee.getStatusCode().value()).isEqualTo(200);

		// 4. Supprimer (DELETE /api/quiz/questions/{id})
		ResponseEntity<String> supprimee = envoyer(HttpMethod.DELETE, "/api/quiz/questions/" + qId, soiree, Acteur.Type.ANIMATEUR, null);
		ContratApi.verifier(CONTRAT, "supprimerQuestionBanque", supprimee);
		assertThat(supprimee.getStatusCode().value()).isEqualTo(204);

		// 5. Importer CSV (POST /api/quiz/questions/import-csv)
		Map<String, Object> csvBody = Map.of(
				"contenuCsv", "enonce;categorie;difficulte;prop1;prop2;prop3;prop4;bonneReponse\nQuestion ?;Sport;FACILE;A;B;C;D;A"
		);
		ResponseEntity<String> importResp = envoyer(HttpMethod.POST, "/api/quiz/questions/import-csv", soiree, Acteur.Type.ANIMATEUR, csvBody);
		ContratApi.verifier(CONTRAT, "importerQuestionsCsv", importResp);
		assertThat(importResp.getStatusCode().value()).isEqualTo(200);

		// 6. Un Joueur ne peut pas accéder à ces routes (403)
		ResponseEntity<String> refusJoueur = envoyer(HttpMethod.GET, "/api/quiz/questions", soiree, Acteur.Type.JOUEUR, null);
		assertThat(refusJoueur.getStatusCode().value()).isEqualTo(403);
	}

	private ResponseEntity<String> envoyer(HttpMethod methode, String route, UUID soiree, Acteur.Type role, Object corps) {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
		if (role != null) {
			UUID acteurId = role == Acteur.Type.ANIMATEUR
					? UUID.randomUUID()
					: FournisseurCommunDemonstration.joueurId(soiree);
			requete.header("Authorization", "Bearer demo:" + role + ":" + soiree + ":" + acteurId);
		}
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		return requete.retrieve().onStatus(statut -> statut.isError(), (demande, rep) -> {}).toEntity(String.class);
	}

	@org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
	@org.springframework.context.annotation.Profile("questions-quiz-test")
	@EnableAutoConfiguration(excludeName = {
			"org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
			"org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
			"org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
			"org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
	})
	@Import({QuestionsQuizControleur.class, ErreursHttp.class, ConfigurationActeurHttp.class})
	static class Configuration {

		@Bean
		SourceDeQuestionsJdbc depot() {
			SourceDeQuestionsJdbc mockDepot = mock(SourceDeQuestionsJdbc.class);
			UUID pJuste = UUID.randomUUID();
			Question q = new Question(
					UUID.randomUUID(),
					"Enonce ?",
					"Calcul",
					Difficulte.FACILE,
					List.of(
							new Proposition(pJuste, "Juste"),
							new Proposition(UUID.randomUUID(), "F1"),
							new Proposition(UUID.randomUUID(), "F2"),
							new Proposition(UUID.randomUUID(), "F3")
					),
					pJuste
			);
			when(mockDepot.lister(any(), any())).thenReturn(List.of(q));
			when(mockDepot.existe(any())).thenReturn(true);
			when(mockDepot.supprimer(any())).thenReturn(true);
			return mockDepot;
		}

		@Bean
		ResolveurDActeur identites() {
			return new ResolveurDActeurDemonstration();
		}
	}
}
