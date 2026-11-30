package fr.croustyquizz.soiree;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Soirée telle que le contrat la montre ({@code Soiree} dans schemas.yaml). */
record ProjectionSoiree(UUID id, String titre, Format format, Pilotage pilotage, EtatSoiree etat, String codeAcces,
		@JsonInclude(JsonInclude.Include.NON_NULL) Instant heureFin,
		@JsonInclude(JsonInclude.Include.NON_NULL) CreationEquipes creationEquipes) {

	static ProjectionSoiree de(Soiree soiree) {
		return new ProjectionSoiree(soiree.getId(), soiree.getTitre(), soiree.getFormat(), soiree.getPilotage(),
				soiree.getEtat(), soiree.getCodeAcces(), soiree.getHeureFin(),
				// Le réglage n'a de sens qu'en Format Équipe (#343) : absent en Solo.
				soiree.getFormat() == Format.EQUIPE ? soiree.getCreationEquipes() : null);
	}

}
