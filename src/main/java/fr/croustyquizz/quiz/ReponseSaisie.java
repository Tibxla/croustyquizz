package fr.croustyquizz.quiz;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ReponseSaisie(
		@NotNull UUID envoiId,
		@NotNull UUID propositionId
) {
	@JsonAnySetter
	public void refuserChampInconnu(String nom, Object valeur) {
		throw new IllegalArgumentException("Champ non prévu dans ReponseSaisie : " + nom);
	}
}
