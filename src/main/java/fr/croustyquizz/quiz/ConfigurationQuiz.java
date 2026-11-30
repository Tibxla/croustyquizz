package fr.croustyquizz.quiz;

import fr.croustyquizz.blindtest.EquipesDesJoueurs;
import fr.croustyquizz.manche.DepotDeManches;
import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.PersistanceDuMode;
import fr.croustyquizz.manche.SocleDeManche;
import fr.croustyquizz.soiree.ResultatsDeSoiree;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "croustyquizz.quiz.actif", havingValue = "true", matchIfMissing = true)
public class ConfigurationQuiz {

	@Bean
	SourceDeQuestionsJdbc sourceDeQuestions(JdbcClient jdbc) {
		return new SourceDeQuestionsJdbc(jdbc);
	}

	@Bean
	PersistanceDuMode<EtatQuizPersiste> persistanceQuiz(JdbcClient jdbc, JsonMapper json, Horloge horloge) {
		return new PersistanceQuizJdbc(jdbc, json, horloge);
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
