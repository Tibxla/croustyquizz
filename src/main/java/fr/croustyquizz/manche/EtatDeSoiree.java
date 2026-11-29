package fr.croustyquizz.manche;

import java.time.Instant;
import java.util.UUID;

/**
 * État de la Soirée vu du socle (#111), pour le Palmarès de fin de Soirée (#118) et
 * l'enchaînement automatique des Manches (#123). Implémenté par {@code soiree} :
 * {@code manche} ne dépend jamais de {@code soiree}.
 */
public interface EtatDeSoiree {

	/** La Soirée est connue, enregistrée ou de démonstration, quel que soit son état. */
	boolean existe(UUID soireeId);

	/** Une Soirée porte cet identifiant en base, quel que soit son état. */
	boolean estEnregistree(UUID soireeId);

	/** La Soirée est lancée et pas encore terminée. */
	boolean estEnCours(UUID soireeId);

	/** La Soirée est en cours et son éventuelle Heure de fin n’est pas atteinte. */
	default boolean peutEnchainer(UUID soireeId, Instant maintenant) {
		return estEnCours(soireeId);
	}

	/** La Soirée est terminée. */
	boolean estTerminee(UUID soireeId);

	/** La Soirée est enregistrée et se trouve dans l’état {@code OUVERTE} ou {@code EN_COURS}. */
	boolean accepteLesDelegations(UUID soireeId);

}
