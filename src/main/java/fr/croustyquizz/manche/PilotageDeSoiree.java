package fr.croustyquizz.manche;

import java.util.UUID;

/**
 * Le Pilotage vaut pour toute la Soirée. Le package {@code soiree} fournit le
 * Pilotage des Soirées enregistrées lors de leur création (#6).
 * Les implémentations {@code @Fallback} servent uniquement aux Soirées absentes de la base.
 */
@FunctionalInterface
public interface PilotageDeSoiree {
	/** Vrai exactement quand la Soirée est en Pilotage Automatique. */
	boolean estAutomatique(UUID soireeId);

	/** Vrai pour une Soirée enregistrée en Pilotage Libre-service. */
	default boolean estLibreService(UUID soireeId) {
		return false;
	}

	/** Vérifie le droit d’un Joueur à piloter la Soirée, sous le verrou pour une mutation. */
	default boolean joueurPeutPiloter(Acteur acteur) {
		return false;
	}

	/** Indique si la Soirée permet un choix de Pilotage de démonstration avant le démarrage. */
	default boolean estModifiable(UUID soireeId) {
		return false;
	}
}
