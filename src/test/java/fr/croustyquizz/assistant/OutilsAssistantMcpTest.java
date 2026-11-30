package fr.croustyquizz.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.blindtest.CatalogueMusical;
import fr.croustyquizz.blindtest.ExtraitDeMorceau;
import fr.croustyquizz.blindtest.Morceau;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Un client MCP de test prépare des Soirées avec une Clé d'Assistant (#364, ADR 0016). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, OutilsAssistantMcpTest.Catalogue.class})
class OutilsAssistantMcpTest {

	private static final Morceau GET_LUCKY = new Morceau(67238735, "Get Lucky", "Daft Punk", null);
	private static final Morceau ONE_MORE_TIME = new Morceau(3135553, "One More Time", "Daft Punk", null);
	private static final long PREMIER_MORCEAU_NUMEROTE = 1000;
	private static final Pattern OUTIL_DOCUMENTE = Pattern.compile("^\\| `([a-z_]+)` \\|", Pattern.MULTILINE);

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcClient jdbc;

	private final List<McpSyncClient> clients = new ArrayList<>();

	@TestConfiguration(proxyBeanMethods = false)
	static class Catalogue {
		@Bean
		@Primary
		CatalogueMusical catalogueDeLAssistant() {
			return new CatalogueMusical() {
				private final List<Morceau> connus = List.of(GET_LUCKY, ONE_MORE_TIME);

				@Override
				public List<Morceau> morceauxDePlaylist(long playlistId) {
					return connus;
				}

				@Override
				public List<Morceau> morceauxDuGenre(long genreId) {
					return connus;
				}

				@Override
				public List<Morceau> rechercher(String recherche, int limite) {
					return connus.stream().filter(morceau -> morceau.artiste().toLowerCase().contains(recherche.toLowerCase()))
							.limit(limite).toList();
				}

				@Override
				public Optional<Morceau> morceau(long idDeezer) {
					var connu = connus.stream().filter(morceau -> morceau.idDeezer() == idDeezer).findFirst();
					if (connu.isEmpty() && idDeezer >= PREMIER_MORCEAU_NUMEROTE && idDeezer < PREMIER_MORCEAU_NUMEROTE + 100) {
						return Optional.of(new Morceau(idDeezer, "Morceau " + idDeezer, "Artiste " + idDeezer, null));
					}
					return connu;
				}

				@Override
				public Optional<ExtraitDeMorceau> extrait(long idDeezer) {
					return Optional.empty();
				}
			};
		}
	}

	@AfterEach
	void fermerLesClients() {
		clients.forEach(McpSyncClient::closeGracefully);
	}

	@Test
	void lAssistantPrepareUneSoireeCompleteQueLaConsoleRetrouve() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var claude = connecter(cle(rayen));
		assertThat(reussite(claude, "lister_soirees", Map.of()).path("soirees")).isEmpty();

		var soiree = reussite(claude, "creer_soiree", Map.of("titre", "Jeudi des années 2000"));
		String soireeId = soiree.path("id").asString();
		assertThat(soiree.path("titre").asString()).isEqualTo("Jeudi des années 2000");
		assertThat(soiree.path("etat").asString()).isEqualTo("PREPARATION");
		assertThat(soiree.path("format").asString()).isEqualTo("SOLO");
		assertThat(soiree.path("pilotage").asString()).isEqualTo("MANUEL");

		assertThat(claude.callTool(appel("ajouter_manche", Map.of("soireeId", soireeId, "mode", "QUIZ",
				"reglages", Map.of("nombreEtapes", 10, "tempsParEtapeSecondes", 20))))).satisfies(refus("ETAT_INCOMPATIBLE"));
		var karaoke = reussite(claude, "ajouter_manche", Map.of("soireeId", soireeId, "mode", "KARAOKE"));
		assertThat(karaoke.path("mode").asString()).isEqualTo("KARAOKE");
		var blindTest = reussite(claude, "ajouter_manche", Map.of("soireeId", soireeId, "mode", "BLIND_TEST",
				"reglages", Map.of("source", Map.of("type", "SELECTION"))));
		String mancheId = blindTest.path("id").asString();

		var trouves = reussite(claude, "chercher_morceaux", Map.of("soireeId", soireeId, "mancheId", mancheId,
				"recherche", "daft punk"));
		assertThat(trouves.path("morceaux").valueStream().map(morceau -> morceau.path("titre").asString()))
				.containsExactly("Get Lucky", "One More Time");
		reussite(claude, "ajouter_morceaux", Map.of("soireeId", soireeId, "mancheId", mancheId,
				"idsDeezer", List.of(GET_LUCKY.idDeezer())));
		var selection = reussite(claude, "ajouter_morceaux", Map.of("soireeId", soireeId, "mancheId", mancheId,
				"idsDeezer", List.of(GET_LUCKY.idDeezer(), ONE_MORE_TIME.idDeezer())));
		assertThat(selection.path("morceaux").valueStream().map(morceau -> morceau.path("idDeezer").asLong()))
				.containsExactly(GET_LUCKY.idDeezer(), ONE_MORE_TIME.idDeezer());

		var consultee = reussite(claude, "consulter_soiree", Map.of("soireeId", soireeId));
		assertThat(consultee.path("soiree").path("id").asString()).isEqualTo(soireeId);
		assertThat(consultee.path("manches").valueStream().map(manche -> manche.path("mode").asString()))
				.containsExactly("KARAOKE", "BLIND_TEST");
		assertThat(consultee.path("manches").get(1).path("morceaux").valueStream()
				.map(morceau -> morceau.path("titre").asString())).containsExactly("Get Lucky", "One More Time");
		assertThat(consultee.path("manches").get(0).has("morceaux")).isFalse();

		var console = http(HttpMethod.GET, "/api/soirees", rayen);
		assertThat(json.readTree(console.getBody()).path("soirees").valueStream().map(s -> s.path("id").asString()))
				.containsExactly(soireeId);
		assertThat(reussite(claude, "lister_soirees", Map.of()).path("soirees").get(0).path("id").asString())
				.isEqualTo(soireeId);

		// Ce que l'Assistant a préparé se lance depuis la Console, sans retouche.
		assertThat(http(HttpMethod.POST, "/api/soirees/" + soireeId + "/ouverture", rayen).getStatusCode().value())
				.isEqualTo(200);
		var lancement = commande(rayen, soireeId, "LANCER");
		assertThat(lancement.getStatusCode().value()).as(lancement.getBody()).isEqualTo(200);
	}

	@Test
	void uneSelectionPleineAccepteUnMorceauDejaPresentEtRefuseLeCinquanteEtUnieme() throws Exception {
		var claude = connecter(cle(SessionAnimateurHttp.ouvrir(port, json)));
		String soireeId = reussite(claude, "creer_soiree", Map.of("titre", "Cinquante")).path("id").asString();
		String mancheId = reussite(claude, "ajouter_manche", Map.of("soireeId", soireeId, "mode", "BLIND_TEST",
				"reglages", Map.of("source", Map.of("type", "SELECTION")))).path("id").asString();
		List<Long> cinquante = LongStream.range(PREMIER_MORCEAU_NUMEROTE, PREMIER_MORCEAU_NUMEROTE + 50).boxed().toList();
		var arguments = new HashMap<String, Object>(Map.of("soireeId", soireeId, "mancheId", mancheId));
		arguments.put("idsDeezer", cinquante);
		assertThat(reussite(claude, "ajouter_morceaux", arguments).path("morceaux")).hasSize(50);

		arguments.put("idsDeezer", List.of(PREMIER_MORCEAU_NUMEROTE + 7));
		assertThat(reussite(claude, "ajouter_morceaux", arguments).path("morceaux")).hasSize(50);
		arguments.put("idsDeezer", List.of(PREMIER_MORCEAU_NUMEROTE + 50));
		assertThat(claude.callTool(appel("ajouter_morceaux", arguments))).satisfies(refus("SELECTION_INVALIDE"));
		var manche = reussite(claude, "consulter_soiree", Map.of("soireeId", soireeId)).path("manches").get(0);
		assertThat(manche.path("morceaux")).hasSize(50);
		assertThat(manche.path("reglages").path("nombreMorceaux").asInt()).isEqualTo(50);
	}

	@Test
	void uneMancheDUnAutreLieuResteIntrouvableMemeSousUneSoireeDuLieu() throws Exception {
		var claude = connecter(cle(SessionAnimateurHttp.ouvrir(port, json)));
		var autre = connecter(cle(SessionAnimateurHttp.ouvrir(port, json)));
		String soireeA = reussite(claude, "creer_soiree", Map.of("titre", "Chez A")).path("id").asString();
		String soireeB = reussite(autre, "creer_soiree", Map.of("titre", "Chez B")).path("id").asString();
		String mancheB = reussite(autre, "ajouter_manche", Map.of("soireeId", soireeB, "mode", "BLIND_TEST",
				"reglages", Map.of("source", Map.of("type", "SELECTION")))).path("id").asString();
		reussite(autre, "ajouter_morceaux", Map.of("soireeId", soireeB, "mancheId", mancheB,
				"idsDeezer", List.of(GET_LUCKY.idDeezer())));

		assertThat(claude.callTool(appel("chercher_morceaux", Map.of("soireeId", soireeA, "mancheId", mancheB,
				"recherche", "daft")))).satisfies(refus("RESSOURCE_INTROUVABLE"));
		assertThat(claude.callTool(appel("ajouter_morceaux", Map.of("soireeId", soireeA, "mancheId", mancheB,
				"idsDeezer", List.of(ONE_MORE_TIME.idDeezer()))))).satisfies(refus("RESSOURCE_INTROUVABLE"));
		assertThat(claude.callTool(appel("ajouter_morceaux", Map.of("soireeId", soireeB, "mancheId", mancheB,
				"idsDeezer", List.of(ONE_MORE_TIME.idDeezer()))))).satisfies(refus("RESSOURCE_INTROUVABLE"));
		assertThat(reussite(autre, "consulter_soiree", Map.of("soireeId", soireeB)).path("manches").get(0)
				.path("morceaux").valueStream().map(morceau -> morceau.path("idDeezer").asLong()))
				.containsExactly(GET_LUCKY.idDeezer());
	}

	@Test
	void uneRequeteVenueDUnAutreSiteEstRefuseeMemeAvecUneCleValide() throws Exception {
		String cle = cle(SessionAnimateurHttp.ouvrir(port, json));
		assertThatThrownBy(() -> connecter(cle, "https://site-tiers.example")).isInstanceOf(RuntimeException.class);
		var refus = RestClient.create("http://localhost:" + port).post().uri("/mcp")
				.header("Authorization", "Bearer " + cle).header("Origin", "https://site-tiers.example").body(Map.of())
				.retrieve().onStatus(HttpStatusCode::isError, (requete, reponse) -> { }).toEntity(String.class);
		assertThat(refus.getStatusCode().value()).isEqualTo(403);
		assertThat(json.readTree(refus.getBody()).path("code").asString()).isEqualTo("ACCES_REFUSE");
		var memeSite = connecter(cle, "http://localhost:" + port);
		assertThat(reussite(memeSite, "lister_soirees", Map.of()).path("soirees")).isEmpty();
	}

	@Test
	void uneCleNeVoitNiNeModifieLesSoireesDUnAutreLieu() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var autreLieu = SessionAnimateurHttp.ouvrir(port, json);
		var claude = connecter(cle(rayen));
		String soireeDeRayen = reussite(claude, "creer_soiree", Map.of("titre", "Chez Rayen")).path("id").asString();
		var intrus = connecter(cle(autreLieu));

		assertThat(intrus.callTool(appel("consulter_soiree", Map.of("soireeId", soireeDeRayen))))
				.satisfies(refus("RESSOURCE_INTROUVABLE"));
		assertThat(intrus.callTool(appel("ajouter_manche", Map.of("soireeId", soireeDeRayen, "mode", "KARAOKE"))))
				.satisfies(refus("RESSOURCE_INTROUVABLE"));
		assertThat(intrus.callTool(appel("consulter_classement", Map.of("soireeId", soireeDeRayen))))
				.satisfies(refus("RESSOURCE_INTROUVABLE"));
		assertThat(reussite(intrus, "lister_soirees", Map.of()).path("soirees")).isEmpty();
		assertThat(reussite(claude, "consulter_soiree", Map.of("soireeId", soireeDeRayen)).path("manches")).isEmpty();
	}

	@Test
	void uneSoireeLanceeNeSePreparePlusEtSonClassementSeLitUneFoisTerminee() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var claude = connecter(cle(rayen));
		String soireeId = reussite(claude, "creer_soiree", Map.of("titre", "Vendredi")).path("id").asString();
		assertThat(claude.callTool(appel("consulter_classement", Map.of("soireeId", soireeId))))
				.satisfies(refus("ETAT_INCOMPATIBLE"));
		assertThat(http(HttpMethod.POST, "/api/soirees/" + soireeId + "/ouverture", rayen).getStatusCode().value())
				.isEqualTo(200);
		reussite(claude, "ajouter_manche", Map.of("soireeId", soireeId, "mode", "KARAOKE"));

		changerEtat(soireeId, "EN_COURS");
		assertThat(claude.callTool(appel("ajouter_manche", Map.of("soireeId", soireeId, "mode", "KARAOKE"))))
				.satisfies(refus("ETAT_INCOMPATIBLE"));
		assertThat(reussite(claude, "consulter_soiree", Map.of("soireeId", soireeId)).path("manches")).hasSize(1);

		changerEtat(soireeId, "TERMINEE");
		assertThat(reussite(claude, "consulter_classement", Map.of("soireeId", soireeId)).path("classement")).isEmpty();
	}

	@Test
	void desParametresInvalidesSontRefusesSansRienCreer() throws Exception {
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		var claude = connecter(cle(rayen));
		assertThat(claude.callTool(appel("creer_soiree", Map.of("titre", "   ")))).satisfies(refus("DONNEES_INVALIDES"));
		assertThat(claude.callTool(appel("creer_soiree", Map.of("titre", "Samedi", "format", "DUO"))))
				.satisfies(refus("REQUETE_INVALIDE"));
		assertThat(claude.callTool(appel("consulter_soiree", Map.of("soireeId", "pas-un-uuid"))))
				.satisfies(refus("REQUETE_INVALIDE"));
		assertThat(reussite(claude, "lister_soirees", Map.of()).path("soirees")).isEmpty();

		String soireeId = reussite(claude, "creer_soiree", Map.of("titre", "Samedi")).path("id").asString();
		assertThat(claude.callTool(appel("ajouter_manche", Map.of("soireeId", soireeId, "mode", "QUIZ"))))
				.satisfies(refus("REQUETE_INVALIDE"));
		assertThat(claude.callTool(appel("ajouter_manche", Map.of("soireeId", soireeId, "mode", "FREESTYLE"))))
				.satisfies(refus("REQUETE_INVALIDE"));
		String karaoke = reussite(claude, "ajouter_manche", Map.of("soireeId", soireeId, "mode", "KARAOKE"))
				.path("id").asString();
		assertThat(claude.callTool(appel("chercher_morceaux", Map.of("soireeId", soireeId, "mancheId", karaoke,
				"recherche", "daft")))).satisfies(refus("ETAT_INCOMPATIBLE"));
		assertThat(reussite(claude, "consulter_soiree", Map.of("soireeId", soireeId)).path("manches")).hasSize(1);
	}

	@Test
	void sansCleValideLeClientMcpNeSeConnectePas() throws Exception {
		assertThatThrownBy(() -> connecter(null)).isInstanceOf(RuntimeException.class);
		assertThatThrownBy(() -> connecter("A".repeat(43))).isInstanceOf(RuntimeException.class);
		var rayen = SessionAnimateurHttp.ouvrir(port, json);
		String cle = cle(rayen);
		connecter(cle);
		String id = json.readTree(http(HttpMethod.GET, "/api/assistant/cles", rayen).getBody())
				.path("cles").get(0).path("id").asString();
		assertThat(http(HttpMethod.DELETE, "/api/assistant/cles/" + id, rayen).getStatusCode().value()).isEqualTo(204);
		assertThatThrownBy(() -> connecter(cle)).isInstanceOf(RuntimeException.class);
	}

	@Test
	void lesOutilsExposesSontCeuxDocumentesDansDocsAssistant() throws Exception {
		var claude = connecter(cle(SessionAnimateurHttp.ouvrir(port, json)));
		Set<String> exposes = claude.listTools().tools().stream().map(McpSchema.Tool::name).collect(Collectors.toSet());
		String documentation = Files.readString(Path.of("docs/assistant.md"));
		Set<String> documentes = OUTIL_DOCUMENTE.matcher(documentation).results().map(resultat -> resultat.group(1))
				.collect(Collectors.toSet());
		assertThat(documentes).hasSize(7);
		assertThat(exposes).isEqualTo(documentes);
		assertThat(claude.listTools().tools()).allSatisfy(outil -> assertThat(outil.description()).isNotBlank());
	}

	private McpSyncClient connecter(String cle) {
		return connecter(cle, null);
	}

	private McpSyncClient connecter(String cle, String origine) {
		var requete = HttpRequest.newBuilder();
		if (cle != null) {
			requete.header("Authorization", "Bearer " + cle);
		}
		if (origine != null) {
			requete.header("Origin", origine);
		}
		var transport = HttpClientStreamableHttpTransport.builder("http://localhost:" + port).endpoint("/mcp")
				.requestBuilder(requete).build();
		var client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(10)).build();
		clients.add(client);
		client.initialize();
		return client;
	}

	private String cle(SessionAnimateurHttp session) throws Exception {
		var reponse = RestClient.create("http://localhost:" + port).post().uri("/api/assistant/cles")
				.headers(entetes -> entetes.addAll(session.entetes())).body(Map.of("nom", "Claude"))
				.retrieve().toEntity(String.class);
		return json.readTree(reponse.getBody()).path("cle").asString();
	}

	private ResponseEntity<String> http(HttpMethod methode, String route, SessionAnimateurHttp session) {
		return RestClient.create("http://localhost:" + port).method(methode).uri(route)
				.headers(entetes -> entetes.addAll(session.entetes())).retrieve()
				.onStatus(HttpStatusCode::isError, (requete, reponse) -> { }).toEntity(String.class);
	}

	private ResponseEntity<String> commande(SessionAnimateurHttp session, String soireeId, String action) {
		return RestClient.create("http://localhost:" + port).post().uri("/api/soirees/" + soireeId + "/commandes")
				.headers(entetes -> entetes.addAll(session.entetes())).header("Idempotency-Key", UUID.randomUUID().toString())
				.body(Map.of("action", action)).retrieve()
				.onStatus(HttpStatusCode::isError, (requete, reponse) -> { }).toEntity(String.class);
	}

	private void changerEtat(String soireeId, String etat) {
		jdbc.sql("update soiree set etat = :etat where id = :id").param("etat", etat)
				.param("id", UUID.fromString(soireeId)).update();
	}

	private static McpSchema.CallToolRequest appel(String outil, Map<String, Object> arguments) {
		return new McpSchema.CallToolRequest(outil, arguments);
	}

	private JsonNode reussite(McpSyncClient client, String outil, Map<String, Object> arguments) throws Exception {
		var resultat = client.callTool(appel(outil, arguments));
		assertThat(resultat.isError()).as(outil + " : " + texte(resultat)).isNotEqualTo(Boolean.TRUE);
		return json.readTree(texte(resultat));
	}

	private static java.util.function.Consumer<McpSchema.CallToolResult> refus(String code) {
		return resultat -> {
			assertThat(resultat.isError()).isTrue();
			assertThat(texte(resultat)).startsWith(code + " : ");
		};
	}

	private static String texte(McpSchema.CallToolResult resultat) {
		return resultat.content().stream().filter(McpSchema.TextContent.class::isInstance)
				.map(contenu -> ((McpSchema.TextContent) contenu).text()).collect(Collectors.joining());
	}
}
