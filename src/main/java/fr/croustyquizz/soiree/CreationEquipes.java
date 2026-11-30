package fr.croustyquizz.soiree;

/** Qui crée les Équipes d'une Soirée en Format Équipe (#343, ADR 0015). */
public enum CreationEquipes {
	/** Chaque Joueur crée une Équipe ou en rejoint une. */
	JOUEURS,
	/** L'Animateur, ou un Joueur délégué EQUIPES, crée les Équipes ; les Joueurs les rejoignent. */
	ANIMATEUR
}
