package fr.croustyquizz.quiz;

import fr.croustyquizz.blindtest.EquipesDesJoueurs;
import fr.croustyquizz.manche.DepotDeManches;
import fr.croustyquizz.manche.PersistanceDuMode;
import fr.croustyquizz.manche.SocleDeManche;
import fr.croustyquizz.soiree.ResultatsDeSoiree;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "croustyquizz.quiz.actif", havingValue = "true", matchIfMissing = true)
public class ConfigurationQuiz {

	@Bean
	@ConditionalOnMissingBean(SourceDeQuestionsJdbc.class)
	SourceDeQuestionsJdbc sourceDeQuestionsJdbc(ObjectProvider<JdbcClient> jdbc) {
		JdbcClient client = jdbc.getIfAvailable();
		return client != null ? new SourceDeQuestionsJdbc(client) : null;
	}

	@Bean
	@ConditionalOnMissingBean(SourceDeQuestions.class)
	SourceDeQuestions sourceDeQuestions(ObjectProvider<SourceDeQuestionsJdbc> jdbcSource) {
		SourceDeQuestionsJdbc sourceJdbc = jdbcSource.getIfAvailable();
		if (sourceJdbc != null) {
			return sourceJdbc;
		}
		return (categories, difficulte, nombre) -> List.of(
				creerQuestion("Quelle est la capitale de la France ?", "Culture générale", "Paris", "Lyon", "Marseille", "Lille"),
				creerQuestion("Combien de joueurs composent une équipe de football sur le terrain ?", "Sport", "11", "9", "10", "12"),
				creerQuestion("Quelle planète est surnommée la planète rouge ?", "Sciences", "Mars", "Vénus", "Jupiter", "Saturne")
		).subList(0, Math.min(3, Math.max(1, nombre)));
	}

	private static Question creerQuestion(String enonce, String categorie, String juste, String f1, String f2, String f3) {
		UUID pJuste = UUID.randomUUID();
		return new Question(
				UUID.randomUUID(),
				enonce,
				categorie,
				Difficulte.FACILE,
				List.of(
						new Proposition(pJuste, juste),
						new Proposition(UUID.randomUUID(), f1),
						new Proposition(UUID.randomUUID(), f2),
						new Proposition(UUID.randomUUID(), f3)
				),
				pJuste
		);
	}

	@Bean
	PersistanceDuMode<EtatQuizPersiste> persistanceQuiz(ObjectProvider<JdbcClient> jdbc, JsonMapper json) {
		JdbcClient client = jdbc.getIfAvailable();
		if (client != null) {
			return new PersistanceQuizJdbc(client, json);
		}
		Map<UUID, EtatQuizPersiste> etats = new ConcurrentHashMap<>();
		return new PersistanceDuMode<>() {
			@Override
			public EtatQuizPersiste charger(UUID mancheId) {
				return etats.get(mancheId);
			}

			@Override
			public void enregistrer(UUID mancheId, Object instantane) {
				if (instantane instanceof InstantaneQuiz iq && iq.etatPersiste() != null) {
					etats.put(mancheId, iq.etatPersiste());
				} else if (instantane instanceof EtatQuizPersiste eqp) {
					etats.put(mancheId, eqp);
				}
			}
		};
	}

	@Bean
	@ConditionalOnMissingBean(ImportateurCsvQuestions.class)
	ImportateurCsvQuestions importateurCsvQuestions() {
		return new ImportateurCsvQuestions();
	}

	@Bean
	FabriqueQuiz fabriqueQuiz(SourceDeQuestions sourceDeQuestions) {
		return new FabriqueQuiz(sourceDeQuestions);
	}

	@Bean
	ServiceQuiz serviceQuiz(
			FabriqueQuiz fabrique,
			PersistanceDuMode<EtatQuizPersiste> persistanceQuiz,
			SocleDeManche socle,
			SourceDeQuestions sourceDeQuestions,
			ObjectProvider<EquipesDesJoueurs> equipes
	) {
		return new ServiceQuiz(
				fabrique,
				persistanceQuiz,
				socle,
				sourceDeQuestions,
				equipes.getIfAvailable(() -> EquipesDesJoueurs.SOLO)
		);
	}

	@Bean
	FournisseurDeBlocQuiz fournisseurDeBlocQuiz(ObjectProvider<ServiceQuiz> service, DepotDeManches depot) {
		return new FournisseurDeBlocQuiz(service::getObject, depot);
	}

	@Bean
	ResultatsDeSoiree resultatsQuiz(DepotDeManches depot, ObjectProvider<ServiceQuiz> service) {
		return new ResultatsQuiz(depot, service::getObject);
	}
}
