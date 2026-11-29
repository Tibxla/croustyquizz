package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Réglage de création et gestion des Équipes depuis la Console, et pouvoir délégué EQUIPES (#343, ADR 0015). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GestionDesEquipesHttpTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	private SessionAnimateurHttp animateur;

	@BeforeEach
	void connecterLAnimateur() throws Exception {
		animateur = SessionAnimateurHttp.ouvrir(port, json);
	}

	@AfterEach
	void toutEffacer() {
		jdbc.update("delete from tempsreel_delegation");
		jdbc.update("delete from acces_ecran");
		jdbc.update("delete from joueur");
		jdbc.update("delete from equipe");
		jdbc.update("delete from soiree");
	}

	@Test
	void lAnimateurPrepareLesEquipesQueLesJoueursRejoignentPuisLesRenommeEtLesSupprime() throws Exception {
		JsonNode creee = verifier("creerSoiree", envoyer(HttpMethod.POST, "/api/soirees", Map.of("titre", "Quiz du jeudi",
				"format", "EQUIPE", "pilotage", "MANUEL", "creationEquipes", "ANIMATEUR"), null), 201);
		String id = creee.path("id").asString();
		assertThat(creee.path("creationEquipes").asString()).isEqualTo("ANIMATEUR");
		// Dès la préparation, l'Animateur prépare une Équipe, sans en être membre.
		UUID cle = UUID.randomUUID();
		String gourmands = verifier("creerEquipePreparee", preparer(id, "Les Gourmands", null, cle), 201)
				.path("id").asString();

		JsonNode soiree = verifier("ouvrirSoiree", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/ouverture", null, null),
				200);
		JsonNode lea = rejoindre(soiree, "Léa");
		String jetonLea = lea.path("jetonReconnexion").asString();
		verifierRefus("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Fougueux"), jetonLea), 403,
				"ACCES_REFUSE");
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, "/api/soirees/" + id + "/equipe",
				Map.of("equipeId", gourmands), jetonLea), 204);

		JsonNode renommee = verifier("renommerEquipe", envoyer(HttpMethod.PUT, equipes(id) + "/" + gourmands,
				Map.of("nom", "Les Gourmets"), null), 200);
		assertThat(renommee.path("nom").asString()).isEqualTo("Les Gourmets");
		// Rejeu de la préparation après le renommage : le reçu initial, pas une seconde Équipe.
		assertThat(verifier("creerEquipePreparee", preparer(id, "Les Gourmands", null, cle), 201).path("id").asString())
				.isEqualTo(gourmands);
		assertThat(console(id).path("equipes")).hasSize(1);
		verifierRefus("creerEquipePreparee", preparer(id, "Les Gloutons", null, cle), 409, "ENVOI_REUTILISE");
		verifierRefus("renommerEquipe", envoyer(HttpMethod.PUT, equipes(id) + "/" + gourmands,
				Map.of("nom", "Les Gourmets"), jetonLea), 403, "ACCES_REFUSE");

		verifier("supprimerEquipe", envoyer(HttpMethod.DELETE, equipes(id) + "/" + gourmands, null, null), 204);
		JsonNode vue = console(id);
		assertThat(vue.path("equipes")).isEmpty();
		assertThat(vue.path("joueurs").get(0).path("equipeId").isNull()).isTrue();
		verifierRefus("supprimerEquipe", envoyer(HttpMethod.DELETE, equipes(id) + "/" + gourmands, null, null), 404,
				"RESSOURCE_INTROUVABLE");
	}

	@Test
	void unJoueurDelegueEquipesGereLesEquipesALaPlaceDeLAnimateur() throws Exception {
		JsonNode creee = verifier("creerSoiree", envoyer(HttpMethod.POST, "/api/soirees", Map.of("titre", "Box du samedi",
				"format", "EQUIPE", "pilotage", "MANUEL", "creationEquipes", "ANIMATEUR"), null), 201);
		String id = creee.path("id").asString();
		JsonNode soiree = verifier("ouvrirSoiree", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/ouverture", null, null),
				200);
		JsonNode alize = rejoindre(soiree, "Alizé");
		String jetonAlize = alize.path("jetonReconnexion").asString();
		verifier("attribuerDelegation", envoyer(HttpMethod.PUT, "/api/soirees/" + id + "/delegations/"
				+ alize.at("/joueur/id").asString(), Map.of("pouvoirs", List.of("EQUIPES")), null), 200);

		// Le parcours personnel reste fermé avec le réglage ANIMATEUR, même délégué : Alizé prépare, sans adhérer.
		verifierRefus("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Rouges"), jetonAlize), 403,
				"ACCES_REFUSE");
		String rouges = verifier("creerEquipePreparee", preparer(id, "Les Rouges", jetonAlize, UUID.randomUUID()), 201)
				.path("id").asString();
		String bleus = verifier("creerEquipePreparee", preparer(id, "Les Bleus", jetonAlize, UUID.randomUUID()), 201)
				.path("id").asString();
		assertThat(console(id).path("joueurs").get(0).path("equipeId").isNull()).isTrue();
		verifier("renommerEquipe", envoyer(HttpMethod.PUT, equipes(id) + "/" + rouges, Map.of("nom", "Les Écarlates"),
				jetonAlize), 200);

		// Membre des Écarlates, Alizé ne les supprime pas : elle s'en libérerait. L'Animateur, lui, le peut.
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, "/api/soirees/" + id + "/equipe", Map.of("equipeId", rouges),
				jetonAlize), 204);
		verifierRefus("supprimerEquipe", envoyer(HttpMethod.DELETE, equipes(id) + "/" + rouges, null, jetonAlize), 403,
				"ACCES_REFUSE");
		verifier("supprimerEquipe", envoyer(HttpMethod.DELETE, equipes(id) + "/" + bleus, null, jetonAlize), 204);
		verifier("supprimerEquipe", envoyer(HttpMethod.DELETE, equipes(id) + "/" + rouges, null, null), 204);
		assertThat(console(id).path("equipes")).isEmpty();
	}

	@Test
	void leReglageSeChoisitParLAnimateurAvantLeLancement() throws Exception {
		JsonNode creee = verifier("creerSoiree", envoyer(HttpMethod.POST, "/api/soirees", Map.of("titre", "Quiz du jeudi",
				"format", "EQUIPE", "pilotage", "MANUEL"), null), 201);
		String id = creee.path("id").asString();
		assertThat(creee.path("creationEquipes").asString()).isEqualTo("JOUEURS");
		verifierRefus("creerEquipePreparee", preparer(id, "Les Gourmands", null, UUID.randomUUID()), 409,
				"ETAT_INCOMPATIBLE");
		String reglage = "/api/soirees/" + id + "/creation-equipes";
		verifier("reglerCreationEquipes", envoyer(HttpMethod.PUT, reglage, Map.of("creationEquipes", "ANIMATEUR"), null),
				204);
		verifier("reglerCreationEquipes", envoyer(HttpMethod.PUT, reglage, Map.of("creationEquipes", "ANIMATEUR"), null),
				204);

		JsonNode soiree = verifier("ouvrirSoiree", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/ouverture", null, null),
				200);
		assertThat(console(id).path("soiree").path("creationEquipes").asString()).isEqualTo("ANIMATEUR");
		String jetonTom = rejoindre(soiree, "Tom").path("jetonReconnexion").asString();
		verifierRefus("reglerCreationEquipes", envoyer(HttpMethod.PUT, reglage, Map.of("creationEquipes", "JOUEURS"),
				jetonTom), 403, "ACCES_REFUSE");

		// Une Équipe préparée reste quand son dernier membre la quitte, même le réglage repassé à JOUEURS.
		String gourmands = verifier("creerEquipePreparee", preparer(id, "Les Gourmands", null, UUID.randomUUID()), 201)
				.path("id").asString();
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, "/api/soirees/" + id + "/equipe", Map.of("equipeId", gourmands),
				jetonTom), 204);
		verifier("reglerCreationEquipes", envoyer(HttpMethod.PUT, reglage, Map.of("creationEquipes", "JOUEURS"), null), 204);
		verifier("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Fougueux"), jetonTom), 201);
		assertThat(console(id).path("equipes").valueStream().map(equipe -> equipe.path("nom").asString()))
				.containsExactly("Les Gourmands", "Les Fougueux");

		jdbc.update("update soiree set etat = 'EN_COURS' where id = ?::uuid", id);
		verifierRefus("reglerCreationEquipes", envoyer(HttpMethod.PUT, reglage, Map.of("creationEquipes", "JOUEURS"), null),
				409, "ETAT_INCOMPATIBLE");
	}

	private ResponseEntity<String> preparer(String soireeId, String nom, String jeton, UUID cle) {
		return envoyer(HttpMethod.POST, equipes(soireeId) + "/preparees", Map.of("nom", nom), jeton,
				Map.of("Idempotency-Key", cle.toString()));
	}

	private static String equipes(String soireeId) {
		return "/api/soirees/" + soireeId + "/equipes";
	}

	private JsonNode console(String soireeId) throws Exception {
		return verifier("retrouverEtatConsole", envoyer(HttpMethod.GET, "/api/soirees/" + soireeId + "/etat/console",
				null, null), 200).path("vue");
	}

	private JsonNode rejoindre(JsonNode soiree, String pseudo) {
		var reponse = envoyer(HttpMethod.POST, "/api/soirees/rejoindre",
				Map.of("codeAcces", soiree.path("codeAcces").asString(), "pseudo", pseudo), "");
		assertThat(reponse.getStatusCode().value()).as("arrivée de " + pseudo).isEqualTo(201);
		return json.readTree(reponse.getBody());
	}

	private JsonNode verifier(String operation, ResponseEntity<String> reponse, int statut) throws Exception {
		assertThat(reponse.getStatusCode().value()).as(operation + " : " + reponse.getBody()).isEqualTo(statut);
		ContratApi.verifier(CONTRAT, operation, reponse);
		return reponse.getBody() == null ? json.nullNode() : json.readTree(reponse.getBody());
	}

	private void verifierRefus(String operation, ResponseEntity<String> reponse, int statut, String code)
			throws Exception {
		assertThat(verifier(operation, reponse, statut).path("code").asString()).isEqualTo(code);
	}

	/** Jeton nul : session de l'Animateur ; jeton vide : aucune identité, comme une arrivée. */
	private ResponseEntity<String> envoyer(HttpMethod methode, String route, Object corps, String jeton) {
		return envoyer(methode, route, corps, jeton, Map.of());
	}

	private ResponseEntity<String> envoyer(HttpMethod methode, String route, Object corps, String jeton,
			Map<String, String> entetesEnPlus) {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
		entetesEnPlus.forEach(requete::header);
		if (jeton == null) {
			requete.headers(entetes -> entetes.addAll(animateur.entetes()));
		} else if (!jeton.isEmpty()) {
			requete.header("Authorization", "Bearer " + jeton);
		}
		if (route.endsWith("/ouverture")) {
			requete.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		return requete.retrieve().onStatus(statut -> statut.isError(), (demande, reponse) -> { })
				.toEntity(String.class);
	}

}
