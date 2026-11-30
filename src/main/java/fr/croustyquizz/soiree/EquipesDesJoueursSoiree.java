package fr.croustyquizz.soiree;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.blindtest.EquipesDesJoueurs;

/** Équipe de chaque Joueur d'une Soirée enregistrée en Format Équipe, exclus compris (#346). */
@Component
class EquipesDesJoueursSoiree implements EquipesDesJoueurs {

	private final DepotDeSoirees soirees;
	private final DepotDeJoueurs joueurs;

	EquipesDesJoueursSoiree(DepotDeSoirees soirees, DepotDeJoueurs joueurs) {
		this.soirees = soirees;
		this.joueurs = joueurs;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean formatEquipe(UUID soireeId) {
		return soirees.findById(soireeId).filter(soiree -> soiree.getFormat() == Format.EQUIPE).isPresent();
	}

	@Override
	@Transactional(readOnly = true)
	public Map<UUID, UUID> equipeParJoueur(UUID soireeId) {
		if (!formatEquipe(soireeId)) {
			return Map.of();
		}
		Map<UUID, UUID> equipes = new HashMap<>();
		for (Joueur joueur : joueurs.findBySoireeIdOrderByArriveLeAsc(soireeId)) {
			if (joueur.getEquipeId() != null) {
				equipes.put(joueur.getId(), joueur.getEquipeId());
			}
		}
		return Map.copyOf(equipes);
	}
}
