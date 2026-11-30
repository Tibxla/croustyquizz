package fr.croustyquizz.soiree;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** Description HTTP destinée à l’Animateur, avec la Salle de la Soirée. */
record DescriptionSoiree(@JsonUnwrapped ProjectionSoiree soiree, ProjectionSalle salle) {

	static DescriptionSoiree de(Soiree soiree) {
		Salle salle = soiree.getSalle();
		return new DescriptionSoiree(ProjectionSoiree.de(soiree), salle == null ? null : ProjectionSalle.de(salle));
	}
}
