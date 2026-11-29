package fr.croustyquizz.soiree;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotNull;

/** Corps de piloterSoiree, commun à la route et au pilotage interne. */
record CommandeSoiree(@NotNull Action action, @JsonInclude(JsonInclude.Include.NON_NULL) UUID mancheId) {
	CommandeSoiree(Action action) {
		this(action, null);
	}

	enum Action { LANCER, MANCHE_SUIVANTE, TERMINER }

	@JsonAnySetter
	public void refuserChampInconnu(String nom, Object valeur) {
		throw new IllegalArgumentException("Champ non prévu dans CommandeSoiree.");
	}
}
