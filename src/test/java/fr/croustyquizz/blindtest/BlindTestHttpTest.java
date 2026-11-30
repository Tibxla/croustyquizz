package fr.croustyquizz.blindtest;

import static fr.croustyquizz.Attentes.PLAFOND;
import static fr.croustyquizz.Attentes.PLAFOND_SECONDES;
import static fr.croustyquizz.Attentes.RETENUE_SECONDES;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.HorlogeFactice;
import fr.croustyquizz.manche.RegistreDesDeroulements;
import fr.croustyquizz.tempsreel.Canaux;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.tomcat.websocket.WsWebSocketContainer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Blind test de bout en bout (#177) sur une Soirée enregistrée : PostgreSQL, HTTP, STOMP, Horloge factice et
 * catalogue local. Chaque réponse est validée par le contrat, chaque vue de salle aussi.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("recette")
@Import({TestcontainersConfiguration.class, BlindTestHttpTest.Environnement.class})
class BlindTestHttpTest {

	private static final String CONTRAT = "docs/api/openapi.yaml";
	private static final Morceau HALO = new Morceau(3135556, "Halo", "Beyoncé",
			URI.create("https://e-cdns-images.dzcdn.net/images/cover/halo.jpg"));
	private static final Morceau GET_LUCKY = new Morceau(67238735, "Get Lucky", "Daft Punk", null);

	@LocalServerPort private int port;
	@Autowired private JsonMapper json;
	@Autowired private HorlogeFactice horloge;
	@Autowired private CatalogueDeTest catalogue;
	@Autowired private RegistreDesDeroulements registre;
	@Autowired private ServiceBlindTest service;
	private final WsWebSocketContainer conteneur = new WsWebSocketContainer();
	private final WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient(conteneur));
	private final List<StompSession> sessions = new ArrayList<>();
	/** Animateur du Lieu qui crée les Soirées : ses requêtes partent sans Bearer, avec sa session. */
	private SessionAnimateurHttp proprietaire;
	private final HttpClient clientHttp = HttpClient.newBuilder().connectTimeout(PLAFOND).build();
	private final RestClient http = clientHttp(clientHttp);

	@TestConfiguration(proxyBeanMethods = false)
	static class Environnement {
		@Bean @Primary HorlogeFactice horlogeDuBlindTest() { return new HorlogeFactice(); }
		@Bean @Primary CatalogueDeTest catalogueDeTest() { return new CatalogueDeTest(); }
	}

	/** Catalogue local : deux Morceaux, des pannes et des lenteurs à la demande ; jamais d'appel à Deezer. */
	static final class CatalogueDeTest implements CatalogueMusical {
		volatile boolean enPanne;
		volatile CountDownLatch retenue;
		final Set<Long> sansExtrait = ConcurrentHashMap.newKeySet();
		volatile List<String> invites = List.of();
		final AtomicInteger liensDemandes = new AtomicInteger();
		final AtomicInteger liensRendus = new AtomicInteger();
		/** Nombre de prochaines demandes de lien qui échouent hors du contrat du catalogue. */
		final AtomicInteger pannesImprevues = new AtomicInteger();

		@Override public List<Morceau> morceauxDePlaylist(long playlistId) {
			if (enPanne) { throw new SourceMusicaleIndisponible("Deezer ne répond pas."); }
			return List.of(HALO, GET_LUCKY);
		}
		@Override public List<Morceau> morceauxDuGenre(long genreId) { return morceauxDePlaylist(genreId); }
		@Override public List<Morceau> rechercher(String recherche, int limite) {
			if (enPanne) { throw new SourceMusicaleIndisponible("Deezer ne répond pas."); }
			return Stream.of(HALO, GET_LUCKY).filter(morceau -> !sansExtrait.contains(morceau.idDeezer()))
					.filter(morceau -> morceau.artiste().equalsIgnoreCase(recherche)).limit(limite).toList();
		}
		@Override public Optional<Morceau> morceau(long idDeezer) {
			if (enPanne) { throw new SourceMusicaleIndisponible("Deezer ne répond pas."); }
			return Stream.of(HALO, GET_LUCKY).filter(morceau -> morceau.idDeezer() == idDeezer)
					.filter(morceau -> !sansExtrait.contains(idDeezer)).findFirst();
		}
		@Override public Optional<ExtraitDeMorceau> extrait(long idDeezer) {
			liensDemandes.incrementAndGet();
			if (pannesImprevues.getAndUpdate(reste -> Math.max(0, reste - 1)) > 0) {
				throw new IllegalStateException("Panne imprévue du catalogue de test.");
			}
			try {
				CountDownLatch attente = retenue;
				if (attente != null && !attente.await(RETENUE_SECONDES, TimeUnit.SECONDS)) { throw new IllegalStateException("Retenue oubliée"); }
			} catch (InterruptedException interruption) {
				Thread.currentThread().interrupt();
			} finally {
				liensRendus.incrementAndGet();
			}
			// Artistes invités lus comme chez Deezer à la préparation du Morceau (#326), aucun par défaut.
			List<String> artistes = invites;
			return sansExtrait.contains(idDeezer) ? Optional.empty()
					: Optional.of(new ExtraitDeMorceau(URI.create("https://cdnt-preview.dzcdn.net/extrait.mp3?hdnea=exp=1~hmac="
							+ Long.toHexString(idDeezer * 31)), artistes));
		}
	}

	@BeforeEach
	void connecterLeProprietaire() throws Exception {
		proprietaire = SessionAnimateurHttp.ouvrir(port, json);
	}

	@BeforeEach
	void reinitialiserLeCatalogue() {
		catalogue.enPanne = false;
		catalogue.retenue = null;
		catalogue.sansExtrait.clear();
		catalogue.invites = List.of();
		catalogue.pannesImprevues.set(0);
	}

	@AfterEach
	void fermerLesConnexions() {
		CountDownLatch attente = catalogue.retenue;
		if (attente != null) { attente.countDown(); }
		for (var session : sessions) {
			if (session.isConnected()) { session.disconnect(); }
		}
		stomp.stop();
		conteneur.destroy();
		clientHttp.close();
	}

	// --- Parcours complet ---

	@Test
	void uneMancheDeDeuxMorceauxSeJoueDeBoutEnBout() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		Joueur sam = rejoindre(soiree, "Sam");
		JsonNode manche = verifier("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches", soiree.animateur(),
				Map.of("mode", "BLIND_TEST", "reglages", Map.of("source", Map.of("type", "PLAYLIST", "idDeezer", 908622995),
						"nombreMorceaux", 2)), null), 201);
		assertThat(manche.path("reglages").toString()).doesNotContain("Halo", "3135556", "67238735");
		String mancheId = manche.path("id").asString();
		var salle = abonner(soiree, "salle", soiree.cleEcran(), Canaux.salle(soiree.id()));
		lancer(soiree);

		// Morceau 1 : le lien est demandé hors du verrou, puis l'extrait part.
		JsonNode bloc = attendrePhase(soiree, "EXTRAIT", 1);
		String etape1 = bloc.path("etapeId").asString();
		assertThat(bloc.path("lienExtrait").asString()).startsWith("https://cdnt-preview.dzcdn.net/");
		Morceau premier = morceauRevele(soiree);

		JsonNode buzzLea = verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape1, UUID.randomUUID()), 200);
		assertThat(buzzLea.path("pseudo").asString()).isEqualTo("Léa");
		assertThat(buzzLea.path("rang").asInt()).isEqualTo(1);
		verifierRefus("envoyerBuzz", buzzer(soiree, sam, mancheId, etape1, UUID.randomUUID()), 409, "BUZZ_NON_AUTORISE");
		JsonNode captureSalle = capture(soiree, "salle", soiree.cleEcran());
		assertThat(captureSalle.path("vue").path("dernierBuzz")).isEqualTo(buzzLea);
		assertThat(captureSalle.path("vue").path("blindtest").path("phase").asString()).isEqualTo("PROPOSITION");
		JsonNode reglagesSalle = captureSalle.path("vue").path("mancheActive").path("reglages");
		assertThat(reglagesSalle.propertyNames()).containsExactlyInAnyOrder("source", "nombreMorceaux");
		assertThat(reglagesSalle.toString()).doesNotContain(premier.titre(), premier.artiste(),
				String.valueOf(premier.idDeezer()));

		// Brouillon : sa Manette le retrouve après un rechargement ; un rejeu plus ancien est ignoré.
		String proposition = soiree.route() + "/manches/" + mancheId + "/morceaux/" + etape1;
		verifier("deposerBrouillonProposition", envoyer(HttpMethod.PUT, proposition + "/brouillon", lea.jeton(),
				Map.of("numero", 2, "titre", "", "artistes", List.of(premier.artiste().toLowerCase())), null), 204);
		verifier("deposerBrouillonProposition", envoyer(HttpMethod.PUT, proposition + "/brouillon", lea.jeton(),
				Map.of("numero", 1, "titre", "", "artistes", List.of("rien")), null), 204);
		JsonNode manetteLea = capture(soiree, "manette", lea.jeton()).path("vue").path("blindtest");
		assertThat(manetteLea.path("aLaMain").asBoolean()).isTrue();
		assertThat(manetteLea.path("monBrouillon").path("numero").asInt()).isEqualTo(2);
		assertThat(manetteLea.path("monBrouillon").path("artistes").get(0).asString()).isEqualTo(premier.artiste().toLowerCase());

		// Léa trouve l'artiste mais laisse le titre vide : 40 points, et elle est bloquée.
		UUID envoiLea = UUID.randomUUID();
		JsonNode accuse = verifier("validerProposition", envoyer(HttpMethod.POST, proposition + "/proposition", lea.jeton(),
				Map.of("envoiId", envoiLea, "titre", "", "artistes", List.of(premier.artiste())), null), 200);
		assertThat(accuse.path("titre").asString()).isEqualTo("FAUX");
		assertThat(accuse.path("artiste").asString()).isEqualTo("JUSTE");
		assertThat(accuse.path("pointsGagnes").asInt()).isEqualTo(40);
		assertThat(verifier("validerProposition", envoyer(HttpMethod.POST, proposition + "/proposition", lea.jeton(),
				Map.of("envoiId", envoiLea, "titre", "", "artistes", List.of(premier.artiste())), null), 200)).isEqualTo(accuse);
		verifierRefus("envoyerBuzz", buzzer(soiree, lea, mancheId, etape1, UUID.randomUUID()), 409, "BUZZ_NON_AUTORISE");

		// Sam reprend la main ; son brouillon est jugé à l'échéance et termine le Morceau.
		JsonNode buzzSam = verifier("envoyerBuzz", buzzer(soiree, sam, mancheId, etape1, UUID.randomUUID()), 200);
		assertThat(buzzSam.path("rang").asInt()).isEqualTo(2);
		verifier("deposerBrouillonProposition", envoyer(HttpMethod.PUT, proposition + "/brouillon", sam.jeton(),
				Map.of("numero", 1, "titre", premier.titre().toUpperCase(), "artistes", List.of("")), null), 204);
		// L'artiste est trouvé : le formulaire de Sam n'a pas de champ Artiste, et la capture reste conforme au contrat.
		JsonNode manetteSam = capture(soiree, "manette", sam.jeton()).path("vue").path("blindtest");
		assertThat(manetteSam.path("champsArtiste").asInt()).isZero();
		assertThat(manetteSam.path("monBrouillon").path("artistes").valueStream().map(JsonNode::asString)).containsExactly("");
		horloge.avancer(Duration.ofSeconds(20));
		verifierRefus("validerProposition", envoyer(HttpMethod.POST, proposition + "/proposition", sam.jeton(),
				Map.of("envoiId", UUID.randomUUID(), "titre", premier.titre(), "artistes", List.of("")), null), 409, "HORS_DELAI");
		JsonNode console = capture(soiree, "console", soiree.animateur()).path("vue");
		assertThat(console.path("blindtest").path("phase").asString()).isEqualTo("REVELATION");
		assertThat(console.path("blindtest").path("joueursBloques").get(0).asString()).isEqualTo(lea.id().toString());
		assertThat(console.path("blindtest").path("partiesTrouvees")).hasSize(2);
		// La Révélation nomme tous les artistes lus à la préparation (#326), l'artiste principal en premier.
		assertThat(console.path("blindtest").path("revelation").path("artistes").valueStream().map(JsonNode::asString))
				.containsExactly(premier.artiste());
		assertThat(points(console, "Sam")).isEqualTo(60);
		assertThat(points(console, "Léa")).isEqualTo(40);

		// Morceau 2 : PASSER_ETAPE pendant la Révélation ; un Buzz parti pendant le Morceau 1 est périmé.
		verifier("piloterManche", piloter(soiree, mancheId, "PASSER_ETAPE", etape1), 200);
		JsonNode second = attendrePhase(soiree, "EXTRAIT", 2);
		assertThat(second.path("etapeId").asString()).isNotEqualTo(etape1);
		verifierRefus("envoyerBuzz", buzzer(soiree, lea, mancheId, etape1, UUID.randomUUID()), 409, "COMMANDE_PERIMEE");
		assertThat(second.path("partiesTrouvees")).isEmpty();

		// Chaque vue de salle publiée respecte le contrat et ne dit rien du Morceau avant sa Révélation.
		List<String> attendus = List.of("manche-demarree", "morceau-ouvert", "buzz-recu", "proposition-jugee",
				"buzz-recu", "morceau-revele", "morceau-en-preparation", "morceau-ouvert");
		List<String> types = new ArrayList<>();
		// La série est lue jusqu'à son dernier type attendu, sous le plafond : une diffusion en retard ne la tronque pas.
		long limite = System.nanoTime() + PLAFOND.toNanos();
		int trouves = 0;
		while (trouves < attendus.size()) {
			JsonNode evenement = salle.poll(limite - System.nanoTime(), TimeUnit.NANOSECONDS);
			if (evenement == null) { break; }
			String type = evenement.path("type").asString();
			types.add(type);
			if (type.equals(attendus.get(trouves))) { trouves++; }
			verifierVueSalle(evenement.path("donnees"));
		}
		assertThat(types).containsSubsequence(attendus);
		assertThat(types).doesNotContain("brouillon-depose");
	}

	@Test
	void apresLaFinDeLaMancheBrouillonEtPropositionSontPerimes() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		String etape = attendrePhase(soiree, "EXTRAIT", 1).path("etapeId").asString();
		verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 200);

		verifier("piloterManche", piloter(soiree, mancheId, "TERMINER", etape), 200);

		// Comme le Buzz : un Morceau qui n'est plus affiché passe avant l'état de la Manche (contrat, ordre des refus).
		String proposition = soiree.route() + "/manches/" + mancheId + "/morceaux/" + etape;
		verifierRefus("deposerBrouillonProposition", envoyer(HttpMethod.PUT, proposition + "/brouillon", lea.jeton(),
				Map.of("numero", 1, "titre", "Halo", "artistes", List.of("")), null), 409, "COMMANDE_PERIMEE");
		verifierRefus("validerProposition", envoyer(HttpMethod.POST, proposition + "/proposition", lea.jeton(),
				Map.of("envoiId", UUID.randomUUID(), "titre", "Halo", "artistes", List.of("")), null), 409, "COMMANDE_PERIMEE");
		verifierRefus("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 409, "COMMANDE_PERIMEE");
		// L'Animateur, lui, pilote une Manche terminée : l'état reste le motif du refus.
		verifierRefus("piloterManche", piloter(soiree, mancheId, "PASSER_ETAPE", etape), 409, "ETAT_INCOMPATIBLE");
	}

	// --- Deezer ---

	@Test
	void deezerEnPanneALaCreationRendUn503SansAjouterDeManche() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		catalogue.enPanne = true;

		verifierRefus("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches", soiree.animateur(),
				Map.of("mode", "BLIND_TEST", "reglages", Map.of("source", Map.of("type", "GENRE", "idDeezer", 132),
						"nombreMorceaux", 2)), null), 503, "SOURCE_MUSICALE_INDISPONIBLE");

		assertThat(capture(soiree, "console", soiree.animateur()).path("vue").path("programme")).isEmpty();
	}

	// --- Sélection composée (ADR 0009, point 1, #295) ---

	@Test
	void lAnimateurComposeSaSelectionQuiSeJoueDansSonOrdreSansJamaisAtteindreLaSalle() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		rejoindre(soiree, "Léa");
		JsonNode ajoutee = verifier("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches",
				soiree.animateur(), Map.of("mode", "BLIND_TEST", "reglages", Map.of("source", Map.of("type", "SELECTION"))),
				null), 201);
		assertThat(ajoutee.path("reglages").path("nombreMorceaux").asInt(-1)).isZero();
		String route = soiree.route() + "/manches/" + ajoutee.path("id").asString();

		// Une Sélection vide ne se lance pas.
		verifierRefus("piloterSoiree", envoyer(HttpMethod.POST, soiree.route() + "/commandes", soiree.animateur(),
				Map.of("action", "LANCER"), UUID.randomUUID()), 409, "PROGRAMME_INCOMPLET");

		UUID rechercheId = UUID.randomUUID();
		JsonNode resultats = verifier("rechercherMorceaux", envoyer(HttpMethod.GET, route + "/catalogue?recherche=Daft Punk"
				+ "&rechercheId=" + rechercheId, soiree.animateur(), null, null), 200);
		assertThat(resultats.path("rechercheId").asString()).isEqualTo(rechercheId.toString());
		assertThat(resultats.path("morceaux").findValuesAsString("titre")).containsExactly("Get Lucky");

		JsonNode composee = verifier("composerSelection", envoyer(HttpMethod.PUT, route + "/selection",
				soiree.animateur(), Map.of("version", 0, "idsDeezer", List.of(GET_LUCKY.idDeezer(), HALO.idDeezer())),
				null), 200);
		assertThat(composee.path("version").asInt()).isEqualTo(1);
		assertThat(composee.path("morceaux").findValuesAsString("titre")).containsExactly("Get Lucky", "Halo");
		assertThat(verifier("consulterSelection", envoyer(HttpMethod.GET, route + "/selection", soiree.animateur(),
				null, null), 200)).isEqualTo(composee);

		// Un second onglet parti de la version 0 n'écrase pas la Sélection ; le même envoi rejoué ne republie rien.
		verifierRefus("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
				Map.of("version", 0, "idsDeezer", List.of(HALO.idDeezer())), null), 409, "COMMANDE_PERIMEE");
		long revision = capture(soiree, "console", soiree.animateur()).path("revision").asLong();
		assertThat(verifier("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
				Map.of("version", 0, "idsDeezer", List.of(GET_LUCKY.idDeezer(), HALO.idDeezer())), null), 200))
				.isEqualTo(composee);
		assertThat(capture(soiree, "console", soiree.animateur()).path("revision").asLong()).isEqualTo(revision);
		JsonNode programme = capture(soiree, "console", soiree.animateur()).path("vue").path("programme");
		assertThat(programme.get(0).path("reglages").path("nombreMorceaux").asInt()).isEqualTo(2);
		assertThat(capture(soiree, "salle", soiree.cleEcran()).toString()).doesNotContain("Get Lucky", "Halo");

		lancer(soiree);
		attendrePhase(soiree, "EXTRAIT", 1);
		assertThat(morceauRevele(soiree)).isEqualTo(GET_LUCKY);
		verifierRefus("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
				Map.of("version", 1, "idsDeezer", List.of(HALO.idDeezer())), null), 409, "ETAT_INCOMPATIBLE");
		assertThat(verifier("consulterSelection", envoyer(HttpMethod.GET, route + "/selection", soiree.animateur(),
				null, null), 200)).isEqualTo(composee);
	}

	@Test
	void uneSelectionACorrigerEstRefuseeSansRienChanger() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		String route = soiree.route() + "/manches/" + verifier("ajouterManche", envoyer(HttpMethod.POST,
				soiree.route() + "/manches", soiree.animateur(), Map.of("mode", "BLIND_TEST", "reglages",
						Map.of("source", Map.of("type", "SELECTION"))), null), 201).path("id").asString();
		verifier("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
				Map.of("version", 0, "idsDeezer", List.of(HALO.idDeezer())), null), 200);

		JsonNode inconnu = verifier("composerSelection", envoyer(HttpMethod.PUT, route + "/selection",
				soiree.animateur(), Map.of("version", 1, "idsDeezer", List.of(HALO.idDeezer(), 42L)), null), 422);
		assertThat(inconnu.path("code").asString()).isEqualTo("SELECTION_INVALIDE");
		assertThat(inconnu.path("detail").asString()).contains("42");
		verifierRefus("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
				Map.of("version", 1, "idsDeezer", List.of(HALO.idDeezer(), HALO.idDeezer())), null), 400, "REQUETE_INVALIDE");
		// Un nombre décimal ou une chaîne n'est pas converti en identifiant ni en version.
		for (Map<String, Object> horsSchema : List.<Map<String, Object>>of(
				Map.of("version", 1, "idsDeezer", List.of(GET_LUCKY.idDeezer() + 0.8)),
				Map.of("version", 1, "idsDeezer", List.of(String.valueOf(GET_LUCKY.idDeezer()))),
				Map.of("version", "1", "idsDeezer", List.of(GET_LUCKY.idDeezer())),
				Map.of("idsDeezer", List.of(GET_LUCKY.idDeezer())))) {
			verifierRefus("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
					horsSchema, null), 400, "REQUETE_INVALIDE");
		}
		verifierRefus("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", lea.jeton(),
				Map.of("version", 1, "idsDeezer", List.of()), null), 403, "ACCES_REFUSE");
		verifierRefus("rechercherMorceaux", envoyer(HttpMethod.GET, route + "/catalogue?recherche=?!&rechercheId="
				+ UUID.randomUUID(), soiree.animateur(), null, null), 400, "REQUETE_INVALIDE");
		catalogue.enPanne = true;
		verifierRefus("rechercherMorceaux", envoyer(HttpMethod.GET, route + "/catalogue?recherche=halo&rechercheId="
				+ UUID.randomUUID(), soiree.animateur(), null, null), 503, "SOURCE_MUSICALE_INDISPONIBLE");
		verifierRefus("composerSelection", envoyer(HttpMethod.PUT, route + "/selection", soiree.animateur(),
				Map.of("version", 1, "idsDeezer", List.of(GET_LUCKY.idDeezer())), null), 503, "SOURCE_MUSICALE_INDISPONIBLE");

		assertThat(verifier("consulterSelection", envoyer(HttpMethod.GET, route + "/selection", soiree.animateur(),
				null, null), 200).path("morceaux").findValuesAsString("titre")).containsExactly("Halo");

		// Une Manche tirée d'une playlist n'a pas de Sélection à composer.
		catalogue.enPanne = false;
		String tiree = soiree.route() + "/manches/" + ajouterBlindTest(soiree);
		verifierRefus("composerSelection", envoyer(HttpMethod.PUT, tiree + "/selection", soiree.animateur(),
				Map.of("version", 0, "idsDeezer", List.of()), null), 409, "ETAT_INCOMPATIBLE");
		verifierRefus("consulterSelection", envoyer(HttpMethod.GET, tiree + "/selection", soiree.animateur(),
				null, null), 409, "ETAT_INCOMPATIBLE");
	}

	@Test
	void uneSelectionComposeeNAccepteAucunNombreDeMorceauxALAjout() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");

		verifierRefus("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches", soiree.animateur(),
				Map.of("mode", "BLIND_TEST", "reglages", Map.of("source", Map.of("type", "SELECTION"),
						"nombreMorceaux", 3)), null), 400, "REQUETE_INVALIDE");
	}

	// --- Plusieurs artistes (ADR 0009, points 6 à 10, #326 et #327) ---

	@Test
	void chaqueArtisteDUnFeaturingSeTrouveDansSonPropreChamp() throws Exception {
		catalogue.invites = List.of("Pharrell Williams");
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		Joueur sam = rejoindre(soiree, "Sam");
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		String etape = attendrePhase(soiree, "EXTRAIT", 1).path("etapeId").asString();
		Morceau morceau = morceauRevele(soiree);
		assertThat(bloc(soiree).path("artistesRestants").isNull()).isTrue();

		verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 200);
		JsonNode manetteLea = capture(soiree, "manette", lea.jeton()).path("vue").path("blindtest");
		assertThat(manetteLea.path("champsArtiste").asInt()).isEqualTo(2);
		assertThat(capture(soiree, "manette", sam.jeton()).path("vue").path("blindtest").path("champsArtiste").isNull())
				.isTrue();
		String route = soiree.route() + "/manches/" + mancheId + "/morceaux/" + etape;
		JsonNode accuse = verifier("validerProposition", envoyer(HttpMethod.POST, route + "/proposition", lea.jeton(),
				Map.of("envoiId", UUID.randomUUID(), "titre", "", "artistes", List.of("pharrell williams", "")), null), 200);

		assertThat(accuse.path("artiste").asString()).isEqualTo("JUSTE");
		assertThat(accuse.path("pointsGagnes").asInt()).isEqualTo(20);
		JsonNode salle = bloc(soiree);
		assertThat(salle.path("artistesRestants").asInt()).isEqualTo(1);
		assertThat(salle.path("partiesTrouvees").get(0).path("valeur").asString()).isEqualTo("Pharrell Williams");

		// L'Animateur accorde l'artiste principal à Léa, qui l'avait mal orthographié : ses points montent à 40.
		JsonNode proposition = capture(soiree, "console", soiree.animateur()).path("vue").path("blindtest")
				.path("propositions").get(0);
		verifier("arbitrerProposition", envoyer(HttpMethod.POST, route + "/arbitrage", soiree.animateur(),
				Map.of("propositionId", proposition.path("propositionId").asString(), "partie", "ARTISTE",
						"artiste", morceau.artiste(), "verdict", "JUSTE"), UUID.randomUUID()), 200);
		JsonNode console = capture(soiree, "console", soiree.animateur()).path("vue");
		assertThat(points(console, "Léa")).isEqualTo(40);
		assertThat(console.path("blindtest").path("artistesRestants").asInt()).isZero();
	}

	// --- Arbitrage (ADR 0009, point 15) ---

	@Test
	void lAnimateurAccordeUnChampJugeFauxEtLaSalleLAnnonceSansVoirLaSaisie() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		String etape = attendrePhase(soiree, "EXTRAIT", 1).path("etapeId").asString();
		Morceau morceau = morceauRevele(soiree);
		verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 200);
		String route = soiree.route() + "/manches/" + mancheId + "/morceaux/" + etape;
		verifier("validerProposition", envoyer(HttpMethod.POST, route + "/proposition", lea.jeton(),
				Map.of("envoiId", UUID.randomUUID(), "titre", morceau.titre(), "artistes", List.of("Arbitrage soufflé")), null), 200);

		// La Console reçoit la saisie pour arbitrer ; la salle et la Manette jamais.
		JsonNode proposition = capture(soiree, "console", soiree.animateur()).path("vue").path("blindtest")
				.path("propositions").get(0);
		assertThat(proposition.path("artistes").path("saisies").get(0).asString()).isEqualTo("Arbitrage soufflé");
		assertThat(proposition.path("artistes").path("verdict").asString()).isEqualTo("FAUX");
		assertThat(capture(soiree, "salle", soiree.cleEcran()).toString()).doesNotContain("Arbitrage soufflé");
		assertThat(capture(soiree, "manette", lea.jeton()).toString()).doesNotContain("Arbitrage soufflé");

		Map<String, Object> corps = Map.of("propositionId", proposition.path("propositionId").asString(),
				"partie", "ARTISTE", "artiste", morceau.artiste(), "verdict", "JUSTE");
		verifierRefus("arbitrerProposition", envoyer(HttpMethod.POST, route + "/arbitrage", lea.jeton(), corps,
				UUID.randomUUID()), 403, "ACCES_REFUSE");
		UUID cle = UUID.randomUUID();
		JsonNode accuse = verifier("arbitrerProposition",
				envoyer(HttpMethod.POST, route + "/arbitrage", soiree.animateur(), corps, cle), 200);
		assertThat(accuse.path("modifie").asBoolean()).isTrue();
		assertThat(verifier("arbitrerProposition",
				envoyer(HttpMethod.POST, route + "/arbitrage", soiree.animateur(), corps, cle), 200)).isEqualTo(accuse);

		JsonNode salle = capture(soiree, "salle", soiree.cleEcran()).path("vue");
		assertThat(salle.path("blindtest").path("phase").asString()).isEqualTo("REVELATION");
		assertThat(salle.path("blindtest").path("arbitrage").path("pseudo").asString()).isEqualTo("Léa");
		assertThat(salle.path("blindtest").path("arbitrage").path("verdict").asString()).isEqualTo("JUSTE");
		assertThat(points(salle, "Léa")).isEqualTo(100);
	}

	@Test
	void uneSourceSansAssezDeMorceauxRendUn422QuiDitQuoiCorrigerSansAjouterDeManche() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");

		JsonNode refus = verifier("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches",
				soiree.animateur(), Map.of("mode", "BLIND_TEST", "reglages", Map.of("source",
						Map.of("type", "PLAYLIST", "idDeezer", 1_306_931_615L), "nombreMorceaux", 10)), null), 422);

		assertThat(refus.path("code").asString()).isEqualTo("SOURCE_MUSICALE_INVALIDE");
		assertThat(refus.path("detail").asString()).isEqualTo(
				"Cette playlist n’a que 2 Morceaux jouables pour 10 demandés : demandes-en moins ou choisis une autre source.");
		assertThat(capture(soiree, "console", soiree.animateur()).path("vue").path("programme")).isEmpty();
	}

	@Test
	void unProgrammeFigeRefuseLAjoutAvantDeConsulterDeezer() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		rejoindre(soiree, "Léa");
		ajouterBlindTest(soiree);
		lancer(soiree);
		catalogue.enPanne = true;

		verifierRefus("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches", soiree.animateur(),
				Map.of("mode", "BLIND_TEST", "reglages", Map.of("source", Map.of("type", "GENRE", "idDeezer", 132),
						"nombreMorceaux", 2)), null), 409, "ETAT_INCOMPATIBLE");
	}

	@Test
	void unMorceauSansExtraitEstSauteEtLaMancheSeTermineApresLeDernier() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		rejoindre(soiree, "Léa");
		ajouterBlindTest(soiree);
		catalogue.sansExtrait.addAll(Set.of(HALO.idDeezer(), GET_LUCKY.idDeezer()));
		var salle = abonner(soiree, "salle", soiree.cleEcran(), Canaux.salle(soiree.id()));

		lancer(soiree);

		await().atMost(PLAFOND).until(() -> capture(soiree, "salle", soiree.cleEcran())
				.path("vue").path("mancheActive").isNull());
		List<String> attendus = List.of("manche-demarree", "morceau-saute", "manche-terminee");
		List<String> types = new ArrayList<>();
		// La série est lue jusqu'à son dernier type attendu, sous le plafond : une diffusion en retard ne la tronque pas.
		long limite = System.nanoTime() + PLAFOND.toNanos();
		int trouves = 0;
		while (trouves < attendus.size()) {
			JsonNode evenement = salle.poll(limite - System.nanoTime(), TimeUnit.NANOSECONDS);
			if (evenement == null) { break; }
			String type = evenement.path("type").asString();
			types.add(type);
			if (type.equals(attendus.get(trouves))) { trouves++; }
		}
		assertThat(types).containsSubsequence(attendus);
	}

	@Test
	void unDeezerLentAuPassageAutomatiqueNeBloqueRienEtUnMorceauPasseAbandonneSonLien() throws Exception {
		Soiree soiree = ouvrirSoiree("AUTOMATIQUE");
		rejoindre(soiree, "Léa");
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		attendrePhase(soiree, "EXTRAIT", 1);
		horloge.avancer(Duration.ofSeconds(30));
		assertThat(bloc(soiree).path("phase").asString()).isEqualTo("REVELATION");

		// Le minuteur de 8 s marque le Morceau 2 comme attendu ; Deezer tarde à rendre son lien.
		catalogue.retenue = new CountDownLatch(1);
		int demandes = catalogue.liensDemandes.get();
		horloge.avancer(Duration.ofSeconds(8));
		await().atMost(PLAFOND).until(() -> catalogue.liensDemandes.get() > demandes);
		JsonNode enPreparation = bloc(soiree);
		assertThat(enPreparation.path("phase").asString()).isEqualTo("PREPARATION");
		assertThat(enPreparation.path("numero").asInt()).isEqualTo(2);

		// Pendant l'attente, captures et commandes passent : l'Animateur révèle le Morceau 2 à la main.
		verifier("piloterManche", piloter(soiree, mancheId, "PASSER_ETAPE", enPreparation.path("etapeId").asString()), 200);
		assertThat(bloc(soiree).path("phase").asString()).isEqualTo("REVELATION");

		int rendus = catalogue.liensRendus.get();
		catalogue.retenue.countDown();
		await().atMost(PLAFOND).until(() -> catalogue.liensRendus.get() > rendus);
		// Absence vérifiée après coup : 300 ms de pollDelay, gardées courtes, laissent au lien rendu le temps d'ajouter une lecture à tort.
		await().pollDelay(Duration.ofMillis(300)).atMost(PLAFOND).untilAsserted(() -> {
			JsonNode apres = bloc(soiree);
			assertThat(apres.path("phase").asString()).isEqualTo("REVELATION");
			assertThat(apres.path("lecture").isNull()).isTrue();
		});
	}

	@Test
	void unePanneImpreviseeDeLaPreparationEstReessayeeParLHorloge() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		rejoindre(soiree, "Léa");
		ajouterBlindTest(soiree);
		catalogue.pannesImprevues.set(1);
		int demandes = catalogue.liensDemandes.get();

		lancer(soiree);

		// La demande échoue sans conclure ; tant que le temps ne passe pas, la Manche attend son essai suivant.
		await().atMost(PLAFOND).until(() -> catalogue.liensDemandes.get() > demandes);
		// Absence : rien ne relance la préparation pendant 500 ms, fenêtre gardée courte.
		await().during(Duration.ofMillis(500)).atMost(PLAFOND)
				.until(() -> "PREPARATION".equals(bloc(soiree).path("phase").asString()));
		// Seule l'Horloge relance : aucune capture ne lit le déroulement (ADR 0004).
		laisserPasserLesEssais(soiree, 1);
		assertThat(catalogue.liensDemandes.get()).isEqualTo(demandes + 2);
	}

	@Test
	void unMorceauDontLaPreparationEchoueTroisFoisEstSauteSansFigerLaManche() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		rejoindre(soiree, "Léa");
		ajouterBlindTest(soiree);
		catalogue.pannesImprevues.set(ServiceBlindTest.ECHECS_AVANT_SAUT);
		int demandes = catalogue.liensDemandes.get();

		lancer(soiree);

		// Le Morceau 1 est sauté sans nouvelle demande de lien ; le Morceau 2 se prépare normalement.
		laisserPasserLesEssais(soiree, 2);
		assertThat(catalogue.liensDemandes.get()).isEqualTo(demandes + ServiceBlindTest.ECHECS_AVANT_SAUT + 1);
	}

	@Test
	void enFormatEquipeUneMauvaiseReponseBloqueToutLEquipeMaisPasLesAutres() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL", "EQUIPE");
		Joueur lea = rejoindre(soiree, "Léa");
		Joueur sam = rejoindre(soiree, "Sam");
		Joueur noe = rejoindre(soiree, "Noé");
		String equipes = soiree.route() + "/equipes";
		String croustillants = verifier("creerEquipe", envoyer(HttpMethod.POST, equipes, lea.jeton(),
				Map.of("nom", "Les Croustillants"), null), 201).path("id").asString();
		verifier("choisirEquipe", envoyer(HttpMethod.PUT, soiree.route() + "/equipe", sam.jeton(),
				Map.of("equipeId", croustillants), null), 204);
		verifier("creerEquipe", envoyer(HttpMethod.POST, equipes, noe.jeton(), Map.of("nom", "Les Fondants"), null), 201);
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		String etape = attendrePhase(soiree, "EXTRAIT", 1).path("etapeId").asString();

		verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 200);
		String proposition = soiree.route() + "/manches/" + mancheId + "/morceaux/" + etape + "/proposition";
		verifier("validerProposition", envoyer(HttpMethod.POST, proposition, lea.jeton(),
				Map.of("envoiId", UUID.randomUUID(), "titre", "rien", "artistes", List.of("")), null), 200);

		// Sam, coéquipier de Léa, ne buzze plus sur ce Morceau ; Noé, d'une autre Équipe, le peut.
		verifierRefus("envoyerBuzz", buzzer(soiree, sam, mancheId, etape, UUID.randomUUID()), 409, "BUZZ_NON_AUTORISE");
		JsonNode manetteSam = capture(soiree, "manette", sam.jeton()).path("vue").path("blindtest");
		assertThat(manetteSam.path("bloque").asBoolean()).isTrue();
		assertThat(manetteSam.path("peutBuzzer").asBoolean()).isFalse();
		verifier("envoyerBuzz", buzzer(soiree, noe, mancheId, etape, UUID.randomUUID()), 200);
	}

	@Test
	void pendantLaPauseLaSaisieDuJoueurQuiALaMainEstFigee() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		String etape = attendrePhase(soiree, "EXTRAIT", 1).path("etapeId").asString();
		verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 200);
		String brouillon = soiree.route() + "/manches/" + mancheId + "/morceaux/" + etape + "/brouillon";
		verifier("deposerBrouillonProposition", envoyer(HttpMethod.PUT, brouillon, lea.jeton(),
				Map.of("numero", 1, "titre", "avant", "artistes", List.of("")), null), 204);

		verifier("piloterManche", piloter(soiree, mancheId, "METTRE_EN_PAUSE", etape), 200);
		verifierRefus("deposerBrouillonProposition", envoyer(HttpMethod.PUT, brouillon, lea.jeton(),
				Map.of("numero", 2, "titre", "pendant", "artistes", List.of("")), null), 409, "ETAT_INCOMPATIBLE");

		// Le brouillon retenu avant la pause reste celui qui sera jugé.
		assertThat(capture(soiree, "manette", lea.jeton()).path("vue").path("blindtest").path("monBrouillon")
				.path("titre").asString()).isEqualTo("avant");
	}

	@Test
	void uneCommandePendantLAttenteDUnEssaiNeDevancePasLHorloge() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		rejoindre(soiree, "Léa");
		String mancheId = ajouterBlindTest(soiree);
		catalogue.pannesImprevues.set(1);
		int demandes = catalogue.liensDemandes.get();
		int minuteurs = horloge.minuteursEnAttente();

		lancer(soiree);
		// La demande a échoué et son essai suivant attend l'Horloge.
		await().atMost(PLAFOND).until(() -> horloge.minuteursEnAttente() > minuteurs);
		assertThat(catalogue.liensDemandes.get()).isEqualTo(demandes + 1);

		// Chaque commande enregistrée relance la préparation des Morceaux attendus (#216) : pas celle-ci.
		String etape = bloc(soiree).path("etapeId").asString();
		verifier("piloterManche", piloter(soiree, mancheId, "METTRE_EN_PAUSE", etape), 200);
		verifier("piloterManche", piloter(soiree, mancheId, "REPRENDRE", etape), 200);
		// Absence : aucune nouvelle demande de lien pendant 300 ms, fenêtre gardée courte.
		await().during(Duration.ofMillis(300)).atMost(PLAFOND)
				.until(() -> catalogue.liensDemandes.get() == demandes + 1);

		horloge.avancer(ServiceBlindTest.DELAI_NOUVEL_ESSAI);
		attendrePhase(soiree, "EXTRAIT", 1);
		assertThat(catalogue.liensDemandes.get()).isEqualTo(demandes + 2);
	}

	/** Fait passer le temps par pas d'un essai, comme une vraie horloge, jusqu'à l'extrait du Morceau attendu. */
	private void laisserPasserLesEssais(Soiree soiree, int numero) {
		await().pollInterval(Duration.ofMillis(100)).atMost(PLAFOND).until(() -> {
			JsonNode bloc = bloc(soiree);
			if ("EXTRAIT".equals(bloc.path("phase").asString()) && bloc.path("numero").asInt() == numero) {
				return true;
			}
			horloge.avancer(ServiceBlindTest.DELAI_NOUVEL_ESSAI);
			return false;
		});
	}

	// --- Restauration ---

	@Test
	void uneEvictionEnPleineSaisieRestaureLaMemeVueEtReprogrammeLEcheance() throws Exception {
		Soiree soiree = ouvrirSoiree("MANUEL");
		Joueur lea = rejoindre(soiree, "Léa");
		rejoindre(soiree, "Sam");
		String mancheId = ajouterBlindTest(soiree);
		lancer(soiree);
		String etape = attendrePhase(soiree, "EXTRAIT", 1).path("etapeId").asString();
		Morceau premier = morceauRevele(soiree);
		horloge.avancer(Duration.ofSeconds(4));
		verifier("envoyerBuzz", buzzer(soiree, lea, mancheId, etape, UUID.randomUUID()), 200);
		verifier("deposerBrouillonProposition", envoyer(HttpMethod.PUT, soiree.route() + "/manches/" + mancheId
				+ "/morceaux/" + etape + "/brouillon", lea.jeton(),
				Map.of("numero", 1, "titre", premier.titre(), "artistes", List.of(premier.artiste())), null), 204);
		horloge.avancer(Duration.ofSeconds(5));
		UUID manche = UUID.fromString(mancheId);
		var avant = (InstantaneBlindTest) service.instantane(soiree.id(), manche);
		Destination manetteLea = Destination.joueur(lea.id());

		// Comme après un redémarrage : la capture reconstruit la vue par le fournisseur, qui restaure le déroulement.
		registre.retirer(manche);
		var apres = (InstantaneBlindTest) service.instantane(soiree.id(), manche);

		assertThat(apres).isEqualTo(avant);
		assertThat(VuesBlindTest.projeter(manche, apres, manetteLea))
				.isEqualTo(VuesBlindTest.projeter(manche, avant, manetteLea));
		horloge.avancer(Duration.ofSeconds(15));
		JsonNode console = capture(soiree, "console", soiree.animateur()).path("vue");
		assertThat(console.path("blindtest").path("phase").asString()).isEqualTo("REVELATION");
		assertThat(points(console, "Léa")).isEqualTo(100);
	}

	// --- Outils ---

	private JsonNode attendrePhase(Soiree soiree, String phase, int numero) throws Exception {
		await().atMost(PLAFOND).until(() -> {
			JsonNode bloc = bloc(soiree);
			return phase.equals(bloc.path("phase").asString()) && bloc.path("numero").asInt() == numero;
		});
		return bloc(soiree);
	}

	private JsonNode bloc(Soiree soiree) throws Exception {
		return capture(soiree, "salle", soiree.cleEcran()).path("vue").path("blindtest");
	}

	/** La Console voit la réponse attendue : le test en tire le Morceau courant, tiré au hasard. */
	private Morceau morceauRevele(Soiree soiree) throws Exception {
		String titre = capture(soiree, "console", soiree.animateur()).path("vue").path("blindtest").path("reponse")
				.path("titre").asString();
		return HALO.titre().equals(titre) ? HALO : GET_LUCKY;
	}

	private static long points(JsonNode vue, String nom) {
		for (JsonNode ligne : vue.path("classement")) {
			if (nom.equals(ligne.path("nom").asString())) { return ligne.path("points").asLong(); }
		}
		return 0;
	}

	private JsonNode capture(Soiree soiree, String ecran, String secret) throws Exception {
		String operation = switch (ecran) {
			case "salle" -> "retrouverEtatSalle";
			case "console" -> "retrouverEtatConsole";
			default -> "retrouverEtatManette";
		};
		JsonNode capture = verifier(operation, envoyer(HttpMethod.GET, soiree.route() + "/etat/" + ecran, secret, null, null), 200);
		if ("salle".equals(ecran)) { verifierVueSalle(capture.path("vue")); }
		return capture;
	}

	/** La vue de salle est lisible par un Joueur : rien du Morceau courant avant sa Révélation. */
	private void verifierVueSalle(JsonNode vue) throws Exception {
		ObjectNode capture = json.createObjectNode();
		capture.put("revision", 0);
		capture.put("heureServeur", horloge.maintenant().toString());
		capture.put("abonnementId", UUID.randomUUID().toString());
		capture.set("vue", vue);
		ContratApi.verifier(CONTRAT, "retrouverEtatSalle", 200, MediaType.APPLICATION_JSON_VALUE, capture.toString());
		JsonNode bloc = vue.path("blindtest");
		if (bloc.isObject() && !"REVELATION".equals(bloc.path("phase").asString())) {
			String texte = bloc.toString();
			for (Morceau morceau : List.of(HALO, GET_LUCKY)) {
				assertThat(texte).doesNotContain(String.valueOf(morceau.idDeezer()) + "\"", "\"" + morceau.idDeezer());
				if (bloc.path("partiesTrouvees").isEmpty()) {
					assertThat(texte).doesNotContain(morceau.titre(), morceau.artiste());
				}
			}
		}
	}

	private String ajouterBlindTest(Soiree soiree) throws Exception {
		return verifier("ajouterManche", envoyer(HttpMethod.POST, soiree.route() + "/manches", soiree.animateur(),
				Map.of("mode", "BLIND_TEST", "reglages", Map.of("source", Map.of("type", "PLAYLIST", "idDeezer", 1),
						"nombreMorceaux", 2)), null), 201).path("id").asString();
	}

	private void lancer(Soiree soiree) throws Exception {
		verifier("piloterSoiree", envoyer(HttpMethod.POST, soiree.route() + "/commandes", soiree.animateur(),
				Map.of("action", "LANCER"), UUID.randomUUID()), 200);
	}

	private ResponseEntity<String> piloter(Soiree soiree, String mancheId, String action, String etapeId) {
		return envoyer(HttpMethod.POST, soiree.route() + "/manches/" + mancheId + "/commandes", soiree.animateur(),
				Map.of("action", action, "etapeId", etapeId), UUID.randomUUID());
	}

	private ResponseEntity<String> buzzer(Soiree soiree, Joueur joueur, String mancheId, String etapeId, UUID envoi) {
		return envoyer(HttpMethod.POST, soiree.route() + "/buzz", joueur.jeton(),
				Map.of("envoiId", envoi, "mancheId", mancheId, "etapeId", etapeId), null);
	}

	private Soiree ouvrirSoiree(String pilotage) throws Exception {
		return ouvrirSoiree(pilotage, "SOLO");
	}

	private Soiree ouvrirSoiree(String pilotage, String format) throws Exception {
		JsonNode creation = verifier("creerSoiree", envoyer(HttpMethod.POST, "/api/soirees", null,
				Map.of("titre", "Blind test du mardi", "format", format, "pilotage", pilotage), null), 201);
		UUID id = UUID.fromString(creation.path("id").asString());
		String animateur = null; // la session du propriétaire, pas de Bearer de démonstration
		String route = "/api/soirees/" + id;
		JsonNode ouverte = verifier("ouvrirSoiree", envoyer(HttpMethod.POST, route + "/ouverture", animateur,
				null, UUID.randomUUID()), 200);
		JsonNode ecran = verifier("creerAccesEcran", envoyer(HttpMethod.POST, route + "/acces-ecran", animateur,
				null, UUID.randomUUID()), 200);
		return new Soiree(id, route, ouverte.path("codeAcces").asString(), animateur, ecran.path("cleEcran").asString());
	}

	private Joueur rejoindre(Soiree soiree, String pseudo) throws Exception {
		JsonNode arrivee = verifier("rejoindreSoiree", envoyer(HttpMethod.POST, "/api/soirees/rejoindre", null,
				Map.of("codeAcces", soiree.code(), "pseudo", pseudo), null), 201);
		return new Joueur(UUID.fromString(arrivee.path("joueur").path("id").asString()),
				arrivee.path("jetonReconnexion").asString());
	}

	private BlockingQueue<JsonNode> abonner(Soiree soiree, String ecran, String secret, String destination) throws Exception {
		stomp.setMessageConverter(new JacksonJsonMessageConverter());
		StompHeaders connexion = new StompHeaders();
		connexion.set("Authorization", "Bearer " + secret);
		StompSession session = stomp.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(),
				connexion, new StompSessionHandlerAdapter() { }).get(PLAFOND_SECONDES, TimeUnit.SECONDS);
		sessions.add(session);
		StompHeaders abonnement = new StompHeaders();
		abonnement.setDestination(destination);
		abonnement.setId(UUID.randomUUID().toString());
		BlockingQueue<JsonNode> recus = new ArrayBlockingQueue<>(256);
		session.subscribe(abonnement, new StompFrameHandler() {
			@Override public Type getPayloadType(StompHeaders entetes) { return JsonNode.class; }
			@Override public void handleFrame(StompHeaders entetes, Object contenu) { recus.add((JsonNode) contenu); }
		});
		String capture = soiree.route() + "/etat/" + ecran + "?abonnementId=" + abonnement.getId();
		await().pollDelay(Duration.ZERO).pollInterval(Duration.ofMillis(10)).atMost(PLAFOND)
				.until(() -> envoyer(HttpMethod.GET, capture, secret, null, null).getStatusCode().value() == 200);
		return recus;
	}

	private static RestClient clientHttp(HttpClient client) {
		var fabrique = new JdkClientHttpRequestFactory(client);
		fabrique.setReadTimeout(Duration.ofSeconds(15));
		return RestClient.builder().requestFactory(fabrique).build();
	}

	private ResponseEntity<String> envoyer(HttpMethod methode, String route, String secret, Object corps, UUID cle) {
		var requete = http.method(methode).uri("http://localhost:" + port + route);
		if (secret != null) { requete.headers(entetes -> entetes.setBearerAuth(secret)); }
		else { requete.headers(entetes -> entetes.addAll(proprietaire.entetes())); }
		if (cle != null) { requete.header("Idempotency-Key", cle.toString()); }
		if (corps != null) { requete.contentType(MediaType.APPLICATION_JSON).body(corps); }
		return requete.retrieve().onStatus(statut -> statut.isError(), (q, r) -> { }).toEntity(String.class);
	}

	private JsonNode verifier(String operation, ResponseEntity<String> reponse, int statut) throws Exception {
		assertThat(reponse.getStatusCode().value()).as("%s : %s", operation, reponse.getBody()).isEqualTo(statut);
		ContratApi.verifier(CONTRAT, operation, reponse);
		return reponse.getBody() == null ? json.nullNode() : json.readTree(reponse.getBody());
	}

	private void verifierRefus(String operation, ResponseEntity<String> reponse, int statut, String code) throws Exception {
		assertThat(verifier(operation, reponse, statut).path("code").asString()).isEqualTo(code);
	}

	private record Soiree(UUID id, String route, String code, String animateur, String cleEcran) { }
	private record Joueur(UUID id, String jeton) { }

}
