package fr.croustyquizz.blindtest;

/** Partie à trouver d'un Morceau, avec son barème (ADR 0009, point 8). */
public enum PartieDuMorceau {
	TITRE(60),
	ARTISTE(40);

	private final int bareme;

	PartieDuMorceau(int bareme) {
		this.bareme = bareme;
	}

	/**
	 * Part d'un artiste dans les points d'artiste (ADR 0009, point 8, #327) : partage égal, le reste de la division
	 * entière allant à l'artiste principal, au rang 0. 20 et 20 pour deux artistes, 14, 13 et 13 pour trois.
	 */
	public static int partArtiste(int rang, int nombre) {
		if (nombre < 1 || rang < 0 || rang >= nombre) {
			throw new IllegalArgumentException("Rang d'artiste hors du Morceau.");
		}
		int total = ARTISTE.bareme;
		return total / nombre + (rang == 0 ? total % nombre : 0);
	}

	/** Points gagnés par le premier Joueur qui trouve cette partie ; pour l'artiste, le total à partager. */
	public int points() {
		return bareme;
	}

}
