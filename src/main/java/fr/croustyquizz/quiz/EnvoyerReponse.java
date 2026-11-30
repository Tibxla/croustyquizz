package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.ActionJoueur;
import fr.croustyquizz.manche.Acteur;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record EnvoyerReponse(
		Acteur acteur,
		Instant recueLe,
		UUID envoiId,
		UUID etapeId,
		UUID propositionId,
		Set<UUID> coequipiers
) implements ActionJoueur {
	public EnvoyerReponse(
			Acteur acteur,
			Instant recueLe,
			UUID envoiId,
			UUID etapeId,
			UUID propositionId
	) {
		this(acteur, recueLe, envoiId, etapeId, propositionId, Set.of(acteur.identifiant()));
	}

	public EnvoyerReponse {
		coequipiers = coequipiers == null || coequipiers.isEmpty()
				? Set.of(acteur.identifiant())
				: Set.copyOf(coequipiers);
	}

	@Override
	public UUID joueurId() {
		return acteur.identifiant();
	}
}
