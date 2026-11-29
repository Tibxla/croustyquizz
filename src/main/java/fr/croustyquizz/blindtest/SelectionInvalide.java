package fr.croustyquizz.blindtest;

/** Sélection composée à corriger par l'Animateur (#295) : le message, montré tel quel, dit quoi corriger. */
public class SelectionInvalide extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public SelectionInvalide(String message) {
		super(message);
	}

}
