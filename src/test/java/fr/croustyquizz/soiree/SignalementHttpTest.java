package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Signalement d'un Joueur, Avertissement, changement de pseudo, classement sans suite et Exclusion (#31).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class SignalementHttpTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";
	private static final String ROUTE_SOIREES = "/api/soirees/";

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
	void nettoyer() {
		jdbc.update("delete from signalement_joueur");
		jdbc.update("delete from acces_ecran");
		jdbc.update("delete from joueur");
		jdbc.update("delete from soiree");
	}

	@Test
	void signalementRegroupementAvertissementEtChangementDePseudo() throws Exception {
		JsonNode soiree = soireeOuverte();
		String soireeId = soiree.path("id").asString();
		String code = soiree.path("codeAcces").asString();
		JsonNode lea = rejoindre(code, "Léa");
		JsonNode tom = rejoindre(code, "Tom");
		JsonNode nina = rejoindre(code, "Nina");

		String leaId = lea.at("/joueur/id").asString();
		String tomId = tom.at("/joueur/id").asString();
		String jetonLea = lea.path("jetonReconnexion").asString();
		String jetonTom = tom.path("jetonReconnexion").asString();
		String jetonNina = nina.path("jetonReconnexion").asString();
		String cleEcran = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/acces-ecran", null, null)
				.getBody();
		String secretEcran = json.readTree(cleEcran).path("cleEcran").asString();

		// 1. Un Joueur ne peut pas se signaler lui-même
		var autoSignalement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + leaId,
				Map.of("motif", "Moi-même"), jetonLea);
		ContratApi.verifier(CONTRAT, "signalerJoueur", autoSignalement);
		assertThat(autoSignalement.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(autoSignalement.getBody()).path("code").asString()).isEqualTo("SIGNALEMENT_INTERDIT");

		// 2. Léa signale Tom avec un motif
		var premierSignalement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + tomId,
				Map.of("motif", "Pseudo déplacé"), jetonLea);
		ContratApi.verifier(CONTRAT, "signalerJoueur", premierSignalement);
		assertThat(premierSignalement.getStatusCode().value()).isEqualTo(204);

		// 3. Léa ne peut pas signaler deux fois Tom
		var doublon = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + tomId,
				Map.of("motif", "Encore"), jetonLea);
		ContratApi.verifier(CONTRAT, "signalerJoueur", doublon);
		assertThat(doublon.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(doublon.getBody()).path("code").asString()).isEqualTo("SIGNALEMENT_DEJA_ENVOYE");

		// 4. Nina signale aussi Tom sans motif : la Console voit les Signalements regroupés (nombre = 2)
		var secondSignalement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + tomId,
				Map.of(), jetonNina);
		ContratApi.verifier(CONTRAT, "signalerJoueur", secondSignalement);
		assertThat(secondSignalement.getStatusCode().value()).isEqualTo(204);

		var etatConsole = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/console", null, null);
		ContratApi.verifier(CONTRAT, "retrouverEtatConsole", etatConsole);
		JsonNode signalementsConsole = json.readTree(etatConsole.getBody()).at("/vue/signalements");
		assertThat(signalementsConsole).hasSize(1);
		assertThat(signalementsConsole.at("/0/joueurId").asString()).isEqualTo(tomId);
		assertThat(signalementsConsole.at("/0/pseudo").asString()).isEqualTo("Tom");
		assertThat(signalementsConsole.at("/0/nombre").asInt()).isEqualTo(2);
		assertThat(signalementsConsole.at("/0/motifs")).hasSize(1);
		assertThat(signalementsConsole.at("/0/motifs/0").asString()).isEqualTo("Pseudo déplacé");

		// 5. L'Animateur envoie un Avertissement à Tom
		var avertissement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/avertissements/" + tomId, null, null);
		ContratApi.verifier(CONTRAT, "avertirJoueur", avertissement);
		assertThat(avertissement.getStatusCode().value()).isEqualTo(204);

		var etatManetteTom = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonTom);
		ContratApi.verifier(CONTRAT, "retrouverEtatManette", etatManetteTom);
		assertThat(json.readTree(etatManetteTom.getBody()).at("/vue/averti").asBoolean()).isTrue();

		// 6. Tom choisit un nouveau pseudo qui passe par le filtre de pseudos
		var memePseudo = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/pseudo",
				Map.of("pseudo", "tom"), jetonTom);
		ContratApi.verifier(CONTRAT, "changerPseudo", memePseudo);
		assertThat(memePseudo.getStatusCode().value()).isEqualTo(422);

		var dejaPris = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/pseudo",
				Map.of("pseudo", "Léa"), jetonTom);
		ContratApi.verifier(CONTRAT, "changerPseudo", dejaPris);
		assertThat(dejaPris.getStatusCode().value()).isEqualTo(409);

		var changement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/pseudo",
				Map.of("pseudo", "Thomas"), jetonTom);
		ContratApi.verifier(CONTRAT, "changerPseudo", changement);
		assertThat(changement.getStatusCode().value()).isEqualTo(200);
		assertThat(json.readTree(changement.getBody()).path("pseudo").asString()).isEqualTo("Thomas");

		// 7. L'Avertissement est levé et le nouveau pseudo remplace l'ancien sur l'Écran de salle
		var etatManetteApres = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonTom);
		ContratApi.verifier(CONTRAT, "retrouverEtatManette", etatManetteApres);
		assertThat(json.readTree(etatManetteApres.getBody()).at("/vue/averti").asBoolean()).isFalse();

		var etatSalle = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/salle", null, secretEcran);
		ContratApi.verifier(CONTRAT, "retrouverEtatSalle", etatSalle);
		assertThat(json.readTree(etatSalle.getBody()).at("/vue/joueurs").findValuesAsString("pseudo"))
				.containsExactly("Léa", "Thomas", "Nina");
	}

	@Test
	void classementSansSuiteEtExclusionDepuisUnSignalement() throws Exception {
		JsonNode soiree = soireeOuverte();
		String soireeId = soiree.path("id").asString();
		String code = soiree.path("codeAcces").asString();
		JsonNode lea = rejoindre(code, "Léa");
		JsonNode tom = rejoindre(code, "Tom");
		String tomId = tom.at("/joueur/id").asString();
		String jetonLea = lea.path("jetonReconnexion").asString();

		// Léa signale Tom, puis l'Animateur classe sans suite
		assertThat(envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + tomId,
				Map.of("motif", "Erreur"), jetonLea).getStatusCode().value()).isEqualTo(204);

		var classement = envoyer(HttpMethod.DELETE, ROUTE_SOIREES + soireeId + "/signalements/" + tomId, null, null);
		ContratApi.verifier(CONTRAT, "classerSignalements", classement);
		assertThat(classement.getStatusCode().value()).isEqualTo(204);

		var etatConsole = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/console", null, null);
		assertThat(json.readTree(etatConsole.getBody()).at("/vue/signalements")).isEmpty();

		// Le Signalement classé reste en base : Léa ne peut pas relancer le même
		var resignalement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + tomId,
				Map.of("motif", "Encore"), jetonLea);
		assertThat(resignalement.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(resignalement.getBody()).path("code").asString()).isEqualTo("SIGNALEMENT_DEJA_ENVOYE");
	}

	@Test
	void unJoueurAvertiEstBloqueParLeServeurEtLesRefusSontCouverts() throws Exception {
		JsonNode soiree = soireeOuverte();
		String soireeId = soiree.path("id").asString();
		String code = soiree.path("codeAcces").asString();
		JsonNode lea = rejoindre(code, "Léa");
		JsonNode tom = rejoindre(code, "Tom");
		String leaId = lea.at("/joueur/id").asString();
		String tomId = tom.at("/joueur/id").asString();
		String jetonLea = lea.path("jetonReconnexion").asString();
		String jetonTom = tom.path("jetonReconnexion").asString();

		// Un Joueur ne classe ni n'avertit : réservé à l'Animateur
		var classementJoueur = envoyer(HttpMethod.DELETE, ROUTE_SOIREES + soireeId + "/signalements/" + tomId, null, jetonLea);
		ContratApi.verifier(CONTRAT, "classerSignalements", classementJoueur);
		assertThat(classementJoueur.getStatusCode().value()).isEqualTo(403);
		var avertissementJoueur = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/avertissements/" + tomId, null, jetonLea);
		ContratApi.verifier(CONTRAT, "avertirJoueur", avertissementJoueur);
		assertThat(avertissementJoueur.getStatusCode().value()).isEqualTo(403);

		// Sans Avertissement, changer de pseudo est refusé
		var sansAvertissement = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/pseudo", Map.of("pseudo", "Thomas"), jetonTom);
		ContratApi.verifier(CONTRAT, "changerPseudo", sansAvertissement);
		assertThat(sansAvertissement.getStatusCode().value()).isEqualTo(409);

		// Un motif de plus de 120 caractères est refusé
		var motifTropLong = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + tomId,
				Map.of("motif", "x".repeat(121)), jetonLea);
		ContratApi.verifier(CONTRAT, "signalerJoueur", motifTropLong);
		assertThat(motifTropLong.getStatusCode().value()).isEqualTo(400);

		// Averti, Tom ne peut plus agir : le serveur refuse ses commandes sauf le changement de pseudo
		assertThat(envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/avertissements/" + tomId, null, null)
				.getStatusCode().value()).isEqualTo(204);
		var signalementDeLAverti = envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/signalements/" + leaId,
				Map.of(), jetonTom);
		assertThat(signalementDeLAverti.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(signalementDeLAverti.getBody()).path("code").asString()).isEqualTo("JOUEUR_AVERTI");

		// Une nouvelle arrivée avec le jeton gardé d'un Joueur averti est refusée en 409 JOUEUR_AVERTI sans créer de Joueur
		var nouvelleArrivee = envoyer(HttpMethod.POST, "/api/soirees/rejoindre",
				Map.of("codeAcces", code, "pseudo", "AutreTom"), jetonTom);
		ContratApi.verifier(CONTRAT, "rejoindreSoiree", nouvelleArrivee);
		assertThat(nouvelleArrivee.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(nouvelleArrivee.getBody()).path("code").asString()).isEqualTo("JOUEUR_AVERTI");
		var consoleAvantRenommage = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/console", null, null);
		assertThat(json.readTree(consoleAvantRenommage.getBody()).at("/vue/joueurs")).hasSize(2);

		// Sous verrou, le Buzz d'un Joueur averti est refusé en 409 JOUEUR_AVERTI sans modifier dernierBuzz
		var buzzAverti = envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/buzz",
				Map.of("envoiId", UUID.randomUUID().toString()), jetonTom);
		ContratApi.verifier(CONTRAT, "envoyerBuzz", buzzAverti);
		assertThat(buzzAverti.getStatusCode().value()).isEqualTo(409);
		assertThat(json.readTree(buzzAverti.getBody()).path("code").asString()).isEqualTo("JOUEUR_AVERTI");

		assertThat(envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonTom)
				.getStatusCode().value()).isEqualTo(200);
		assertThat(envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/pseudo", Map.of("pseudo", "Thomas"), jetonTom)
				.getStatusCode().value()).isEqualTo(200);

		// Une fois la Soirée terminée, l'Avertissement cesse et le Joueur peut s'inscrire comme Contact
		assertThat(envoyer(HttpMethod.PUT, ROUTE_SOIREES + soireeId + "/avertissements/" + tomId, null, null)
				.getStatusCode().value()).isEqualTo(204);
		assertThat(envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/manches",
				Map.of("mode", "KARAOKE"), null).getStatusCode().value()).isEqualTo(201);
		assertThat(envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/commandes",
				Map.of("action", "LANCER"), null).getStatusCode().value()).isEqualTo(200);
		assertThat(envoyer(HttpMethod.POST, ROUTE_SOIREES + soireeId + "/commandes",
				Map.of("action", "TERMINER"), null).getStatusCode().value()).isEqualTo(200);
		var manetteTerminee = envoyer(HttpMethod.GET, ROUTE_SOIREES + soireeId + "/etat/manette", null, jetonTom);
		assertThat(json.readTree(manetteTerminee.getBody()).at("/vue/averti").asBoolean()).isFalse();
	}

	private JsonNode soireeOuverte() {
		String id = json.readTree(envoyer(HttpMethod.POST, "/api/soirees",
				Map.of("titre", "Quiz du jeudi", "format", "SOLO", "pilotage", "MANUEL"), null).getBody())
				.path("id").asString();
		return json.readTree(envoyer(HttpMethod.POST, ROUTE_SOIREES + id + "/ouverture", null, null).getBody());
	}

	private JsonNode rejoindre(String code, String pseudo) {
		var reponse = envoyer(HttpMethod.POST, "/api/soirees/rejoindre", Map.of("codeAcces", code, "pseudo", pseudo), null);
		assertThat(reponse.getStatusCode().value()).isEqualTo(201);
		return json.readTree(reponse.getBody());
	}

	private ResponseEntity<String> envoyer(HttpMethod methode, String route, Object corps, String jeton) {
		var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
		if (jeton != null) {
			requete.header("Authorization", "Bearer " + jeton);
		} else if (!route.endsWith("/rejoindre")) {
			requete.headers(entetes -> entetes.addAll(animateur.entetes()));
		}
		if (route.endsWith("/ouverture") || route.endsWith("/commandes")) {
			requete.header("Idempotency-Key", UUID.randomUUID().toString());
		}
		if (corps != null) {
			requete.contentType(MediaType.APPLICATION_JSON).body(corps);
		}
		return requete.retrieve().onStatus(statut -> statut.isError(), (demande, reponse) -> { })
				.toEntity(String.class);
	}

}
