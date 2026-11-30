package fr.croustyquizz.blindtest;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Équipe de chaque Joueur d'une Soirée en Format Équipe (ADR 0015, #346), exclus compris ; vide en Solo ou pour une
 * Soirée de démonstration. Les Équipes sont figées pendant la Soirée : le Blind test y lit, au Buzz comme à la
 * projection, quels Joueurs jouent ensemble.
 */
@FunctionalInterface
public interface EquipesDesJoueurs {

	/** Aucune Équipe : chaque Joueur joue pour son compte. */
	EquipesDesJoueurs SOLO = soireeId -> Map.of();

	Map<UUID, UUID> equipeParJoueur(UUID soireeId);

	/** Vrai si la Soirée est en Format Équipe (ADR 0015). */
	default boolean formatEquipe(UUID soireeId) {
		return false;
	}

	/** Le Joueur et ses coéquipiers ; lui seul s'il n'a pas d'Équipe. */
	static Set<UUID> coequipiers(Map<UUID, UUID> equipes, UUID joueurId) {
		UUID equipe = equipes.get(joueurId);
		if (equipe == null) {
			return Set.of(joueurId);
		}
		return equipes.entrySet().stream().filter(entree -> equipe.equals(entree.getValue())).map(Map.Entry::getKey)
				.collect(Collectors.toUnmodifiableSet());
	}
}
