package fr.croustyquizz.blindtest;

import java.util.Objects;

/**
 * Réglages publics d'une Manche de Blind test, publiés à toutes les destinations : la Sélection n'y figure jamais,
 * elle reste privée au serveur (ADR 0009, point 1). Pour une Sélection composée, {@code nombreMorceaux} est tenu égal
 * à sa taille, de 0 à 50 ; une Sélection vide bloque le lancement.
 */
public record ReglagesBlindTest(SourceDeMorceaux source, int nombreMorceaux) {

	public static final int NOMBRE_MAX_MORCEAUX = 50;

	public ReglagesBlindTest {
		Objects.requireNonNull(source, "source");
		int minimum = source.estComposee() ? 0 : 1;
		if (nombreMorceaux < minimum || nombreMorceaux > NOMBRE_MAX_MORCEAUX) {
			throw new IllegalArgumentException("Une Manche de Blind test compte de 1 à 50 Morceaux.");
		}
	}

	/** Réglages d'une Sélection composée de {@code nombreMorceaux} Morceaux. */
	public static ReglagesBlindTest composee(int nombreMorceaux) {
		return new ReglagesBlindTest(SourceDeMorceaux.selection(), nombreMorceaux);
	}

}
