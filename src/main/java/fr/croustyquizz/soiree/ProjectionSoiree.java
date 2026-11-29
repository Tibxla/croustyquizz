package fr.croustyquizz.soiree;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Soirée telle que le contrat la montre ({@code Soiree} dans schemas.yaml). */
record ProjectionSoiree(UUID id, String titre, Format format, Pilotage pilotage, EtatSoiree etat, String codeAcces,
		@JsonInclude(JsonInclude.Include.NON_NULL) Instant heureFin) {

	static ProjectionSoiree de(Soiree soiree) {
		return new ProjectionSoiree(soiree.getId(), soiree.getTitre(), soiree.getFormat(), soiree.getPilotage(),
				soiree.getEtat(), soiree.getCodeAcces(), soiree.getHeureFin());
	}

}
