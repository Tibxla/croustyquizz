package fr.croustyquizz.manche;

import java.util.UUID;
import java.util.regex.Pattern;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

/**
 * Corps de piloterManche, avec l’étape visée par la Console et sa phase pour {@code PASSER_ETAPE}.
 * L’omission de la phase à la sérialisation conserve l’empreinte des envois sans phase.
 */
public record InterventionDeManche(@NotNull Action action, UUID etapeId,
		@JsonInclude(JsonInclude.Include.NON_NULL) String phase) {
	private static final Pattern CARACTERE_NON_BLANC = Pattern.compile("[^\\s\\p{Z}\\u0085\\uFEFF]");

	public InterventionDeManche {
		if (phase != null && !CARACTERE_NON_BLANC.matcher(phase).find()) {
			throw new IllegalArgumentException("La phase doit contenir au moins un caractère non blanc.");
		}
	}

	public InterventionDeManche(Action action, UUID etapeId) {
		this(action, etapeId, null);
	}

	@JsonCreator
	static InterventionDeManche lire(@JsonProperty("action") Action action, @JsonProperty("etapeId") UUID etapeId,
			@JsonProperty("phase") JsonNode phase) {
		if (phase == null || phase.isNull()) {
			return new InterventionDeManche(action, etapeId);
		}
		if (!phase.isString()) {
			throw new IllegalArgumentException("La phase doit être une chaîne de caractères.");
		}
		return new InterventionDeManche(action, etapeId, phase.asString());
	}

	@JsonAnySetter
	public void refuserChampInconnu(String nom, Object valeur) { throw new IllegalArgumentException("Champ non prévu dans CommandeManche."); }
	public enum Action { METTRE_EN_PAUSE, REPRENDRE, PASSER_ETAPE, TERMINER }
	public ResultatDeCommande appliquer(DeroulementDeManche deroulement, CommandePilotage commande) {
		return appliquer(deroulement, commande, false);
	}
	ResultatDeCommande appliquer(DeroulementDeManche deroulement, CommandePilotage commande, boolean libreService) {
		if (!deroulement.viseEtape(etapeId)) {
			if (libreService && etapeId != null) {
				return perimee();
			}
			return new Refuse(409, "ETAPE_INACTIVE", "Cette étape n'est pas l'étape courante.");
		}
		if (action == Action.PASSER_ETAPE && phase != null) {
			String phaseCourante = deroulement.phaseCourante();
			if (phaseCourante != null && !phase.equals(phaseCourante)) {
				return new Refuse(409, "COMMANDE_PERIMEE", "La phase affichée a changé.");
			}
		}
		return switch (action) {
			case METTRE_EN_PAUSE -> deroulement.mettreEnPause(commande);
			case REPRENDRE -> deroulement.reprendre(commande);
			case PASSER_ETAPE -> deroulement.passerEtape(commande);
			case TERMINER -> deroulement.terminer(commande);
		};
	}
	static Refuse perimee() {
		return new Refuse(409, "COMMANDE_PERIMEE", "La Manche ou son étape a changé depuis l’affichage.");
	}

	public EtatManche etatCible() {
		return switch (action) {
			case METTRE_EN_PAUSE -> EtatManche.EN_PAUSE;
			case REPRENDRE -> EtatManche.EN_COURS;
			case TERMINER -> EtatManche.TERMINEE;
			case PASSER_ETAPE -> null;
		};
	}
}
