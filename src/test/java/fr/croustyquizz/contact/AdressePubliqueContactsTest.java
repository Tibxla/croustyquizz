package fr.croustyquizz.contact;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.HorlogeFactice;

class AdressePubliqueContactsTest {

	private final ApplicationContextRunner demarrage = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withBean(DepotContacts.class, () -> new DepotContacts(JdbcClient.create(new DriverManagerDataSource())))
			.withBean(Horloge.class, () -> new HorlogeFactice(Instant.EPOCH))
			.withUserConfiguration(ServiceContacts.class);

	@ParameterizedTest
	@CsvSource({
		"prod, http://localhost:8080",
		"'prod,recette', http://127.0.0.2",
		"recette, http://[::1]",
		"prod, http://[::ffff:127.0.0.1]",
		"prod, http://LOCALHOST.",
	})
	void refuseLaBoucleLocaleAuDemarrageHorsDeveloppement(String profils, String adresse) {
		demarrage.withPropertyValues("spring.profiles.active=" + profils, "croustyquizz.contacts.adresse-publique=" + adresse)
				.run(contexte -> assertThat(contexte).getFailure().hasRootCauseMessage(
						"CROUSTYQUIZZ_CONTACTS_ADRESSE_PUBLIQUE doit désigner une adresse publique hors du profil dev. "
								+ "Les adresses de boucle locale sont réservées au développement."));
	}

	@Test
	void accepteLaBoucleLocaleEnDeveloppement() {
		demarrage.withPropertyValues("spring.profiles.active=dev", "croustyquizz.contacts.adresse-publique=http://localhost:8080")
				.run(contexte -> assertThat(contexte).hasSingleBean(ServiceContacts.class));
	}

	@Test
	void donneLaPrioriteALAdresseConfigureeSurCelleDeRender() {
		demarrage.withPropertyValues("spring.profiles.active=prod", "RENDER_EXTERNAL_URL=http://localhost:8080",
				"CROUSTYQUIZZ_CONTACTS_ADRESSE_PUBLIQUE=https://jeu.exemple.test/quiz")
				.run(contexte -> assertThat(contexte).hasSingleBean(ServiceContacts.class));
	}

	@Test
	void accepteLAdresseDeRenderEnProduction() {
		demarrage.withPropertyValues("spring.profiles.active=prod", "RENDER_EXTERNAL_URL=https://jeu.exemple.test")
				.run(contexte -> assertThat(contexte).hasSingleBean(ServiceContacts.class));
	}
}
