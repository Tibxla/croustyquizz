package fr.croustyquizz.campagne;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Fallback;
import org.springframework.context.annotation.Profile;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
class ConfigurationCampagnes {
	private static final Logger JOURNAL = LoggerFactory.getLogger(ConfigurationCampagnes.class);

	@Bean
	@Fallback
	ContactsDuLieu contactsVides() {
		return lieuId -> List.of();
	}

	@Bean
	@Fallback
	EnvoiDeSms envoiDeSms(@Value("${croustyquizz.campagnes.prestataire:}") String prestataire,
			@Value("${croustyquizz.campagnes.twilio.account-sid:}") String compte,
			@Value("${croustyquizz.campagnes.twilio.auth-token:}") String jeton,
			@Value("${croustyquizz.campagnes.twilio.numero-expediteur:}") String expediteur,
			@Value("${croustyquizz.campagnes.twilio.modele-essai:}") String modeleEssai) {
		if (!"twilio".equalsIgnoreCase(prestataire.strip())) {
			return new EnvoiDeSmsFactice();
		}
		var manquantes = new ArrayList<String>(3);
		if (!StringUtils.hasText(compte)) {
			manquantes.add("TWILIO_ACCOUNT_SID");
		}
		if (!StringUtils.hasText(jeton)) {
			manquantes.add("TWILIO_AUTH_TOKEN");
		}
		if (!StringUtils.hasText(expediteur)) {
			manquantes.add("TWILIO_NUMERO_EXPEDITEUR");
		}
		if (!manquantes.isEmpty()) {
			if (JOURNAL.isWarnEnabled()) {
				JOURNAL.warn("Envois SMS simulés. Variables Twilio manquantes : {}", String.join(", ", manquantes));
			}
			return new EnvoiDeSmsFactice();
		}
		return new EnvoiDeSmsTwilio(URI.create("https://api.twilio.com"),
				compte.strip(), jeton.strip(), expediteur.strip(), modeleEssai, Duration.ofSeconds(5));
	}

	@Bean
	@Profile("dev & !recette & !prod")
	@ConditionalOnProperty(name = "croustyquizz.campagnes.contacts-demonstration", havingValue = "true")
	ContactsDuLieu contactsDeDemonstration() {
		return lieuId -> IntStream.rangeClosed(1, 3).mapToObj(index -> contactFictif(lieuId, index)).toList();
	}

	private static ContactsDuLieu.Contact contactFictif(UUID lieuId, int index) {
		UUID id = UUID.nameUUIDFromBytes((lieuId + "/contact-fictif/" + index).getBytes(StandardCharsets.UTF_8));
		return new ContactsDuLieu.Contact(id, "+3363998000" + index,
				"https://croustyquizz.invalid/stop/contact-" + index);
	}
}
