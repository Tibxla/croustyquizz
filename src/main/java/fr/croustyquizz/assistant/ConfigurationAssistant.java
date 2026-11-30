package fr.croustyquizz.assistant;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import fr.croustyquizz.manche.Probleme;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.LimiteDeRequetes;
import tools.jackson.databind.json.JsonMapper;

/**
 * Chaîne de sécurité du serveur MCP : une Clé d'Assistant en Bearer, sans session ni cookie, donc sans CSRF.
 * Elle n'existe que si {@value #ACTIF} vaut true (ADR 0016) ; la session d'un Animateur n'y donne aucun accès.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(ConfigurationAssistant.ACTIF)
public class ConfigurationAssistant {
	public static final String ACTIF = "croustyquizz.assistant.actif";
	public static final String ROUTE_MCP = "/mcp";
	private static final String PREFIXE = "Bearer ";

	@Bean
	@Order(1)
	SecurityFilterChain securiteAssistant(HttpSecurity http, ClesDAssistant cles, LimiteDeRequetes limites, JsonMapper json)
			throws Exception {
		return http.securityMatcher(ROUTE_MCP, ROUTE_MCP + "/**")
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				// Pas de CSRF ici : cette chaîne ne crée ni ne lit aucune session ni aucun cookie. Seul l'en-tête
				// Authorization, qu'un site tiers ne peut pas faire envoyer par le navigateur, authentifie la requête.
				.csrf(csrf -> csrf.disable())
				.requestCache(cache -> cache.disable())
				.logout(sortie -> sortie.disable())
				.addFilterBefore(new FiltreCleDAssistant(cles, limites), AuthorizationFilter.class)
				.authorizeHttpRequests(acces -> acces.anyRequest().authenticated())
				.exceptionHandling(refus -> refus
						.authenticationEntryPoint((requete, reponse, erreur) -> refuser(json, requete, reponse))
						.accessDeniedHandler((requete, reponse, erreur) -> refuser(json, requete, reponse)))
				.build();
	}

	private static void refuser(JsonMapper json, HttpServletRequest requete, HttpServletResponse reponse)
			throws IOException {
		var refus = new Refuse(401, "AUTHENTIFICATION_REQUISE", "Clé d’Assistant absente, invalide ou révoquée. "
				+ "Génère une Clé dans la Console et colle-la dans ton Assistant.");
		reponse.setStatus(refus.statutHttp());
		reponse.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		reponse.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
		reponse.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		json.writeValue(reponse.getOutputStream(), Probleme.de(refus, requete.getRequestURI()));
	}

	/**
	 * Compte la requête par adresse, puis l'authentifie quand son Bearer est une Clé d'Assistant non révoquée ; sinon la
	 * laisse anonyme. Le seuil passe avant la base : une rafale de Clés inventées n'occupe pas les connexions des Soirées.
	 */
	private static final class FiltreCleDAssistant extends OncePerRequestFilter {
		private final ClesDAssistant cles;
		private final LimiteDeRequetes limites;

		FiltreCleDAssistant(ClesDAssistant cles, LimiteDeRequetes limites) {
			this.cles = cles;
			this.limites = limites;
		}

		@Override
		protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain suite)
				throws ServletException, IOException {
			if (!limites.admettreAssistant(requete, reponse)) {
				return;
			}
			String autorisation = requete.getHeader(HttpHeaders.AUTHORIZATION);
			if (autorisation != null && autorisation.regionMatches(true, 0, PREFIXE, 0, PREFIXE.length())) {
				cles.authentifier(autorisation.substring(PREFIXE.length())).ifPresent(portee -> {
					portee.attacher(requete);
					var contexte = SecurityContextHolder.createEmptyContext();
					contexte.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(portee, null,
							AuthorityUtils.NO_AUTHORITIES));
					SecurityContextHolder.setContext(contexte);
				});
			}
			suite.doFilter(requete, reponse);
		}
	}
}
