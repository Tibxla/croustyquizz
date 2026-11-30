package fr.croustyquizz.assistant;

import java.util.Map;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

/**
 * Transport MCP sans état sous {@value ConfigurationAssistant#ROUTE_MCP} : il remplace celui de Spring AI pour confier
 * à chaque outil la {@link PorteeAssistant} que la chaîne de sécurité a attachée à la requête HTTP.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(ConfigurationAssistant.ACTIF)
class ConfigurationServeurMcp {
	static final String PORTEE = "portee";

	@Bean
	WebMvcStatelessServerTransport transportMcpDeLAssistant(JsonMapper json) {
		return WebMvcStatelessServerTransport.builder()
				.jsonMapper(new JacksonMcpJsonMapper(json))
				.messageEndpoint(ConfigurationAssistant.ROUTE_MCP)
				.contextExtractor(requete -> {
					PorteeAssistant portee = PorteeAssistant.attachee(requete.servletRequest());
					return portee == null ? McpTransportContext.EMPTY : McpTransportContext.create(Map.of(PORTEE, portee));
				})
				.build();
	}
}
