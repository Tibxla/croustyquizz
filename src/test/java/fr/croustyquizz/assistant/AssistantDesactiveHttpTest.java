package fr.croustyquizz.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;

import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import tools.jackson.databind.json.JsonMapper;

/** L'interrupteur croustyquizz.assistant.actif retire l'Assistant sans changer de code (ADR 0016). */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "croustyquizz.assistant.actif=false")
@Import(TestcontainersConfiguration.class)
class AssistantDesactiveHttpTest {

	@LocalServerPort
	private int port;

	@Autowired
	private JsonMapper json;

	@Test
	void niLesClesNiLeServeurMcpNExistentQuandLAssistantEstCoupe() throws Exception {
		var session = SessionAnimateurHttp.ouvrir(port, json);
		var client = RestClient.create("http://localhost:" + port);
		var liste = client.get().uri("/api/assistant/cles").headers(entetes -> entetes.addAll(session.entetes()))
				.retrieve().onStatus(HttpStatusCode::isError, (requete, reponse) -> { }).toEntity(String.class);
		var generation = client.post().uri("/api/assistant/cles").headers(entetes -> entetes.addAll(session.entetes()))
				.body(Map.of("nom", "Claude")).retrieve().onStatus(HttpStatusCode::isError, (requete, reponse) -> { })
				.toEntity(String.class);
		var mcp = client.post().uri("/mcp").body(Map.of()).retrieve()
				.onStatus(HttpStatusCode::isError, (requete, reponse) -> { }).toEntity(String.class);
		assertThat(liste.getStatusCode().value()).isEqualTo(404);
		assertThat(generation.getStatusCode().value()).isEqualTo(404);
		assertThat(mcp.getStatusCode().value()).isEqualTo(404);
	}
}
