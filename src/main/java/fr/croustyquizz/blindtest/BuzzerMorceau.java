package fr.croustyquizz.blindtest;

import fr.croustyquizz.manche.ActionJoueur;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Buzz transmis par la route commune {@code envoyerBuzz}, qui nomme le Morceau visé (ADR 0009, point 5).
 *
 * @param coequipiers le Joueur et ses coéquipiers en Format Équipe (#346), lui seul sinon
 */
public record BuzzerMorceau(UUID joueurId, String pseudo, Instant recueLe, UUID envoiId, UUID etapeId,
		Set<UUID> coequipiers) implements ActionJoueur {

	/** Buzz d'un Joueur sans Équipe. */
	public BuzzerMorceau(UUID joueurId, String pseudo, Instant recueLe, UUID envoiId, UUID etapeId) {
		this(joueurId, pseudo, recueLe, envoiId, etapeId, Set.of(joueurId));
	}

	public BuzzerMorceau {
		Objects.requireNonNull(joueurId, "joueurId");
		Objects.requireNonNull(pseudo, "pseudo");
		Objects.requireNonNull(recueLe, "recueLe");
		Objects.requireNonNull(envoiId, "envoiId");
		Objects.requireNonNull(etapeId, "etapeId");
		coequipiers = coequipiers == null || coequipiers.isEmpty() ? Set.of(joueurId) : Set.copyOf(coequipiers);
	}

}
