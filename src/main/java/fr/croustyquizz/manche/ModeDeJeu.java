package fr.croustyquizz.manche;

/** Type d'animation jouable pendant une Soirée (voir GLOSSARY.md). */
public enum ModeDeJeu {
	QUIZ,
	BLIND_TEST,
	KARAOKE,
	FREESTYLE;

	public boolean compteAuClassementGeneral() {
		return this == QUIZ || this == BLIND_TEST;
	}
	public boolean aDesPassages() {
		return this == KARAOKE || this == FREESTYLE;
	}
}
