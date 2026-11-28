package fr.croustyquizz.soiree;

import java.util.UUID;

/** Salle telle que le contrat HTTP la montre. */
record ProjectionSalle(UUID id, String nom) {

	static ProjectionSalle de(Salle salle) {
		return new ProjectionSalle(salle.getId(), salle.getNom());
	}
}
