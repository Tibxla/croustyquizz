package fr.croustyquizz.soiree;

/** La Manette d'un Joueur exclu tente de revenir dans la même Soirée, quel que soit le pseudo (#11). */
public class JoueurExclu extends RuntimeException {

	private static final long serialVersionUID = 1L;

	/** Motif affiché par la Manette, au refus d'une arrivée comme à celui d'une connexion. */
	public static final String MOTIF = "Tu ne fais plus partie de cette Soirée.";

	public JoueurExclu() {
		super(MOTIF);
	}

}
