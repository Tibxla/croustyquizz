package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.karaoke.Chanson;
import fr.croustyquizz.karaoke.ContenuKaraoke;
import fr.croustyquizz.karaoke.EtatParoles;
import fr.croustyquizz.karaoke.IdentifiantsChanson;
import fr.croustyquizz.karaoke.LigneParoles;
import fr.croustyquizz.karaoke.SourceDeParoles;
import fr.croustyquizz.manche.HorlogeFactice;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, HeureDeFinHttpTest.Configuration.class})
class HeureDeFinHttpTest {
	private static final String SOIREES = "/api/soirees";
	@LocalServerPort private int port;
	@Autowired private JsonMapper json;
	@Autowired private HorlogeFactice horloge;
	@Autowired private EcheancesDeSoiree echeances;
	@MockitoBean private SourceDeParoles paroles;
	private SessionAnimateurHttp animateur;
	private RestClient client;

	@BeforeEach
	void ouvrirUneSession() throws Exception {
		animateur = SessionAnimateurHttp.ouvrir(port, json);
		client = RestClient.create("http://localhost:" + port);
	}

	@Test
	void creeEtRelitUneSoireeAvecUneSalleChoisieEtUneHeureDeFin() throws Exception {
		Instant heureFin = horloge.maintenant().plusSeconds(3600);
		var salle = envoyer("declarerSalle", HttpMethod.POST, "/api/salles", animateur.entetes(), Map.of("nom", "Box des Balcons"), 201);
		var creation = envoyer("creerSoiree", HttpMethod.POST, SOIREES, animateur.entetes(),
				Map.of("titre", "Soirée en box", "format", "SOLO", "pilotage", "LIBRE_SERVICE",
						"salleId", salle.path("id").asString(), "heureFin", heureFin.toString()), 201);
		assertThat(creation.path("salle")).isEqualTo(salle);
		assertThat(creation.path("heureFin").asString()).isEqualTo(heureFin.toString());
		var lecture = consulter(chemin(creation));
		assertThat(lecture.path("salle")).isEqualTo(salle);
		assertThat(lecture.path("heureFin")).isEqualTo(creation.path("heureFin"));
	}

	@Test
	void fixeUneHeureDeFinApresLaCreationSansEcheance() throws Exception {
		var creation = envoyer("creerSoiree", HttpMethod.POST, SOIREES, animateur.entetes(),
				Map.of("titre", "Soirée sans échéance", "format", "SOLO", "pilotage", "MANUEL"), 201);
		assertThat(creation.has("heureFin")).isFalse();
		String chemin = chemin(creation);
		Instant heureFin = horloge.maintenant().plusSeconds(60);
		modifier(chemin, avecCle(animateur.entetes()), heureFin, 200);
		assertThat(consulter(chemin).path("heureFin").asString()).isEqualTo(heureFin.toString());
	}

	@Test
	void refuseUneHeureNumeriqueOuSansFuseauEtUneEcheancePasseeALaCreation() throws Exception {
		var creation = creer(horloge.maintenant().plusSeconds(3600), 201);
		for (var valeur : List.of(1_800_000_000, "2026-11-28T22:00:00")) {
			var refus = envoyer("modifierHeureDeFin", HttpMethod.PUT, chemin(creation) + "/heure-fin",
					avecCle(animateur.entetes()), Map.of("heureFin", valeur), 400);
			assertThat(refus.path("code").asString()).isEqualTo("REQUETE_INVALIDE");
		}
		assertThat(creer(horloge.maintenant().minusSeconds(1), 422).path("code").asString()).isEqualTo("DONNEES_INVALIDES");
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void termineLaSoireePendantUnPassageMemeEnPause(boolean enPause) throws Exception {
		String chemin = chemin(creer(horloge.maintenant().plusSeconds(10), 201));
		var joueur = ouvrirEtRejoindre(chemin);
		String manche = ajouterEtLancer(chemin);
		String chansonId = IdentifiantsChanson.encoder(316);
		var chanson = new Chanson(chansonId, 316L, "La traversée", "Les Balcons", null, 120_000L,
				EtatParoles.SYNCHRONISEES);
		when(paroles.charger(316)).thenReturn(Optional.of(new ContenuKaraoke(chanson, List.of(new LigneParoles(0, "Sur le quai")))));
		var inscription = envoyer("inscrirePassage", HttpMethod.POST, manche + "/passages", joueur,
				Map.of("envoiId", UUID.randomUUID(), "chansonId", chansonId), 201);
		String passage = manche + "/passages/" + inscription.path("passageId").asString();
		var courant = captureConsole(chemin).at("/karaoke/courant");
		envoyer("confirmerPresencePassage", HttpMethod.POST, passage + "/presence", joueur,
				Map.of("envoiId", UUID.randomUUID(), "etapeId", courant.path("etapeId").asString(),
						"numeroModification", courant.path("numeroModification").asInt()), 200);
		assertThat(captureConsole(chemin).at("/karaoke/courant/etat").asString()).isEqualTo("EN_COURS");
		if (enPause) {
			envoyer("piloterManche", HttpMethod.POST, manche + "/commandes", avecCle(animateur.entetes()),
					Map.of("action", "METTRE_EN_PAUSE", "etapeId", courant.path("etapeId").asString()), 200);
			assertThat(captureConsole(chemin).at("/mancheActive/etat").asString()).isEqualTo("EN_PAUSE");
		}
		horloge.avancer(Duration.ofSeconds(9));
		assertThat(consulter(chemin).path("etat").asString()).isEqualTo("EN_COURS");
		horloge.avancer(Duration.ofSeconds(1));
		var finale = captureConsole(chemin);
		assertThat(finale.at("/soiree/etat").asString()).isEqualTo("TERMINEE");
		assertThat(finale.at("/programme/0/etat").asString()).isEqualTo("TERMINEE");
		assertThat(finale.path("mancheActive").isNull()).isTrue();
		assertThat(finale.path("classement").isArray()).isTrue();
		var salle = envoyer("retrouverEtatSalle", HttpMethod.GET, chemin + "/etat/salle", joueur, null, 200);
		var manette = envoyer("retrouverEtatManette", HttpMethod.GET, chemin + "/etat/manette", joueur, null, 200);
		assertThat(salle.at("/vue/soiree")).isEqualTo(finale.path("soiree"));
		assertThat(manette.at("/vue/soiree")).isEqualTo(finale.path("soiree"));
	}

	@Test
	void lHeureDeFinPrimeMemeSiLeRappelDeTransitionSePresenteEnPremier() throws Exception {
		String chemin = chemin(envoyer("creerSoiree", HttpMethod.POST, SOIREES, animateur.entetes(),
				Map.of("titre", "Soirée en Automatique", "format", "SOLO", "pilotage", "AUTOMATIQUE"), 201));
		var joueur = ouvrirEtRejoindre(chemin);
		String premiere = ajouterManche(chemin);
		ajouterManche(chemin);
		commande("piloterSoiree", chemin, animateur.entetes(), "LANCER", 200);
		commande("piloterManche", premiere, animateur.entetes(), "TERMINER", 200);
		var transition = captureConsole(chemin).path("transitionManche");
		assertThat(transition.path("modeSuivant").asString()).isEqualTo("KARAOKE");
		Instant heureFin = Instant.parse(transition.path("finPrevueLe").asString());
		modifier(chemin, avecCle(animateur.entetes()), heureFin, 200);
		horloge.avancer(Duration.between(horloge.maintenant(), heureFin));
		var finale = captureConsole(chemin);
		assertThat(finale.at("/soiree/etat").asString()).isEqualTo("TERMINEE");
		assertThat(finale.at("/programme/1/etat").asString()).isEqualTo("EN_ATTENTE");
		assertThat(finale.path("transitionManche").isNull()).isTrue();
		var salle = envoyer("retrouverEtatSalle", HttpMethod.GET, chemin + "/etat/salle", joueur, null, 200);
		var manette = envoyer("retrouverEtatManette", HttpMethod.GET, chemin + "/etat/manette", joueur, null, 200);
		assertThat(salle.at("/vue/transitionManche").isNull()).isTrue();
		assertThat(manette.at("/vue/transitionManche").isNull()).isTrue();
	}

	@Test
	void laProlongationJusteAvantLEcheanceRemplaceLeMinuteur() throws Exception {
		Instant initiale = horloge.maintenant().plusSeconds(10);
		String chemin = chemin(creer(initiale, 201));
		ouvrirEtRejoindre(chemin);
		ajouterEtLancer(chemin);
		horloge.avancer(Duration.ofSeconds(9));
		Instant prolongee = initiale.plusSeconds(15 * 60);
		var entetes = avecCle(animateur.entetes());
		var recu = modifier(chemin, entetes, prolongee, 200);
		assertThat(modifier(chemin, entetes, prolongee, 200)).isEqualTo(recu);
		assertThat(modifier(chemin, entetes, prolongee.plusSeconds(1), 409).path("code").asString())
				.isEqualTo("ENVOI_REUTILISE");
		horloge.avancer(Duration.ofSeconds(1));
		assertThat(captureConsole(chemin).at("/soiree/heureFin").asString()).isEqualTo(prolongee.toString());
		assertThat(consulter(chemin).path("etat").asString()).isEqualTo("EN_COURS");
		horloge.avancer(Duration.ofMinutes(15));
		assertThat(consulter(chemin).path("etat").asString()).isEqualTo("TERMINEE");
		assertThat(modifier(chemin, avecCle(animateur.entetes()), prolongee.plusSeconds(10), 409).path("code").asString())
				.isEqualTo("ETAT_INCOMPATIBLE");
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void reprendLEcheancePersistanteApresRedemarrage(boolean echuePendantLArret) throws Exception {
		String chemin = chemin(creer(horloge.maintenant().plusSeconds(10), 201));
		echeances.arreter();
		horloge.avancer(Duration.ofSeconds(echuePendantLArret ? 11 : 9));
		assertThat(consulter(chemin).path("etat").asString()).isEqualTo("PREPARATION");
		echeances.reprendreAuDemarrage();
		if (!echuePendantLArret) {
			assertThat(consulter(chemin).path("etat").asString()).isEqualTo("PREPARATION");
			horloge.avancer(Duration.ofSeconds(1));
		}
		var terminee = consulter(chemin);
		assertThat(terminee.path("etat").asString()).isEqualTo("TERMINEE");
		assertThat(terminee.path("codeAcces").isNull()).isTrue();
	}

	@Test
	void refuseLeJoueurMemeEnLibreServiceEtExigeLeCsrfDeLAnimateur() throws Exception {
		Instant heureFin = horloge.maintenant().plusSeconds(60);
		String chemin = chemin(creer(heureFin, 201));
		var joueur = ouvrirEtRejoindre(chemin);
		ajouterEtLancer(chemin);
		assertThat(modifier(chemin, avecCle(joueur), heureFin.plusSeconds(10), 403).path("code").asString())
				.isEqualTo("ACCES_REFUSE");
		assertThat(commande("piloterSoiree", chemin, joueur, "TERMINER", 403).path("code").asString())
				.isEqualTo("ACCES_REFUSE");
		var sansCsrf = avecCle(animateur.entetes());
		sansCsrf.remove("X-CSRF-TOKEN");
		assertThat(modifier(chemin, sansCsrf, heureFin.plusSeconds(10), 403).path("code").asString())
				.isEqualTo("CSRF_INVALIDE");
		assertThat(modifier(chemin, avecCle(animateur.entetes()), horloge.maintenant(), 422).path("code").asString())
				.isEqualTo("DONNEES_INVALIDES");
		assertThat(consulter(chemin).path("heureFin").asString()).isEqualTo(heureFin.toString());
	}

	private HttpHeaders ouvrirEtRejoindre(String chemin) throws Exception {
		var ouverte = envoyer("ouvrirSoiree", HttpMethod.POST, chemin + "/ouverture", avecCle(animateur.entetes()), null, 200);
		var arrivee = envoyer("rejoindreSoiree", HttpMethod.POST, SOIREES + "/rejoindre", new HttpHeaders(),
				Map.of("codeAcces", ouverte.path("codeAcces").asString(), "pseudo", "Camille"), 201);
		var joueur = new HttpHeaders();
		joueur.setBearerAuth(arrivee.path("jetonReconnexion").asString());
		return joueur;
	}

	private String ajouterEtLancer(String chemin) throws Exception {
		String manche = ajouterManche(chemin);
		commande("piloterSoiree", chemin, animateur.entetes(), "LANCER", 200);
		return manche;
	}

	private String ajouterManche(String chemin) throws Exception {
		var manche = envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", animateur.entetes(),
				Map.of("mode", "KARAOKE", "reglages", Map.of()), 201);
		return chemin + "/manches/" + manche.path("id").asString();
	}

	private JsonNode captureConsole(String chemin) throws Exception {
		return envoyer("retrouverEtatConsole", HttpMethod.GET, chemin + "/etat/console", animateur.entetes(), null, 200).path("vue");
	}

	private JsonNode modifier(String chemin, HttpHeaders entetes, Instant heureFin, int statut) throws Exception {
		return envoyer("modifierHeureDeFin", HttpMethod.PUT, chemin + "/heure-fin", entetes,
				Map.of("heureFin", heureFin.toString()), statut);
	}

	private JsonNode commande(String operation, String chemin, HttpHeaders entetes, String action, int statut) throws Exception {
		return envoyer(operation, HttpMethod.POST, chemin + "/commandes", avecCle(entetes), Map.of("action", action), statut);
	}

	private static HttpHeaders avecCle(HttpHeaders identite) {
		var entetes = new HttpHeaders();
		entetes.addAll(identite);
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		return entetes;
	}

	private JsonNode creer(Instant heureFin, int statut) throws Exception {
		return envoyer("creerSoiree", HttpMethod.POST, SOIREES, animateur.entetes(),
				Map.of("titre", "Soirée en box", "format", "SOLO", "pilotage", "LIBRE_SERVICE",
						"heureFin", heureFin.toString()), statut);
	}

	private JsonNode consulter(String chemin) throws Exception {
		return envoyer("consulterSoiree", HttpMethod.GET, chemin, animateur.entetes(), null, 200);
	}

	private static String chemin(JsonNode creation) {
		return SOIREES + "/" + creation.path("id").asString();
	}

	private JsonNode envoyer(String operation, HttpMethod methode, String chemin, HttpHeaders entetes,
			Object corps, int statut) throws Exception {
		var requete = client.method(methode).uri(chemin).headers(valeurs -> valeurs.addAll(entetes));
		if (corps != null) {
			requete.body(corps);
		}
		var reponse = requete.retrieve().onStatus(code -> code.isError(), (demande, resultat) -> { }).toEntity(String.class);
		ContratApi.verifier("docs/api/openapi.yaml", operation, reponse);
		assertThat(reponse.getStatusCode().value()).as(operation).isEqualTo(statut);
		return json.readTree(reponse.getBody());
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Configuration {
		@Bean @Primary
		HorlogeFactice horlogeDeFin() {
			return new HorlogeFactice(Instant.parse("2026-11-28T20:00:00Z"));
		}
	}
}
