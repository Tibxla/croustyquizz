package fr.croustyquizz.campagne;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.HorlogeFactice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = "croustyquizz.campagnes.tarif-par-segment=7")
@Import({TestcontainersConfiguration.class, CampagnesSmsHttpTest.PortsDeTest.class})
class CampagnesSmsHttpTest {
	private static final String CONTRAT = "docs/api/openapi.yaml";
	private static final String ROUTE = "/api/campagnes-sms";
	private static final String APERCU = "previsualiserCampagneSms";
	private static final String CREER = "creerCampagneSms";
	private static final String LISTER = "listerCampagnesSms";
	private static final String CONSULTER = "consulterCampagneSms";
	private static final String MESSAGE = "Quiz jeudi !";
	private static final Instant SAMEDI_19H59 = Instant.parse("2026-11-28T18:59:00Z");
	private static final Instant LUNDI_8H = Instant.parse("2026-11-30T07:00:00Z");
	private static final String LIEN = "https://croustyquizz.invalid/stop/";
	private static final String NUMERO_1 = "+33639980001";
	private static final String NUMERO_2 = "+33639980002";
	private static final String NUMERO_3 = "+33639980003";

	@LocalServerPort
	private int port;
	@Autowired
	private JsonMapper json;
	@Autowired
	private HorlogeFactice horloge;
	@Autowired
	private ContactsFactices contacts;
	@Autowired
	private SmsFactices sms;
	@Autowired
	private PlanificationCampagnes planification;
	@Autowired
	private DepotCampagnesSms depot;
	@Autowired
	private JdbcClient jdbc;
	@Autowired
	private PlatformTransactionManager gestionnaire;
	@Autowired
	private DataSource sourceDeDonnees;

	@BeforeEach
	void viderLesTentatives() {
		sms.tentatives.clear();
	}

	@Test
	void rendLaCreationImmediatePendantQueLePrestataireAttend() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var contact = new ContactsDuLieu.Contact(UUID.randomUUID(), NUMERO_1, LIEN + "immediat");
		contacts.parLieu.put(lieuId(lieu), List.of(contact));
		String texte = "Réservation du jeudi";
		var appelCommence = new CountDownLatch(1);
		var libererPrestataire = new CountDownLatch(1);
		sms.actions.put(texte, () -> {
			appelCommence.countDown();
			attendre(libererPrestataire);
		});
		try (var client = Executors.newSingleThreadExecutor()) {
			var demande = client.submit(() -> appeler(HttpMethod.POST, ROUTE, CREER, clePour(lieu), texte, 201));
			try {
				assertThat(appelCommence.await(5, TimeUnit.SECONDS)).isTrue();
				var creation = demande.get(2, TimeUnit.SECONDS);
				assertThat(creation.path("etat").asString()).isEqualTo("EN_COURS");
				assertThat(creation.path("envoyes").asInt()).isZero();
				assertThat(creation.path("confirmationsInconnues").asInt()).isZero();
				assertThat(detail(lieu, creation.path("id").asString()).path("envois").isEmpty()).isTrue();
			} finally {
				libererPrestataire.countDown();
			}
			verifierTerminee(lieu, demande.get().path("id").asString(), contact.id());
		}
	}

	@Test
	@DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
	void uneAutreInstanceNeTraitePasLaCampagneEtLaRepriseConserveSonEtat() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var premier = new ContactsDuLieu.Contact(new UUID(0, 1), NUMERO_1, LIEN + "premier");
		var second = new ContactsDuLieu.Contact(new UUID(0, 2), NUMERO_3, LIEN + "second");
		contacts.parLieu.put(lieuId(lieu), List.of(premier, second));
		String texte = "Quiz mercredi";
		horloge.avancer(Duration.ofMinutes(1));
		var creation = appeler(HttpMethod.POST, ROUTE, CREER, clePour(lieu), texte, 201);
		String id = creation.path("id").asString();
		var appelCommence = new CountDownLatch(1);
		var libererPrestataire = new CountDownLatch(1);
		sms.actions.put(texte, () -> {
			appelCommence.countDown();
			attendre(libererPrestataire);
		});
		var autreInstance = new ExecutionCampagnes(depot, contacts, sms, horloge, gestionnaire);
		attendreMinuteur();
		try (var fils = Executors.newFixedThreadPool(2)) {
			var reveil = fils.submit(() -> horloge.avancer(Duration.between(horloge.maintenant(), LUNDI_8H)));
			try {
				assertThat(appelCommence.await(5, TimeUnit.SECONDS)).isTrue();
				assertThat(fils.submit(() -> autreInstance.executer(UUID.fromString(id)))
						.get(2, TimeUnit.SECONDS)).isFalse();
				reveil.get(2, TimeUnit.SECONDS);
				horloge.avancer(Duration.ofHours(12));
			} finally {
				libererPrestataire.countDown();
			}
		}
		await().untilAsserted(() -> {
			var campagne = detail(lieu, id).path("campagne");
			assertThat(campagne.path("etat").asString()).isEqualTo("EN_COURS");
			assertThat(campagne.path("envoiPrevuLe").asString()).isEqualTo("2026-12-01T07:00:00Z");
			assertThat(campagne.path("envoyes").asInt()).isEqualTo(1);
		});
		attendreMinuteur();
		horloge.avancer(Duration.ofHours(12));
		await().untilAsserted(() -> assertThat(detail(lieu, id).path("campagne").path("etat").asString())
				.isEqualTo("TERMINEE"));
		assertThat(sms.tentatives).containsExactly(texte + "\nSTOP : " + premier.lienDeDesinscription(),
				texte + "\nSTOP : " + second.lienDeDesinscription());
	}

	@Test
	@DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
	void isoleUneCampagneEnPanneEtBorneSesReprises() throws Exception {
		var lieuA = SessionAnimateurHttp.ouvrir(port, json);
		var lieuB = SessionAnimateurHttp.ouvrir(port, json);
		UUID lieuIdA = lieuId(lieuA);
		UUID lieuIdB = lieuId(lieuB);
		var contact = new ContactsDuLieu.Contact(UUID.randomUUID(), NUMERO_1, LIEN + "reprise");
		contacts.parLieu.put(lieuIdA, List.of(contact));
		contacts.parLieu.put(lieuIdB, List.of(contact));
		horloge.avancer(Duration.ofMinutes(1));
		String idA = appeler(HttpMethod.POST, ROUTE, CREER, clePour(lieuA), "Quiz mardi", 201).path("id").asString();
		String idB = appeler(HttpMethod.POST, ROUTE, CREER, clePour(lieuB), "Quiz jeudi", 201).path("id").asString();
		boolean aPasseEnPremier = idA.compareTo(idB) < 0;
		var lieuEnPanne = aPasseEnPremier ? lieuA : lieuB;
		String idEnPanne = aPasseEnPremier ? idA : idB;
		var tentatives = new CopyOnWriteArrayList<Instant>();
		contacts.actions.put(aPasseEnPremier ? lieuIdA : lieuIdB, () -> {
			tentatives.add(horloge.maintenant());
			throw new IllegalStateException("Lecture des Contacts indisponible.");
		});
		attendreMinuteur();
		horloge.avancer(Duration.between(horloge.maintenant(), LUNDI_8H));
		verifierTerminee(aPasseEnPremier ? lieuB : lieuA, aPasseEnPremier ? idB : idA, contact.id());
		for (int secondes : List.of(30, 60, 120, 120)) {
			Instant reprise = horloge.maintenant().plusSeconds(secondes);
			await().untilAsserted(() -> assertThat(detail(lieuEnPanne, idEnPanne).path("campagne")
					.path("envoiPrevuLe").asString()).isEqualTo(reprise.toString()));
			attendreMinuteur();
			horloge.avancer(Duration.ofSeconds(secondes));
		}
		await().untilAsserted(() -> assertThat(detail(lieuEnPanne, idEnPanne).path("campagne").path("etat").asString())
				.isEqualTo("ECHOUEE"));
		horloge.avancer(Duration.ofHours(1));
		assertThat(tentatives).containsExactly(LUNDI_8H, LUNDI_8H.plusSeconds(30), LUNDI_8H.plusSeconds(90),
				LUNDI_8H.plusSeconds(210), LUNDI_8H.plusSeconds(330));
		assertThat(detail(lieuEnPanne, idEnPanne).path("envois").isEmpty()).isTrue();
	}

	@Test
	@DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
	void reprendApresDeuxSeriesDePannesSepareesParUnEnvoi() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		UUID lieuId = lieuId(lieu);
		var premier = new ContactsDuLieu.Contact(new UUID(0, 1), NUMERO_1, LIEN + "premier");
		var second = new ContactsDuLieu.Contact(new UUID(0, 2), NUMERO_3, LIEN + "second");
		contacts.parLieu.put(lieuId, List.of(premier, second));
		var tentatives = new AtomicInteger();
		contacts.actions.put(lieuId, () -> {
			int tentative = tentatives.incrementAndGet();
			if (tentative <= 4 || (tentative >= 6 && tentative <= 9)) {
				throw new IllegalStateException("Lecture des Contacts indisponible.");
			}
		});
		horloge.avancer(Duration.ofMinutes(1));
		String id = appeler(HttpMethod.POST, ROUTE, CREER, clePour(lieu), MESSAGE, 201).path("id").asString();
		attendreMinuteur();
		horloge.avancer(Duration.between(horloge.maintenant(), LUNDI_8H));
		for (int secondes : List.of(30, 60, 120, 120, 30, 60, 120, 120)) {
			Instant reprise = horloge.maintenant().plusSeconds(secondes);
			var campagne = await().until(() -> detail(lieu, id).path("campagne"),
					vue -> reprise.toString().equals(vue.path("envoiPrevuLe").asString())
							|| "ECHOUEE".equals(vue.path("etat").asString()));
			assertThat(campagne.path("etat").asString()).isNotEqualTo("ECHOUEE");
			attendreMinuteur();
			horloge.avancer(Duration.ofSeconds(secondes));
		}
		var detail = attendreEtat(lieu, id, "TERMINEE");
		assertThat(detail.path("campagne").path("envoyes").asInt()).isEqualTo(2);
	}

	@Test
	void unLieuSansContactsPeutPrevisualiserMaisNePeutPasCreer() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var apercu = appeler(HttpMethod.POST, ROUTE + "/apercu", APERCU, lieu.entetes(), MESSAGE, 200);
		assertThat(apercu.path("destinataires").asInt()).isZero();
		assertThat(apercu.path("modeEnvoi").asString()).isEqualTo("SIMULE");
		assertThat(apercu.path("coutEstimeCentimes").asInt()).isZero();
		assertThat(apercu.path("exemple").asString()).isEqualTo(MESSAGE + "\nSTOP : https://croustyquizz.invalid/stop/exemple");

		var entetes = lieu.entetes();
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		assertThat(appeler(HttpMethod.POST, ROUTE, CREER, entetes, MESSAGE, 409).path("code").asString())
				.isEqualTo("AUCUN_CONTACT_ELIGIBLE");
		var liste = appeler(HttpMethod.GET, ROUTE, LISTER, lieu.entetes(), null, 200);
		assertThat(liste.path("campagnes").size()).isZero();
		assertThat(liste.path("destinatairesEligibles").asInt()).isZero();
		assertThat(liste.path("modeEnvoi").asString()).isEqualTo("SIMULE");
	}

	@Test
	void exigeLaSessionEtLeCsrfEtRefuseLesTextesInvalides() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		appeler(HttpMethod.GET, ROUTE, LISTER, new HttpHeaders(), null, 401);
		var sansCsrf = lieu.entetes();
		sansCsrf.remove("X-CSRF-TOKEN");
		appeler(HttpMethod.POST, ROUTE + "/apercu", APERCU, sansCsrf, MESSAGE, 403);
		appeler(HttpMethod.POST, ROUTE, CREER, sansCsrf, MESSAGE, 403);
		appeler(HttpMethod.POST, ROUTE + "/apercu", APERCU, lieu.entetes(), " \n ", 422);
		appeler(HttpMethod.POST, ROUTE + "/apercu", APERCU, lieu.entetes(), "🎤".repeat(201), 422);
		appeler(HttpMethod.POST, ROUTE, CREER, lieu.entetes(), MESSAGE, 400);
	}

	@Test
	@DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
	void envoieDansLeCreneauEtReprendLesCampagnesDuesEnEcartantLeContactDesinscrit() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		var autreLieu = SessionAnimateurHttp.ouvrir(port, json);
		UUID lieuId = UUID.fromString(appeler(HttpMethod.GET, "/api/animateurs/session", "consulterAnimateur",
				lieu.entetes(), null, 200).path("lieuId").asString());
		var premier = new ContactsDuLieu.Contact(UUID.randomUUID(), NUMERO_1, LIEN + "premier");
		var deuxieme = new ContactsDuLieu.Contact(UUID.randomUUID(), NUMERO_2, LIEN + "second");
		var troisieme = new ContactsDuLieu.Contact(UUID.randomUUID(), NUMERO_3, LIEN + "troisieme");
		contacts.parLieu.put(lieuId, List.of(premier, deuxieme));

		String texte = "a".repeat(160);
		var apercu = appeler(HttpMethod.POST, ROUTE + "/apercu", APERCU, lieu.entetes(), texte, 200);
		assertThat(apercu.path("immediat").asBoolean()).isTrue();
		assertThat(apercu.path("segments").asInt()).isEqualTo(2);
		assertThat(apercu.path("destinataires").asInt()).isEqualTo(2);
		assertThat(apercu.path("coutEstimeCentimes").asInt()).isEqualTo(28);
		assertThat(apercu.path("exemple").asString()).doesNotContain(premier.lienDeDesinscription());

		var immediate = appeler(HttpMethod.POST, ROUTE, CREER, clePour(lieu), MESSAGE, 201);
		assertThat(immediate.path("etat").asString()).isEqualTo("EN_COURS");
		String idImmediat = immediate.path("id").asString();
		var detailImmediat = attendreEtat(lieu, idImmediat, "TERMINEE");
		assertThat(detailImmediat.path("campagne").path("envoyes").asInt()).isEqualTo(1);
		assertThat(detailImmediat.path("campagne").path("echoues").asInt()).isEqualTo(1);
		assertThat(sms.tentatives).containsExactlyInAnyOrder(MESSAGE + "\nSTOP : " + premier.lienDeDesinscription(),
				MESSAGE + "\nSTOP : " + deuxieme.lienDeDesinscription());
		assertThat(detailImmediat.path("envois").valueStream().map(envoi -> envoi.path("statut").asString()).toList())
				.containsExactlyInAnyOrder("ENVOYE", "ECHOUE");
		assertThat(detailImmediat.toString()).doesNotContain(NUMERO_1, NUMERO_2, LIEN);

		horloge.avancer(Duration.ofMinutes(1));
		String annonce = "Karaoké demain !";
		var cle = clePour(lieu);
		var programmee = appeler(HttpMethod.POST, ROUTE, CREER, cle, annonce, 201);
		String id = programmee.path("id").asString();
		var vue = appeler(HttpMethod.POST, ROUTE + "/apercu", APERCU, lieu.entetes(), annonce, 200);
		assertThat(vue.path("envoiPrevuLe").asString()).isEqualTo(LUNDI_8H.toString());
		assertThat(vue.path("immediat").asBoolean()).isFalse();
		assertThat(programmee.path("etat").asString()).isEqualTo("PROGRAMMEE");
		assertThat(appeler(HttpMethod.POST, ROUTE, CREER, cle, " " + annonce, 200).path("id").asString()).isEqualTo(id);
		assertThat(appeler(HttpMethod.POST, ROUTE, CREER, cle, "Autre SMS", 409).path("code").asString())
				.isEqualTo("CLE_IDEMPOTENCE_REUTILISEE");

		appeler(HttpMethod.GET, ROUTE + "/" + id, CONSULTER, autreLieu.entetes(), null, 404);
		assertThat(appeler(HttpMethod.GET, ROUTE, LISTER, autreLieu.entetes(), null, 200).path("campagnes").size()).isZero();
		contacts.parLieu.put(lieuId, List.of(premier, troisieme));
		attendreMinuteur();
		horloge.avancer(Duration.between(horloge.maintenant(), LUNDI_8H).minusSeconds(1));
		assertThat(sms.tentatives).hasSize(2);
		horloge.avancer(Duration.ofSeconds(1));
		verifierTerminee(lieu, id, premier.id());
		assertThat(sms.tentatives).hasSize(3).contains(annonce + "\nSTOP : " + premier.lienDeDesinscription());

		// L’application s’arrête avant mardi 8 h et redémarre mardi à 20 h.
		horloge.avancer(Duration.ofHours(12));
		var cleReprise = clePour(lieu);
		var aReprendre = appeler(HttpMethod.POST, ROUTE, CREER, cleReprise, "Quiz vendredi !", 201);
		String idReprise = aReprendre.path("id").asString();
		attendreMinuteur();
		planification.annulerMinuteur();
		contacts.parLieu.put(lieuId, List.of(premier));
		horloge.avancer(Duration.ofHours(24));
		assertThat(sms.tentatives).hasSize(3);
		planification.recharger();
		await().untilAsserted(() -> assertThat(detail(lieu, idReprise).path("campagne").path("envoiPrevuLe").asString())
				.isEqualTo("2026-12-02T07:00:00Z"));
		var reportee = detail(lieu, idReprise);
		assertThat(reportee.path("campagne").path("etat").asString()).isEqualTo("PROGRAMMEE");
		assertThat(sms.tentatives).hasSize(3);
		attendreMinuteur();
		horloge.avancer(Duration.ofHours(12));
		verifierTerminee(lieu, idReprise, premier.id());
		assertThat(sms.tentatives).hasSize(4);
		assertThat(appeler(HttpMethod.POST, ROUTE, CREER, cleReprise, "Quiz vendredi !", 200).path("etat").asString())
				.isEqualTo("TERMINEE");
		var campagnes = appeler(HttpMethod.GET, ROUTE, LISTER, lieu.entetes(), null, 200).path("campagnes");
		assertThat(campagnes.valueStream().map(campagne -> campagne.path("id").asString()).toList())
				.containsExactly(idReprise, id, idImmediat);
	}

	@Test
	void reprendApresUnCommitDuResultatRefuseSansRenvoyerLeSms() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		UUID id = campagneDue(lieu, List.of(contactPour(1, NUMERO_1)));
		var tentatives = new CopyOnWriteArrayList<String>();
		var horlogeExecution = new HorlogeFactice(LUNDI_8H);
		var execution = executionAvec(horlogeExecution, (texte, numero) -> {
			tentatives.add(numero);
			return new EnvoiDeSms.Envoye("sms-simule");
		});
		jdbc.sql("""
				create function refuser_le_resultat_sms() returns trigger language plpgsql as $$
				begin
					raise exception 'Échec de commit simulé';
				end;
				$$
				""").update();
		try {
			jdbc.sql("""
					create constraint trigger resultat_sms_refuse after update on campagne_sms_envoi
					deferrable initially deferred for each row
					when (new.campagne_id = '%s' and new.statut = 'ENVOYE')
					execute function refuser_le_resultat_sms()
					""".formatted(id)).update();
			assertThat(execution.executer(id)).isTrue();
		} finally {
			jdbc.sql("drop trigger if exists resultat_sms_refuse on campagne_sms_envoi").update();
			jdbc.sql("drop function refuser_le_resultat_sms()").update();
		}
		var apresLaPanne = detail(lieu, id.toString());
		assertThat(apresLaPanne.path("campagne").path("etat").asString()).isEqualTo("EN_COURS");
		assertThat(apresLaPanne.path("campagne").path("envoiPrevuLe").asString())
				.isEqualTo(LUNDI_8H.plusSeconds(30).toString());
		assertThat(apresLaPanne.path("envois").isEmpty()).isTrue();

		execution.executer(id);
		assertThat(detail(lieu, id.toString()).path("envois").isEmpty()).isTrue();
		horlogeExecution.avancer(Duration.ofSeconds(30));
		execution.executer(id);

		assertThat(tentatives).containsExactly(NUMERO_1);
		verifierConfirmationInconnue(lieu, id, 0);
	}

	@Test
	void reprendUneTentativeInterrompueEtEnvoieAuContactSuivantHorsTransaction() throws Exception {
		var lieu = SessionAnimateurHttp.ouvrir(port, json);
		UUID id = campagneDue(lieu, List.of(contactPour(1, NUMERO_1), contactPour(2, NUMERO_2)));
		var tentatives = new CopyOnWriteArrayList<String>();
		var appelsAvecConnexion = new CopyOnWriteArrayList<Boolean>();
		var horlogeExecution = new HorlogeFactice(LUNDI_8H);
		var interruption = executionAvec(horlogeExecution, (texte, numero) -> {
			tentatives.add(numero);
			throw new AssertionError("Arrêt simulé pendant l’envoi");
		});
		assertThatThrownBy(() -> interruption.executer(id)).isInstanceOf(AssertionError.class);

		executionAvec(horlogeExecution, (texte, numero) -> {
			tentatives.add(numero);
			appelsAvecConnexion.add(TransactionSynchronizationManager.isActualTransactionActive()
					|| TransactionSynchronizationManager.hasResource(sourceDeDonnees));
			return new EnvoiDeSms.Envoye("sms-simule");
		}).executer(id);

		assertThat(tentatives).containsExactly(NUMERO_1, NUMERO_2);
		assertThat(appelsAvecConnexion).containsExactly(false);
		verifierConfirmationInconnue(lieu, id, 1);
	}

	private ExecutionCampagnes executionAvec(HorlogeFactice horlogeExecution, EnvoiDeSms prestataire) {
		return new ExecutionCampagnes(depot, contacts, prestataire, horlogeExecution, gestionnaire);
	}

	private UUID campagneDue(SessionAnimateurHttp lieu, List<ContactsDuLieu.Contact> destinataires) throws Exception {
		UUID lieuId = lieuId(lieu);
		contacts.parLieu.put(lieuId, destinataires);
		UUID id = UUID.randomUUID();
		depot.creer(lieuId, UUID.randomUUID(), new CampagneSms(id, MESSAGE, LUNDI_8H, LUNDI_8H,
				CampagneSms.Etat.PROGRAMMEE, 0, 0, 0), destinataires.stream().map(ContactsDuLieu.Contact::id).toList());
		return id;
	}

	private static ContactsDuLieu.Contact contactPour(int ordre, String numero) {
		return new ContactsDuLieu.Contact(new UUID(0, ordre), numero, LIEN + ordre);
	}

	private void verifierConfirmationInconnue(SessionAnimateurHttp lieu, UUID id, int envoyes) throws Exception {
		var detail = appeler(HttpMethod.GET, ROUTE + "/" + id, CONSULTER, lieu.entetes(), null, 200);
		var campagne = detail.path("campagne");
		assertThat(campagne.path("etat").asString()).isEqualTo("TERMINEE");
		assertThat(campagne.path("confirmationsInconnues").asInt()).isEqualTo(1);
		assertThat(campagne.path("echoues").asInt()).isZero();
		assertThat(campagne.path("envoyes").asInt()).isEqualTo(envoyes);
		assertThat(detail.path("envois").valueStream().filter(envoi ->
				"CONFIRMATION_INCONNUE".equals(envoi.path("statut").asString())).toList())
				.singleElement().satisfies(envoi -> {
					assertThat(envoi.path("contactId").asString()).isEqualTo(contactPour(1, NUMERO_1).id().toString());
					assertThat(envoi.path("motif").asString()).isNotBlank();
				});
	}

	private void verifierTerminee(SessionAnimateurHttp lieu, String id, UUID contactId) throws Exception {
		var detail = attendreEtat(lieu, id, "TERMINEE");
		assertThat(detail.path("campagne").path("envoyes").asInt()).isEqualTo(1);
		assertThat(detail.path("campagne").path("echoues").asInt()).isZero();
		assertThat(detail.path("envois").valueStream().map(envoi -> envoi.path("contactId").asString()).toList())
				.containsExactly(contactId.toString());
	}

	private JsonNode attendreEtat(SessionAnimateurHttp lieu, String id, String etat) throws Exception {
		return await().until(() -> detail(lieu, id), vue -> etat.equals(vue.path("campagne").path("etat").asString()));
	}

	private JsonNode detail(SessionAnimateurHttp lieu, String id) throws Exception {
		return appeler(HttpMethod.GET, ROUTE + "/" + id, CONSULTER, lieu.entetes(), null, 200);
	}

	private void attendreMinuteur() {
		await().until(() -> horloge.minuteursEnAttente() > 0);
	}

	private static HttpHeaders clePour(SessionAnimateurHttp lieu) {
		var entetes = lieu.entetes();
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		return entetes;
	}

	private UUID lieuId(SessionAnimateurHttp lieu) throws Exception {
		return UUID.fromString(appeler(HttpMethod.GET, "/api/animateurs/session", "consulterAnimateur",
				lieu.entetes(), null, 200).path("lieuId").asString());
	}

	private static void attendre(CountDownLatch signal) {
		try {
			assertThat(signal.await(10, TimeUnit.SECONDS)).isTrue();
		} catch (InterruptedException interruption) {
			Thread.currentThread().interrupt();
			throw new AssertionError(interruption);
		}
	}

	private JsonNode appeler(HttpMethod methode, String route, String operation, HttpHeaders entetes, String texte,
			int statut) throws Exception {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route)
				.headers(envoi -> envoi.addAll(entetes));
		if (texte != null) {
			requete.body(Map.of("texte", texte));
		}
		var reponse = requete.retrieve().onStatus(code -> code.isError(), (demande, refus) -> { }).toEntity(String.class);
		assertThat(reponse.getStatusCode().value()).isEqualTo(statut);
		assertThat(reponse.getHeaders().getCacheControl()).isEqualTo("no-store");
		ContratApi.verifier(CONTRAT, operation, reponse);
		return json.readTree(reponse.getBody());
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class PortsDeTest {
		@Bean
		@Primary
		HorlogeFactice horlogeCampagnes() {
			return new HorlogeFactice(SAMEDI_19H59);
		}

		@Bean
		@Primary
		ContactsFactices contactsFactices() {
			return new ContactsFactices();
		}

		@Bean
		SmsFactices smsFactices() {
			return new SmsFactices();
		}
	}

	static final class ContactsFactices implements ContactsDuLieu {
		private final Map<UUID, List<Contact>> parLieu = new ConcurrentHashMap<>();
		private final Map<UUID, Runnable> actions = new ConcurrentHashMap<>();

		@Override
		public List<Contact> eligibles(UUID lieuId) {
			return parLieu.getOrDefault(lieuId, List.of());
		}

		@Override
		public Optional<Contact> eligible(UUID lieuId, UUID contactId) {
			var action = actions.get(lieuId);
			if (action != null) {
				action.run();
			}
			return ContactsDuLieu.super.eligible(lieuId, contactId);
		}
	}

	static final class SmsFactices implements EnvoiDeSms {
		private final List<String> tentatives = new CopyOnWriteArrayList<>();
		private final Map<String, Runnable> actions = new ConcurrentHashMap<>();

		@Override
		public Resultat envoyer(String texte, String numeroInternational) {
			var action = actions.get(texte.lines().findFirst().orElseThrow());
			if (action != null) {
				action.run();
			}
			tentatives.add(texte);
			return NUMERO_2.equals(numeroInternational) ? new Echec("Échec de l’envoi.") : new Envoye("sms-simule");
		}
	}
}
