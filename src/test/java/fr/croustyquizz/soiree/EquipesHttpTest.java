package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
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

/** Choix de l'Équipe à l'arrivée en Format Équipe (#342, ADR 0015). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class EquipesHttpTest {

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
		jdbc.update("delete from acces_ecran");
		jdbc.update("delete from joueur");
		jdbc.update("delete from equipe");
		jdbc.update("delete from soiree");
	}

	@Test
	void leClassementGeneralClasseLesEquipesQuiGardentLesPointsDUnMembreExclu() throws Exception {
		JsonNode soiree = soireeOuverte("EQUIPE");
		String id = soiree.path("id").asString();
		String lea = rejoindre(soiree, "Léa");
		String tom = rejoindre(soiree, "Tom");
		String nina = rejoindre(soiree, "Nina");
		String croustillants = verifier("creerEquipe",
				envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Croustillants"), lea), 201).path("id").asString();
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", croustillants), tom), 204);
		String fondants = verifier("creerEquipe",
				envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Fondants"), nina), 201).path("id").asString();
		String manche = verifier("ajouterManche", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/manches",
				Map.of("mode", "BLIND_TEST"), null), 201).path("id").asString();

		// Les Modes de jeu attribuent leurs Points aux Joueurs ; le Classement les compte à leur Équipe.
		Map<String, UUID> ids = new HashMap<>();
		for (JsonNode joueur : console(id).path("joueurs")) {
			ids.put(joueur.path("pseudo").asString(), UUID.fromString(joueur.path("id").asString()));
		}
		jdbc.update("update manche_deroulement set points = ?::jsonb where manche_id = ?::uuid", json.writeValueAsString(
				List.of(points(ids.get("Léa"), 100, 3000), points(ids.get("Tom"), 40, 2000),
						points(ids.get("Nina"), 60, 1000))), manche);
		// Tom est exclu : il quitte les listes, mais son Équipe garde ses 40 Points. L'Exclusion republie la vue.
		verifier("exclureJoueur", envoyer(HttpMethod.PUT, "/api/soirees/" + id + "/exclusions/" + ids.get("Tom"),
				null, null), 204);

		JsonNode classement = console(id).path("classement");
		assertThat(classement.valueStream().map(ligne -> ligne.path("concurrentId").asString()))
				.containsExactly(croustillants, fondants);
		assertThat(classement.valueStream().map(ligne -> ligne.path("nom").asString()))
				.containsExactly("Les Croustillants", "Les Fondants");
		assertThat(classement.valueStream().map(ligne -> ligne.path("points").asLong())).containsExactly(140L, 60L);

		// Soirée lancée : les Croustillants ont des Points, ceux de leurs membres ; ils ne se suppriment plus (#343).
		jdbc.update("update soiree set etat = 'EN_COURS' where id = ?::uuid", id);
		var suppression = envoyer(HttpMethod.DELETE, equipes(id) + "/" + croustillants, null, null);
		ContratApi.verifier(CONTRAT, "supprimerEquipe", suppression);
		assertThat(suppression.getStatusCode().value()).isEqualTo(409);
		assertThat(console(id).path("equipes")).hasSize(2);
	}

	private static Map<String, Object> points(UUID joueur, int valeur, long tempsMs) {
		return Map.of("concurrentId", joueur.toString(), "valeur", valeur, "motif", "Titre trouvé", "bonneReponse", true,
				"tempsMs", tempsMs);
	}

	@Test
	void unJoueurCreeUneEquipeQuUnAutreRejointEtLaConsoleLesVoit() throws Exception {
		JsonNode soiree = soireeOuverte("EQUIPE");
		String id = soiree.path("id").asString();
		String lea = rejoindre(soiree, "Léa");
		String tom = rejoindre(soiree, "Tom");

		var creation = verifier("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", " Les Croustillants "), lea),
				201);
		String croustillants = creation.path("id").asString();
		assertThat(creation.path("nom").asString()).isEqualTo("Les Croustillants");
		// Un envoi répété rend l'Équipe dont Léa est membre.
		assertThat(verifier("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Croustillants"), lea),
				200)).isEqualTo(creation);
		verifierRefus("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "les CROUSTILLANTS"), tom),
				409, "NOM_DEJA_PRIS");
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", croustillants), tom), 204);
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", croustillants), tom), 204);

		JsonNode vue = console(id);
		assertThat(vue.path("equipes")).hasSize(1);
		assertThat(vue.path("equipes").get(0).path("nom").asString()).isEqualTo("Les Croustillants");
		assertThat(vue.path("joueurs").valueStream().map(joueur -> joueur.path("equipeId").asString()))
				.containsOnly(croustillants);
	}

	@Test
	void uneFoisLaSoireeLanceeLEquipeEstFigeeEtUnJoueurSansEquipeNeBuzzePas() throws Exception {
		JsonNode soiree = soireeOuverte("EQUIPE");
		String id = soiree.path("id").asString();
		String lea = rejoindre(soiree, "Léa");
		String nina = rejoindre(soiree, "Nina");
		String tom = rejoindre(soiree, "Tom");
		String croustillants = verifier("creerEquipe",
				envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Croustillants"), lea), 201).path("id").asString();
		String fondants = verifier("creerEquipe",
				envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Fondants"), nina), 201).path("id").asString();
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", fondants), tom), 204);
		// Avant le lancement, Nina change d'avis librement ; les Fondants restent, Tom en est encore membre.
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", croustillants), nina), 204);
		assertThat(console(id).path("equipes")).hasSize(2);

		String sam = rejoindre(soiree, "Sam");
		UUID buzzSansEquipe = UUID.randomUUID();
		verifierRefus("envoyerBuzz", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/buzz",
				Map.of("envoiId", buzzSansEquipe), sam), 409, "EQUIPE_REQUISE");
		// Le refus est retenu : le même envoi, rejoué après l'adhésion, le rend encore ; un nouvel envoi buzze.
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", croustillants), sam), 204);
		verifierRefus("envoyerBuzz", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/buzz",
				Map.of("envoiId", buzzSansEquipe), sam), 409, "EQUIPE_REQUISE");
		verifier("envoyerBuzz", envoyer(HttpMethod.POST, "/api/soirees/" + id + "/buzz",
				Map.of("envoiId", UUID.randomUUID()), sam), 200);

		String zoe = rejoindre(soiree, "Zoé");
		jdbc.update("update soiree set etat = 'EN_COURS' where id = ?::uuid", id);
		verifierRefus("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", fondants), nina), 409,
				"ETAT_INCOMPATIBLE");
		// Une retardataire sans Équipe en choisit une, puis la sienne est figée.
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", fondants), zoe), 204);
		verifierRefus("choisirEquipe", envoyer(HttpMethod.PUT, equipe(id), Map.of("equipeId", croustillants), zoe), 409,
				"ETAT_INCOMPATIBLE");
	}

	@Test
	void uneEquipeQuitteeParSonDernierMembreDisparaitEtLeNombreDEquipesEstPlafonne() throws Exception {
		JsonNode soiree = soireeOuverte("EQUIPE");
		String id = soiree.path("id").asString();
		String lea = rejoindre(soiree, "Léa");
		verifier("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Croustillants"), lea), 201);
		verifier("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Fondants"), lea), 201);
		// Léa était seule : avant le lancement, l'Équipe qu'elle quitte disparaît au lieu de s'accumuler.
		assertThat(console(id).path("equipes").valueStream().map(equipe -> equipe.path("nom").asString()))
				.containsExactly("Les Fondants");
		// Exclue avant le lancement, Léa quitte son Équipe, qui disparaît avec elle (#11).
		String idLea = console(id).path("joueurs").get(0).path("id").asString();
		verifier("exclureJoueur", envoyer(HttpMethod.PUT, "/api/soirees/" + id + "/exclusions/" + idLea, null, null), 204);
		assertThat(console(id).path("equipes")).isEmpty();

		// Après l'Exclusion de Léa, la Soirée n'a plus d'Équipe : on la remplit jusqu'au plafond.
		for (int i = 0; i < ServiceDesEquipes.EQUIPES_MAX; i++) {
			jdbc.update("insert into equipe (id, soiree_id, nom, nom_normalise, creee_le) values (?, ?::uuid, ?, ?, now())",
					UUID.randomUUID(), id, "Équipe " + i, "equipe " + i);
		}
		String tom = rejoindre(soiree, "Tom");
		verifierRefus("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Une de trop"), tom), 409,
				"LIMITE_ATTEINTE");
	}

	@Test
	void horsFormatEquipeLaCreationEstRefuseeEtLaVueNaPasDEquipes() throws Exception {
		JsonNode solo = soireeOuverte("SOLO");
		String id = solo.path("id").asString();
		String lea = rejoindre(solo, "Léa");
		verifierRefus("creerEquipe", envoyer(HttpMethod.POST, equipes(id), Map.of("nom", "Les Croustillants"), lea),
				409, "ETAT_INCOMPATIBLE");
		assertThat(console(id).has("equipes")).isFalse();
		assertThat(console(id).path("joueurs").get(0).has("equipeId")).isFalse();
	}

	@Test
	void unNomVideOuUneEquipeInconnueSontRefuses() throws Exception {
		// Une Salle n'accueille qu'une Soirée ouverte à la fois : un test, une Soirée.
		JsonNode equipe = soireeOuverte("EQUIPE");
		String autre = equipe.path("id").asString();
		String tom = rejoindre(equipe, "Tom");
		verifierRefus("creerEquipe", envoyer(HttpMethod.POST, equipes(autre), Map.of("nom", "   "), tom), 422,
				"DONNEES_INVALIDES");
		verifierRefus("choisirEquipe", envoyer(HttpMethod.PUT, equipe(autre), Map.of("equipeId", UUID.randomUUID()), tom),
				404, "RESSOURCE_INTROUVABLE");
		assertThat(console(autre).path("joueurs").get(0).path("equipeId").isNull()).isTrue();
	}

	private static String equipes(String soireeId) {
		return "/api/soirees/" + soireeId + "/equipes";
	}

	private static String equipe(String soireeId) {
		return "/api/soirees/" + soireeId + "/equipe";
	}

	private JsonNode console(String soireeId) throws Exception {
		return verifier("retrouverEtatConsole", envoyer(HttpMethod.GET, "/api/soirees/" + soireeId + "/etat/console",
				null, null), 200).path("vue");
	}

	private JsonNode soireeOuverte(String format) {
		String id = json.readTree(envoyer(HttpMethod.POST, "/api/soirees",
				Map.of("titre", "Quiz du jeudi", "format", format, "pilotage", "MANUEL"), null).getBody())
				.path("id").asString();
		return json.readTree(envoyer(HttpMethod.POST, "/api/soirees/" + id + "/ouverture", null, null).getBody());
	}

	/** Rend le jeton du Joueur arrivé. */
	private String rejoindre(JsonNode soiree, String pseudo) {
		var reponse = envoyer(HttpMethod.POST, "/api/soirees/rejoindre",
				Map.of("codeAcces", soiree.path("codeAcces").asString(), "pseudo", pseudo), "");
		assertThat(reponse.getStatusCode().value()).as("arrivée de " + pseudo).isEqualTo(201);
		return json.readTree(reponse.getBody()).path("jetonReconnexion").asString();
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
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
		if (jeton == null) {
			requete.headers(entetes -> entetes.addAll(animateur.entetes()));
		} else if (!jeton.isEmpty()) {
			requete.header("Authorization", "Bearer " + jeton);
		}
		if (route.endsWith("/ouverture") || route.endsWith("/manches")) {
			requete.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		return requete.retrieve().onStatus(statut -> statut.isError(), (demande, reponse) -> { })
				.toEntity(String.class);
	}

}
