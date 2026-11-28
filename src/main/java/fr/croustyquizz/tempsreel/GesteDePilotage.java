package fr.croustyquizz.tempsreel;

import java.util.UUID;

/** Geste annoncé à l'Écran de salle après validation de la commande du Joueur. */
public record GesteDePilotage(UUID joueurId, Action action) {
	public enum Action { LANCER_MANCHE, PASSER_PASSAGE }
}
