package fr.croustyquizz.soiree;

import java.util.List;

import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.ManchePersistante;

/** Limite et retrait des Manches mises au programme par les Joueurs. */
final class ProgrammeLibreService {
	private static final int LIMITE_MANCHES_EN_ATTENTE = 2;

	private ProgrammeLibreService() { }

	static boolean estEnCours(Soiree soiree) {
		return soiree.getPilotage() == Pilotage.LIBRE_SERVICE && soiree.getEtat() == EtatSoiree.EN_COURS;
	}

	static boolean peutAjouterManche(List<ManchePersistante> programme) {
		return programme.stream().filter(ProgrammeLibreService::estAjoutDeJoueurEnAttente)
				.limit(LIMITE_MANCHES_EN_ATTENTE).count() < LIMITE_MANCHES_EN_ATTENTE;
	}

	static boolean estAjoutDeJoueurEnAttente(ManchePersistante manche) {
		return manche.estAjouteeParUnJoueur() && manche.getEtat() == EtatManche.PRETE;
	}
}
