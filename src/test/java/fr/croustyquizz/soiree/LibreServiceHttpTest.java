package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.blindtest.CatalogueMusical;
import fr.croustyquizz.blindtest.Morceau;
import fr.croustyquizz.karaoke.Chanson;
import fr.croustyquizz.karaoke.ContenuKaraoke;
import fr.croustyquizz.karaoke.EtatParoles;
import fr.croustyquizz.karaoke.IdentifiantsChanson;
import fr.croustyquizz.karaoke.LigneParoles;
import fr.croustyquizz.karaoke.SourceDeParoles;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.RegistreAbonnements;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class LibreServiceHttpTest {
	@LocalServerPort private int port;
	@Autowired private JsonMapper json;
	@Autowired private RegistreAbonnements abonnements;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private ServiceProgramme programme;
	@MockitoBean private SourceDeParoles paroles;
	@MockitoBean private CatalogueMusical catalogue;
	private SessionAnimateurHttp animateur;
	private RestClient client;

	@BeforeEach
	void ouvrirUneSession() throws Exception {
		animateur = SessionAnimateurHttp.ouvrir(port, json);
		client = RestClient.create("http://localhost:" + port);
	}

	@Test
	void creeEtRelitUneSoireeEnLibreService() throws Exception {
		var soiree = creer("LIBRE_SERVICE");
		var description = envoyer("consulterSoiree", HttpMethod.GET, route(soiree.path("id").asString()),
				animateur.entetes(), null, 200);
		assertThat(description.path("pilotage").asString()).isEqualTo("LIBRE_SERVICE");
	}

	@Test
	void deuxJoueursVisantLaMemeMancheNeDemarrentQuUneManche() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		var tom = rejoindre(chemin, "Tom");
		String premiere = ajouter(chemin, lea);
		String suivante = ajouter(chemin, tom);
		piloter(chemin, lea, "LANCER", premiere, 200);
		String derniere = ajouter(chemin, tom);
		intervenir(chemin, premiere, lea, Map.of("action", "TERMINER"), 200);
		var entreManches = manette(chemin, lea);
		assertThat(entreManches.path("transitionManche").isNull()).isTrue();
		assertThat(entreManches.at("/libreService/prochaineMancheId").asString()).isEqualTo(suivante);

		var depart = new CountDownLatch(1);
		try (var executeur = Executors.newVirtualThreadPerTaskExecutor()) {
			var envoiLea = executeur.submit(() -> {
				assertThat(depart.await(5, TimeUnit.SECONDS)).isTrue();
				return piloter(chemin, lea, "MANCHE_SUIVANTE", suivante, 0);
			});
			var envoiTom = executeur.submit(() -> {
				assertThat(depart.await(5, TimeUnit.SECONDS)).isTrue();
				return piloter(chemin, tom, "MANCHE_SUIVANTE", suivante, 0);
			});
			depart.countDown();
			var resultats = List.of(envoiLea.get(5, TimeUnit.SECONDS), envoiTom.get(5, TimeUnit.SECONDS));
			assertThat(resultats).filteredOn(recu -> recu.has("envoiId")).hasSize(1);
			assertThat(resultats).filteredOn(refus -> "COMMANDE_PERIMEE".equals(refus.path("code").asString())).hasSize(1);
		}
		var vue = manette(chemin, lea);
		assertThat(vue.at("/mancheActive/id").asString()).isEqualTo(suivante);
		assertThat(vue.at("/libreService/prochaineMancheId").asString()).isEqualTo(derniere);
	}

	@Test
	void limiteLesAjoutsDesJoueursEtLibereUnePlaceAuDemarrageOuAuRetrait() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		var tom = rejoindre(chemin, "Tom");
		String mancheAnimateur = ajouter(chemin, animateur.entetes());
		String premiere = ajouter(chemin, lea);
		String aRetirer = ajouter(chemin, tom);
		var ajout = Map.of("mode", "BLIND_TEST");
		var cleRefusee = avecCle(lea);
		var refus = envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", cleRefusee, ajout, 409);
		assertThat(refus.path("code").asString()).isEqualTo("LIMITE_ATTEINTE");
		verifyNoInteractions(catalogue);
		assertThat(console(chemin).path("programme").size()).isEqualTo(3);
		assertThat(manette(chemin, lea).at("/libreService/peutAjouterManche").asBoolean(true)).isFalse();
		String autreMancheAnimateur = ajouter(chemin, animateur.entetes());

		piloter(chemin, lea, "LANCER", mancheAnimateur, 200);
		assertThat(console(chemin).path("manchesRetirables").valueStream().map(JsonNode::asString))
				.containsExactly(premiere, aRetirer);
		var entetes = animateur.entetes();
		assertThat(envoyer("retirerManche", HttpMethod.DELETE, chemin + "/manches/" + autreMancheAnimateur, entetes, null, 409)
				.path("code").asString()).isEqualTo("ETAT_INCOMPATIBLE");
		envoyer("retirerManche", HttpMethod.DELETE, chemin + "/manches/" + aRetirer, entetes, null, 204);
		assertThat(console(chemin).at("/programme/2/id").asString()).isEqualTo(autreMancheAnimateur);
		assertThat(console(chemin).at("/programme/2/ordre").asInt()).isEqualTo(2);
		assertThat(manette(chemin, tom).at("/libreService/peutAjouterManche").asBoolean()).isTrue();
		assertThat(envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", cleRefusee, ajout, 409)).isEqualTo(refus);
		ajouter(chemin, lea);

		intervenir(chemin, mancheAnimateur, lea, Map.of("action", "TERMINER"), 200);
		piloter(chemin, lea, "MANCHE_SUIVANTE", premiere, 200);
		assertThat(manette(chemin, tom).at("/libreService/peutAjouterManche").asBoolean()).isTrue();
		assertThat(envoyer("retirerManche", HttpMethod.DELETE, chemin + "/manches/" + premiere, entetes, null, 409)
				.path("code").asString()).isEqualTo("ETAT_INCOMPATIBLE");
	}

	@Test
	void verifieEncoreLaLimiteSiUnePlaceEstPrisePendantLaPreparation() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		var tom = inscrire(chemin, "Tom");
		ajouter(chemin, lea);
		var preparation = new CountDownLatch(1);
		var reprise = new CountDownLatch(1);
		when(catalogue.morceauxDuGenre(132)).thenAnswer(appel -> {
			preparation.countDown();
			assertThat(reprise.await(5, TimeUnit.SECONDS)).isTrue();
			return IntStream.rangeClosed(1, 10).mapToObj(id -> new Morceau(id, "Titre " + id, "Artiste", null)).toList();
		});
		var acteur = new Acteur(Acteur.Type.JOUEUR, UUID.fromString(tom.at("/joueur/id").asString()),
				UUID.fromString(tom.path("soireeId").asString()));
		var envoi = new EnvoiDeCommande(acteur, chemin + "/manches", UUID.randomUUID(), Map.of("mode", "BLIND_TEST"));
		try (var executeur = Executors.newVirtualThreadPerTaskExecutor()) {
			var retarde = executeur.submit(() -> programme.ajouter(acteur, ModeDeJeu.BLIND_TEST, null, envoi));
			try {
				assertThat(preparation.await(5, TimeUnit.SECONDS)).isTrue();
				ajouter(chemin, lea);
			} finally {
				reprise.countDown();
			}
			var resultat = retarde.get(5, TimeUnit.SECONDS);
			assertThat(resultat).isInstanceOfSatisfying(Refuse.class,
					refus -> assertThat(refus.code()).isEqualTo("LIMITE_ATTEINTE"));
		}
		assertThat(console(chemin).path("programme").valueStream().map(manche -> manche.path("mode").asString()))
				.containsExactly("KARAOKE", "KARAOKE");
	}

	@Test
	void refuseChaqueGesteDeLibreServiceAuJoueurExclu() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var present = rejoindre(chemin, "Léa");
		var exclu = rejoindre(chemin, "Tom");
		var ajout = Map.of("mode", "KARAOKE");
		var avecCle = avecCle(exclu);
		String manche = envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle, ajout, 201)
				.path("id").asString();
		String suivante = ajouter(chemin, present);
		// La commande d’Exclusion n’est pas encore exposée en HTTP.
		UUID soireeId = UUID.fromString(chemin.substring(chemin.lastIndexOf('/') + 1));
		assertThat(jdbc.update("update joueur set exclu = true where soiree_id = ? and pseudo = ?", soireeId, "Tom"))
				.isEqualTo(1);
		assertThat(piloter(chemin, exclu, "LANCER", manche, 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
		for (var entetes : List.of(avecCle, avecCle(exclu))) {
			assertThat(envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", entetes, ajout, 403)
					.path("code").asString()).isEqualTo("ACCES_REFUSE");
		}
		piloter(chemin, present, "LANCER", manche, 200);
		for (String action : List.of("METTRE_EN_PAUSE", "REPRENDRE", "PASSER_ETAPE", "TERMINER")) {
			var corps = Map.of("action", action, "etapeId", UUID.randomUUID());
			assertThat(intervenir(chemin, manche, exclu, corps, 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
		}
		for (var reglage : List.of(Map.of("etat", "COUPEE", "etatAttendu", "JOUE"),
				Map.of("etat", "JOUE", "etatAttendu", "COUPEE"))) {
			assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle(exclu), reglage, 403)
					.path("code").asString()).isEqualTo("ACCES_REFUSE");
		}
		intervenir(chemin, manche, present, Map.of("action", "TERMINER"), 200);
		assertThat(piloter(chemin, exclu, "MANCHE_SUIVANTE", suivante, 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
	}

	@Test
	void annonceLeJoueurQuiLancePuisCeluiQuiPasseDansLeFluxSalle() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		var tom = rejoindre(chemin, "Tom");
		String manche = ajouter(chemin, lea);
		String soiree = chemin.substring(chemin.lastIndexOf('/') + 1);
		var reception = new TramesStomp();
		try (var transport = HttpClient.newHttpClient()) {
			var socket = abonnerSalle(transport, lea, soiree, reception);
			try {
				piloter(chemin, lea, "LANCER", manche, 200);
				verifierAnnonce(reception.message(json), "manche-demarree", "Léa", "LANCER_MANCHE");
				var chanson = new Chanson(IdentifiantsChanson.encoder(315), 315L, "Le dernier métro", "Les Néons",
						null, 90_000L, EtatParoles.SYNCHRONISEES);
				when(paroles.charger(315)).thenReturn(Optional.of(new ContenuKaraoke(chanson, List.of(new LigneParoles(0, "Sur le quai")))));
				envoyer("inscrirePassage", HttpMethod.POST, chemin + "/manches/" + manche + "/passages", lea,
						Map.of("envoiId", UUID.randomUUID(), "chansonId", chanson.chansonId()), 201);
				assertThat(reception.message(json).path("type").asString()).isEqualTo("passage-appele");
				String etape = manette(chemin, tom).at("/karaoke/courant/etapeId").asString();
				assertThat(etape).isNotBlank();
				var passer = Map.of("action", "PASSER_ETAPE", "etapeId", etape);
				intervenir(chemin, manche, tom, passer, 200);
				verifierAnnonce(reception.message(json), "passage-saute", "Tom", "PASSER_PASSAGE");
				assertThat(intervenir(chemin, manche, lea, passer, 409).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
				assertThat(envoyer("retrouverEtatSalle", HttpMethod.GET, chemin + "/etat/salle", lea, null, 200)
						.at("/vue/annoncePilotage").isMissingNode()).isTrue();
			} finally {
				socket.abort();
			}
		}
	}

	@Test
	void ajoutePendantLaSoireeEtRejoueLesRecusDesMemesGestes() throws Exception {
		String chemin = preparer("LIBRE_SERVICE");
		var lea = rejoindre(chemin, "Léa");
		String premiere = ajouter(chemin, lea);
		piloter(chemin, lea, "LANCER", premiere, 200);
		var avecCle = avecCle(lea);
		var ajout = Map.of("mode", "KARAOKE");
		var recu = envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle, ajout, 201);
		assertThat(recu.at("/reglages/limitePassagesEnAttente").asInt()).isBetween(1, 20);
		assertThat(envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle, ajout, 201)).isEqualTo(recu);
		var couper = Map.of("etat", "COUPEE", "etatAttendu", "JOUE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle, couper, 200)
				.path("etat").asString()).isEqualTo("COUPEE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle, couper, 200)
				.path("etat").asString()).isEqualTo("COUPEE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, chemin + "/musique-attente", avecCle(lea), couper, 409)
				.path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
		assertThat(manette(chemin, lea).at("/libreService/musiqueAttente").asString()).isEqualTo("COUPEE");
		intervenir(chemin, premiere, animateur.entetes(), Map.of("action", "METTRE_EN_PAUSE"), 200);
		intervenir(chemin, premiere, lea, Map.of("action", "REPRENDRE"), 200);
		intervenir(chemin, premiere, lea, Map.of("action", "TERMINER"), 200);
		String seconde = recu.path("id").asString();
		piloter(chemin, lea, "MANCHE_SUIVANTE", seconde, 200);
		intervenir(chemin, seconde, lea, Map.of("action", "TERMINER"), 200);
		assertThat(piloter(chemin, lea, "MANCHE_SUIVANTE", seconde, 409).path("code").asString())
				.isEqualTo("COMMANDE_PERIMEE");
		assertThat(manette(chemin, lea).at("/soiree/etat").asString()).isEqualTo("EN_COURS");
		piloter(chemin, animateur.entetes(), "TERMINER", null, 200);
	}

	@Test
	void refuseLePilotageEnManuelEtReserveLaFinEtLeRetraitALAnimateur() throws Exception {
		String manuel = preparer("MANUEL");
		var joueur = rejoindre(manuel, "Léa");
		assertThat(piloter(manuel, joueur, "LANCER", UUID.randomUUID().toString(), 403).path("code").asString())
				.isEqualTo("ACCES_REFUSE");
		assertThat(envoyer("ajouterManche", HttpMethod.POST, manuel + "/manches", avecCle(joueur), Map.of("mode", "KARAOKE"), 403)
				.path("code").asString()).isEqualTo("ACCES_REFUSE");
		assertThat(intervenir(manuel, UUID.randomUUID().toString(), joueur, Map.of("action", "TERMINER"), 403)
				.path("code").asString()).isEqualTo("ACCES_REFUSE");
		assertThat(envoyer("reglerMusiqueDAttente", HttpMethod.PUT, manuel + "/musique-attente", avecCle(joueur),
				Map.of("etat", "COUPEE", "etatAttendu", "JOUE"), 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
		assertThat(manette(manuel, joueur).has("libreService")).isFalse();

		// La Salle par défaut reste occupée par la Soirée manuelle ouverte (SALLE_OCCUPEE) : la box a sa propre Salle.
		String box = envoyer("declarerSalle", HttpMethod.POST, "/api/salles", animateur.entetes(), Map.of("nom", "Box 2"), 201)
				.path("id").asString();
		String libre = preparer("LIBRE_SERVICE", box);
		var lea = rejoindre(libre, "Léa");
		String manche = ajouter(libre, lea);
		assertThat(envoyer("retirerManche", HttpMethod.DELETE, libre + "/manches/" + manche, lea, null, 403)
				.path("code").asString()).isEqualTo("ACCES_REFUSE");
		piloter(libre, lea, "LANCER", manche, 200);
		assertThat(piloter(libre, lea, "TERMINER", null, 403).path("code").asString()).isEqualTo("ACCES_REFUSE");
	}

	private String preparer(String pilotage) throws Exception {
		return preparer(pilotage, null);
	}

	private String preparer(String pilotage, String salleId) throws Exception {
		String chemin = route(creer(pilotage, salleId).path("id").asString());
		envoyer("ouvrirSoiree", HttpMethod.POST, chemin + "/ouverture", avecCle(animateur.entetes()), null, 200);
		return chemin;
	}

	private HttpHeaders rejoindre(String chemin, String pseudo) throws Exception {
		var joueur = inscrire(chemin, pseudo);
		var entetes = new HttpHeaders();
		entetes.setBearerAuth(joueur.path("jetonReconnexion").asString());
		return entetes;
	}

	private JsonNode inscrire(String chemin, String pseudo) throws Exception {
		var soiree = envoyer("consulterSoiree", HttpMethod.GET, chemin, animateur.entetes(), null, 200);
		return envoyer("rejoindreSoiree", HttpMethod.POST, "/api/soirees/rejoindre", new HttpHeaders(),
				Map.of("codeAcces", soiree.path("codeAcces").asString(), "pseudo", pseudo), 201);
	}

	private String ajouter(String chemin, HttpHeaders joueur) throws Exception {
		return envoyer("ajouterManche", HttpMethod.POST, chemin + "/manches", avecCle(joueur), Map.of("mode", "KARAOKE"), 201)
				.path("id").asString();
	}

	private JsonNode piloter(String chemin, HttpHeaders acteur, String action, String manche, int statut) throws Exception {
		var corps = manche == null ? Map.of("action", action) : Map.of("action", action, "mancheId", manche);
		return envoyer("piloterSoiree", HttpMethod.POST, chemin + "/commandes", avecCle(acteur), corps, statut);
	}

	private JsonNode intervenir(String chemin, String manche, HttpHeaders acteur, Object corps, int statut) throws Exception {
		return envoyer("piloterManche", HttpMethod.POST, chemin + "/manches/" + manche + "/commandes", avecCle(acteur), corps, statut);
	}

	private JsonNode manette(String chemin, HttpHeaders joueur) throws Exception {
		return envoyer("retrouverEtatManette", HttpMethod.GET, chemin + "/etat/manette", joueur, null, 200).path("vue");
	}

	private JsonNode console(String chemin) throws Exception {
		return envoyer("retrouverEtatConsole", HttpMethod.GET, chemin + "/etat/console", animateur.entetes(), null, 200).path("vue");
	}

	private static HttpHeaders avecCle(HttpHeaders acteur) {
		var entetes = new HttpHeaders();
		entetes.addAll(acteur);
		entetes.set("Idempotency-Key", UUID.randomUUID().toString());
		return entetes;
	}

	private WebSocket abonnerSalle(HttpClient transport, HttpHeaders joueur, String soiree, TramesStomp reception)
			throws Exception {
		var socket = transport.newWebSocketBuilder().subprotocols("v12.stomp")
				.buildAsync(URI.create("ws://localhost:" + port + "/ws"), reception).get(5, TimeUnit.SECONDS);
		try {
			socket.sendText("CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:"
					+ joueur.getFirst(HttpHeaders.AUTHORIZATION) + "\n\n\0", true).join();
			assertThat(reception.trames.poll(5, TimeUnit.SECONDS)).startsWith("CONNECTED");
			UUID id = UUID.randomUUID();
			String canal = "/topic/soirees/" + soiree + "/salle";
			socket.sendText("SUBSCRIBE\nid:" + id + "\ndestination:" + canal + "\n\n\0", true).join();
			await().atMost(Duration.ofSeconds(5)).until(() -> abonnements.estInstalle(id, canal));
			return socket;
		} catch (RuntimeException | AssertionError erreur) {
			socket.abort();
			throw erreur;
		}
	}

	private static void verifierAnnonce(JsonNode evenement, String type, String pseudo, String geste) {
		assertThat(evenement.path("type").asString()).isEqualTo(type);
		var annonce = evenement.at("/donnees/annoncePilotage");
		assertThat(annonce.size()).isEqualTo(2);
		assertThat(annonce.path("pseudo").asString()).isEqualTo(pseudo);
		assertThat(annonce.path("action").asString()).isEqualTo(geste);
	}

	private static final class TramesStomp implements WebSocket.Listener {
		private final LinkedBlockingQueue<String> trames = new LinkedBlockingQueue<>();
		private final StringBuilder tampon = new StringBuilder();

		@Override
		public CompletionStage<?> onText(WebSocket socket, CharSequence fragment, boolean fin) {
			tampon.append(fragment);
			if (fin) {
				trames.add(tampon.toString());
				tampon.setLength(0);
			}
			return WebSocket.Listener.super.onText(socket, fragment, fin);
		}

		JsonNode message(JsonMapper json) throws InterruptedException {
			String trame = trames.poll(5, TimeUnit.SECONDS);
			assertThat(trame).startsWith("MESSAGE\n");
			return json.readTree(trame.substring(trame.indexOf("\n\n") + 2, trame.lastIndexOf('\0')));
		}
	}

	private JsonNode creer(String pilotage) throws Exception {
		return creer(pilotage, null);
	}

	private JsonNode creer(String pilotage, String salleId) throws Exception {
		var description = new HashMap<String, Object>(
				Map.of("titre", "Soirée en box", "format", "SOLO", "pilotage", pilotage));
		if (salleId != null) {
			description.put("salleId", salleId);
		}
		return envoyer("creerSoiree", HttpMethod.POST, "/api/soirees", animateur.entetes(), description, 201);
	}

	private JsonNode envoyer(String operation, HttpMethod methode, String chemin, HttpHeaders entetes,
			Object corps, int statut) throws Exception {
		var requete = client.method(methode).uri(chemin).headers(valeurs -> valeurs.addAll(entetes));
		if (corps != null) {
			requete.body(corps);
		}
		var reponse = requete.retrieve().onStatus(code -> code.isError(), (demande, resultat) -> { }).toEntity(String.class);
		ContratApi.verifier("docs/api/openapi.yaml", operation, reponse);
		if (statut == 0) {
			assertThat(reponse.getStatusCode().value()).as(operation).isIn(200, 409);
		} else {
			assertThat(reponse.getStatusCode().value()).as(operation).isEqualTo(statut);
		}
		return reponse.getBody() == null ? json.nullNode() : json.readTree(reponse.getBody());
	}

	private static String route(String soireeId) {
		return "/api/soirees/" + soireeId;
	}
}
