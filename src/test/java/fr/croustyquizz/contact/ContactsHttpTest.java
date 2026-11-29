package fr.croustyquizz.contact;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.campagne.EnvoiDeSms;
import fr.croustyquizz.manche.HorlogeFactice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ContactsHttpTest.PortsDeTest.class})
class ContactsHttpTest {
	private static final String CONTRAT = "docs/api/openapi.yaml";
	private static final String CONTACTS = "/api/contacts";
	private static final String INSCRIRE = "inscrireContact";
	private static final String NUMERO = "+33639980032";
	private static final Instant DIMANCHE = Instant.parse("2026-11-29T10:00:00Z");

	@LocalServerPort
	private int port;
	@Autowired
	private JsonMapper json;
	@Autowired
	private HorlogeFactice horloge;
	@Autowired
	private SmsFactices smsFactices;

	@Test
	void refuseLeConsentementAbsentOuDecocheEtLeNumeroInvalide() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var joueur = rejoindre(lieu, "Camille");
		var demande = demande(joueur, NUMERO);
		demande.remove("consentement");
		assertThat(inscrire(joueur, demande, 422).path("code").asString()).isEqualTo("CONSENTEMENT_REQUIS");
		demande.put("consentement", false);
		assertThat(inscrire(joueur, demande, 422).path("code").asString()).isEqualTo("CONSENTEMENT_REQUIS");
		assertThat(inscrire(joueur, demande(joueur, "06 39 98"), 422).path("code").asString()).isEqualTo("NUMERO_INVALIDE");
		demande.put("consentement", true);
		demande.put("mention", "Ancienne mention");
		assertThat(inscrire(joueur, demande, 409).path("code").asString()).isEqualTo("MENTION_MODIFIEE");
		assertThat(lister(lieu).size()).isZero();
	}

	@Test
	void conserveLaFicheEtSonExpirationQuandUnAutreJoueurSaisitLeMemeNumero() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var joueur = rejoindre(lieu, "Camille");
		Instant debut = horloge.maintenant();
		var demandeInitiale = demande(joueur, "06 39 98 00 32");
		demandeInitiale.put("prenom", "=Émilie");
		demandeInitiale.put("nom", "D’Exemple, \"Jr.\"");
		inscrire(joueur, demandeInitiale, 200);
		var ficheInitiale = lister(lieu);
		assertThat(ficheInitiale.size()).isEqualTo(1);
		var fiche = ficheInitiale.get(0);
		assertThat(fiche.path("numero").asString()).isEqualTo(NUMERO);
		assertThat(fiche.path("mention").asString()).isEqualTo(joueur.mention() + "\n" + joueur.declaration());
		assertThat(fiche.path("consentiLe").asString()).isEqualTo(debut.toString());

		horloge.avancer(Duration.ofSeconds(1));
		String salleId = lire(appeler(HttpMethod.POST, "/api/salles", "declarerSalle", lieu.entetes(),
				Map.of("nom", "Box 1"), 201)).path("id").asString();
		var autreJoueur = rejoindre(lieu, "Morgan", salleId);
		var demande = demande(autreJoueur, "0033 (6) 39-98-00-32");
		demande.put("prenom", "Morgan");
		demande.put("nom", "Autre");
		inscrire(autreJoueur, demande, 200);
		assertThat(lister(lieu)).isEqualTo(ficheInitiale);
		assertThat(exporter(lieu)).contains("\"'=Émilie\",\"D’Exemple, \"\"Jr.\"\"\",\"'" + NUMERO + "\"");

		var autres = SessionAnimateurHttp.ouvrir(port, json);
		assertThat(lister(autres).size()).isZero();
		assertThat(exporter(autres)).doesNotContain(NUMERO);
		var joueurAutreLieu = rejoindre(autres, "Alex");
		appeler(HttpMethod.GET, joueur.route(), "consulterInformationContact", joueurAutreLieu.entetes(), null, 404);
		appeler(HttpMethod.GET, joueur.route(), "consulterInformationContact", new HttpHeaders(), null, 401);
		appeler(HttpMethod.GET, CONTACTS, "listerContacts", joueur.entetes(), null, 401);
		inscrire(joueurAutreLieu, demande(joueurAutreLieu, NUMERO), 200);
		assertThat(lister(autres).size()).isEqualTo(1);

		Instant expiration = debut.atOffset(java.time.ZoneOffset.UTC).plusYears(3).toInstant();
		horloge.avancer(Duration.between(horloge.maintenant(), expiration));
		assertThat(lister(lieu).size()).isZero();
		assertThat(lister(autres).size()).isEqualTo(1);
	}

	@Test
	void retireLeContactEtExclutSaFicheDeLaCampagneDejaProgrammee() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var joueur = rejoindre(lieu, "Camille");
		var demande = demande(joueur, NUMERO);
		String recuNouveau = soumettre(joueur, demande, 200).getBody();
		assertThat(soumettre(joueur, demande, 200).getBody()).isEqualTo(recuNouveau);
		String cle = cleRecueParSms(lieu);

		Instant maintenant = horloge.maintenant();
		Instant dimanche = maintenant.atOffset(java.time.ZoneOffset.UTC)
				.with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SUNDAY)).toInstant();
		horloge.avancer(Duration.between(maintenant, dimanche));
		var autreLieu = SessionAnimateurHttp.ouvrir(port, json);
		var autreJoueur = rejoindre(autreLieu, "Morgan");
		inscrire(autreJoueur, demande(autreJoueur, NUMERO), 200);
		var sms = Map.of("texte", "Le prochain Quiz du Balcon");
		assertThat(apercu(lieu, sms)).isEqualTo(1);
		var campagne = creerCampagne(lieu, sms);
		assertThat(campagne.path("etat").asString()).isEqualTo("PROGRAMMEE");

		desinscrire("inconnue", 404);
		desinscrire(cle, 204);
		desinscrire(cle, 204);
		assertThat(recuNouveau).isEqualTo("{\"recu\":true}");
		assertThat(soumettre(joueur, demande, 200).getBody()).isEqualTo(recuNouveau);
		assertThat(lister(lieu).size()).isZero();
		assertThat(exporter(lieu)).doesNotContain(NUMERO);
		assertThat(apercu(lieu, sms)).isZero();
		assertThat(apercu(autreLieu, sms)).isEqualTo(1);
		var detail = executerCampagne(lieu, campagne);
		assertThat(detail.path("campagne").path("etat").asString()).isEqualTo("TERMINEE");
		assertThat(detail.path("envois").size()).isZero();
	}

	@Test
	void exclutLesCoordonneesExpireesEtCreeUnNouveauLienApresExpiration() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var joueur = rejoindre(lieu, "Camille");
		inscrire(joueur, demande(joueur, NUMERO), 200);
		Instant expiration = horloge.maintenant().atOffset(java.time.ZoneOffset.UTC).plusYears(3).toInstant();
		String ancienneCle = cleRecueParSms(lieu);
		horloge.avancer(Duration.between(horloge.maintenant(), expiration));
		assertThat(lister(lieu).size()).isZero();
		inscrire(joueur, demande(joueur, NUMERO), 200);
		assertThat(cleRecueParSms(lieu)).isNotEqualTo(ancienneCle);
		desinscrire(ancienneCle, 404);
		assertThat(lister(lieu).size()).isEqualTo(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "+33 (0)6 39 98 00 32", "0033 (0)6 39 98 00 32" })
	void accepteLeZeroFacultatifApresLIndicatifFrancais(String numero) throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var joueur = rejoindre(lieu, "Camille");
		inscrire(joueur, demande(joueur, numero), 200);
		assertThat(lister(lieu).get(0).path("numero").asString()).isEqualTo(NUMERO);
	}

	@Test
	void exporteUnEnteteAvecBomUtf8MemeSansContact() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		assertThat(exporter(lieu)).isEqualTo("\uFEFF\"Prénom\",\"Nom\",\"Téléphone\",\"Consentement donné le\",\"Mention acceptée\"\r\n");
	}

	private String cleRecueParSms(SessionAnimateurHttp lieu) throws Exception {
		String texte = "Quiz fictif " + UUID.randomUUID();
		var campagne = creerCampagne(lieu, Map.of("texte", texte));
		executerCampagne(lieu, campagne);
		String prefixe = texte + "\nSTOP : ";
		String sms = smsFactices.parTexte.get(texte);
		assertThat(sms).startsWith(prefixe);
		URI lien = URI.create(sms.substring(prefixe.length()));
		assertThat(lien.isAbsolute()).isTrue();
		assertThat(lien.getPath()).isEqualTo("/desinscription.html");
		assertThat(lien.getFragment()).startsWith("cle=");
		return lien.getFragment().substring("cle=".length());
	}

	private JsonNode creerCampagne(SessionAnimateurHttp lieu, Map<String, String> sms) throws Exception {
		var entetes = lieu.entetes();
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		return lire(appeler(HttpMethod.POST, "/api/campagnes-sms", "creerCampagneSms", entetes, sms, 201));
	}

	/** L'exécution part sur le fil dédié des Campagnes (#301) : attendre son minuteur, puis son état final. */
	private JsonNode executerCampagne(SessionAnimateurHttp lieu, JsonNode campagne) throws Exception {
		Instant prochain = Instant.parse(campagne.path("envoiPrevuLe").asString());
		if (prochain.isAfter(horloge.maintenant())) {
			org.awaitility.Awaitility.await().until(() -> horloge.minuteursEnAttente() > 0);
			horloge.avancer(Duration.between(horloge.maintenant(), prochain));
		}
		String route = "/api/campagnes-sms/" + campagne.path("id").asString();
		return org.awaitility.Awaitility.await().until(
				() -> lire(appeler(HttpMethod.GET, route, "consulterCampagneSms", lieu.entetes(), null, 200)),
				detail -> !"PROGRAMMEE".equals(detail.path("campagne").path("etat").asString())
						&& !"EN_COURS".equals(detail.path("campagne").path("etat").asString()));
	}

	private int apercu(SessionAnimateurHttp lieu, Map<String, String> sms) throws Exception {
		return lire(appeler(HttpMethod.POST, "/api/campagnes-sms/apercu", "previsualiserCampagneSms",
				lieu.entetes(), sms, 200)).path("destinataires").asInt();
	}

	private Joueur rejoindre(SessionAnimateurHttp lieu, String pseudo) throws Exception {
		return rejoindre(lieu, pseudo, null);
	}

	private Joueur rejoindre(SessionAnimateurHttp lieu, String pseudo, String salleId) throws Exception {
		var description = new HashMap<>(Map.of("titre", "Le Quiz fictif", "format", "SOLO", "pilotage", "MANUEL"));
		if (salleId != null) {
			description.put("salleId", salleId);
		}
		var creation = lire(appeler(HttpMethod.POST, "/api/soirees", "creerSoiree", lieu.entetes(), description, 201));
		String soiree = "/api/soirees/" + creation.path("id").asString();
		var entetes = lieu.entetes();
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		var ouverture = lire(appeler(HttpMethod.POST, soiree + "/ouverture", "ouvrirSoiree", entetes, null, 200));
		var acces = lire(appeler(HttpMethod.POST, "/api/soirees/rejoindre", "rejoindreSoiree", new HttpHeaders(),
				Map.of("codeAcces", ouverture.path("codeAcces").asString(), "pseudo", pseudo), 201));
		var bearer = new HttpHeaders();
		bearer.setBearerAuth(acces.path("jetonReconnexion").asString());
		var route = soiree + "/contact";
		var information = lire(appeler(HttpMethod.GET, route, "consulterInformationContact", bearer, null, 200));
		return new Joueur(route, bearer, information.path("mention").asString(), information.path("declaration").asString());
	}

	private static Map<String, Object> demande(Joueur joueur, String numero) {
		return new HashMap<>(Map.of("prenom", "Camille", "nom", "Exemple", "numero", numero,
				"consentement", true, "mention", joueur.mention(), "declaration", joueur.declaration()));
	}

	private JsonNode inscrire(Joueur joueur, Map<String, Object> demande, int statut) throws Exception {
		return lire(soumettre(joueur, demande, statut));
	}

	private ResponseEntity<String> soumettre(Joueur joueur, Map<String, Object> demande, int statut) throws Exception {
		return appeler(HttpMethod.POST, joueur.route(), INSCRIRE, joueur.entetes(), demande, statut);
	}

	private JsonNode lister(SessionAnimateurHttp lieu) throws Exception {
		return lire(appeler(HttpMethod.GET, CONTACTS, "listerContacts", lieu.entetes(), null, 200)).path("contacts");
	}

	private String exporter(SessionAnimateurHttp lieu) throws Exception {
		var reponse = appeler(HttpMethod.GET, CONTACTS + "/export", "exporterContacts", lieu.entetes(), null, 200);
		assertThat(reponse.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).isEqualTo("attachment; filename=\"contacts.csv\"");
		assertThat(reponse.getBody()).startsWith("\uFEFF\"Prénom\"");
		return reponse.getBody();
	}

	private void desinscrire(String cle, int statut) throws Exception {
		appeler(HttpMethod.POST, CONTACTS + "/desinscription", "desinscrireContact", new HttpHeaders(), Map.of("cle", cle), statut);
	}

	private JsonNode lire(ResponseEntity<String> reponse) {
		return json.readTree(reponse.getBody());
	}

	private ResponseEntity<String> appeler(HttpMethod methode, String route, String operation, HttpHeaders entetes,
			Map<String, ?> corps, int statut) throws Exception {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route)
				.headers(envoi -> envoi.addAll(entetes));
		if (corps != null) {
			requete.body(corps);
		}
		var reponse = requete.retrieve().onStatus(code -> code.isError(), (demande, refus) -> { }).toEntity(String.class);
		assertThat(reponse.getStatusCode().value()).as(operation).isEqualTo(statut);
		assertThat(reponse.getHeaders().getCacheControl()).isEqualTo("no-store");
		ContratApi.verifier(CONTRAT, operation, reponse);
		return reponse;
	}

	private record Joueur(String route, HttpHeaders entetes, String mention, String declaration) { }

	@TestConfiguration(proxyBeanMethods = false)
	static class PortsDeTest {
		@Bean
		@Primary
		HorlogeFactice horlogeContacts() {
			return new HorlogeFactice(DIMANCHE);
		}

		@Bean
		SmsFactices smsFactices() {
			return new SmsFactices();
		}
	}

	static final class SmsFactices implements EnvoiDeSms {
		private final Map<String, String> parTexte = new ConcurrentHashMap<>();

		@Override
		public Resultat envoyer(String texte, String numeroInternational) {
			parTexte.put(texte.lines().findFirst().orElseThrow(), texte);
			return new Envoye("sms-fictif");
		}
	}
}
