package fr.croustyquizz.soiree;

import tools.jackson.databind.JsonNode;

import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.Refuse;

/**
 * Demande d'ajout d'une Manche, {@code { mode, reglages }} ou {@code { mode }} pour les réglages par défaut, lue de la
 * même façon depuis la Console et depuis l'Assistant (ADR 0016) : les bornes du contrat (CreationManche) ne s'écrivent
 * qu'ici.
 *
 * @param reglages nul quand la Manche prend les réglages par défaut de son Mode de jeu
 */
record DemandeDeManche(ModeDeJeu mode, JsonNode reglages) {
	/** Bornes du contrat : ReglagesBlindTest.nombreMorceaux et SourceDeMorceaux.idDeezer. */
	private static final int NOMBRE_MAX_MORCEAUX = 50;
	private static final long ID_DEEZER_MAX = 9_007_199_254_740_991L;

	static boolean parDefaut(JsonNode demande) {
		return demande.isObject() && demande.size() == 1 && demande.path("reglages").isMissingNode();
	}

	static DemandeDeManche lire(JsonNode demande) {
		JsonNode reglages = demande.path("reglages");
		boolean parDefaut = parDefaut(demande);
		if (!parDefaut && (!demande.isObject() || demande.size() != 2 || !reglages.isObject())) {
			throw reglagesInvalides();
		}
		ModeDeJeu mode = switch (demande.path("mode").asString("")) {
			case "QUIZ" -> ModeDeJeu.QUIZ;
			case "KARAOKE" -> ModeDeJeu.KARAOKE;
			case "BLIND_TEST" -> ModeDeJeu.BLIND_TEST;
			case "FREESTYLE" -> ModeDeJeu.FREESTYLE;
			default -> throw reglagesInvalides();
		};
		if (parDefaut && mode == ModeDeJeu.QUIZ) {
			throw reglagesInvalides();
		}
		if (mode == ModeDeJeu.QUIZ && (reglages.size() != 2 || !entierPositif(reglages.path("nombreEtapes"), 100)
				|| !entierPositif(reglages.path("tempsParEtapeSecondes"), 3600))) {
			throw reglagesInvalides();
		}
		if (!parDefaut && mode == ModeDeJeu.BLIND_TEST && !reglagesBlindTestValides(reglages)) {
			throw reglagesInvalides();
		}
		return new DemandeDeManche(mode, parDefaut ? null : reglages);
	}

	/**
	 * ReglagesBlindTest : une source Deezer et de 1 à 50 Morceaux, rien d'autre (la sélection n'y figure jamais) ; ou
	 * une Sélection composée, sans nombre, que le serveur déduit de la Sélection (#295).
	 */
	private static boolean reglagesBlindTestValides(JsonNode reglages) {
		JsonNode source = reglages.path("source");
		if (reglages.size() == 1 && source.isObject() && source.size() == 1
				&& "SELECTION".equals(source.path("type").asString(""))) {
			return true;
		}
		JsonNode idDeezer = source.path("idDeezer");
		return reglages.size() == 2 && entierPositif(reglages.path("nombreMorceaux"), NOMBRE_MAX_MORCEAUX)
				&& source.isObject() && source.size() == 2
				&& ("PLAYLIST".equals(source.path("type").asString("")) || "GENRE".equals(source.path("type").asString("")))
				&& idDeezer.isIntegralNumber() && idDeezer.canConvertToLong() && idDeezer.longValue() >= 0
				&& idDeezer.longValue() <= ID_DEEZER_MAX;
	}

	private static boolean entierPositif(JsonNode valeur, int maximum) {
		return valeur.isIntegralNumber() && valeur.canConvertToInt() && valeur.intValue() >= 1 && valeur.intValue() <= maximum;
	}

	private static RuntimeException reglagesInvalides() {
		return new Refuse(400, "REQUETE_INVALIDE", "Le Mode de jeu ou les réglages de la Manche sont invalides.").exception();
	}
}
