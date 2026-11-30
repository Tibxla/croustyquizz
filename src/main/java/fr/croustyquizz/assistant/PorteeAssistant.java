package fr.croustyquizz.assistant;

import java.util.Objects;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Ce qu'une Clé d'Assistant autorise : agir pour son Lieu (ADR 0016). Ce n'est ni un {@code Acteur} ni un Animateur.
 * Les outils MCP la lisent sur la requête que la chaîne de sécurité de {@code /mcp} a authentifiée.
 */
public record PorteeAssistant(UUID cleId, UUID lieuId) {
	private static final String ATTRIBUT = PorteeAssistant.class.getName();

	public PorteeAssistant {
		Objects.requireNonNull(cleId, "cleId");
		Objects.requireNonNull(lieuId, "lieuId");
	}

	public static PorteeAssistant de(HttpServletRequest requete) {
		return Objects.requireNonNull((PorteeAssistant) requete.getAttribute(ATTRIBUT),
				"Requête MCP non authentifiée par une Clé d'Assistant");
	}

	/** La portée attachée par la chaîne de sécurité de {@code /mcp}, ou {@code null}. */
	static PorteeAssistant attachee(HttpServletRequest requete) {
		return (PorteeAssistant) requete.getAttribute(ATTRIBUT);
	}

	void attacher(HttpServletRequest requete) {
		requete.setAttribute(ATTRIBUT, this);
	}
}
