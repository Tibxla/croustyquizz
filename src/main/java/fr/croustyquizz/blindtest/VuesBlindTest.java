package fr.croustyquizz.blindtest;

import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatManche;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Projections du bloc {@code blindtest} par destination (contrat : BlocBlindTestSalle, BlocBlindTestConsole,
 * BlocBlindTestManette). La salle ne reçoit que le lien d'extrait signé : ni identifiant Deezer, ni titre, ni artiste
 * avant leur Révélation, hors partie déjà trouvée.
 */
// « BlindTest » nomme le Mode de jeu : PMD prend à tort la classe pour une classe de test.
@SuppressWarnings("PMD.TestClassWithoutTestCases")
final class VuesBlindTest {

	private static final String JOUEUR_ID = "joueurId";
	private static final String PSEUDO = "pseudo";

	private VuesBlindTest() {
	}

	/** Bloc d'une destination, ou {@code null} avant le premier Morceau et après la fin. */
	static Object projeter(UUID mancheId, InstantaneBlindTest instantane, Destination destination) {
		return projeter(mancheId, instantane, destination, Map.of());
	}

	/** @param equipes Équipe de chaque Joueur en Format Équipe (#346), vide en Solo */
	static Object projeter(UUID mancheId, InstantaneBlindTest instantane, Destination destination,
			Map<UUID, UUID> equipes) {
		return projeter(mancheId, instantane, destination, equipes, Map.of());
	}

	/**
	 * @param equipes Équipe de chaque Joueur en Format Équipe (#346), vide en Solo
	 * @param pseudos pseudo courant de chaque Joueur présent : un Joueur renommé après son Buzz (#31) s'affiche sous
	 *        son nouveau pseudo ; un Joueur absent de la liste (exclu) garde celui enregistré au Buzz (#359)
	 */
	static Object projeter(UUID mancheId, InstantaneBlindTest instantane, Destination destination,
			Map<UUID, UUID> equipes, Map<UUID, String> pseudos) {
		MorceauEnCours courant = instantane.courant();
		if (courant == null || instantane.etatManche() == EtatManche.TERMINEE) {
			return null;
		}
		List<Morceau> selection = instantane.etat().selection();
		Morceau morceau = selection.get(courant.numero() - 1);
		Map<String, Object> bloc = commun(mancheId, instantane.etatManche(), courant, selection.size(), morceau, pseudos);
		switch (destination.type()) {
			case SALLE -> bloc.put("lienExtrait", lienPublie(courant));
			case CONSOLE -> {
				bloc.put("reponse", revelation(morceau));
				bloc.put("joueursBloques", courant.bloques());
				// Le texte saisi ne sort que vers la Console, pour l'arbitrage (ADR 0009, point 15).
				bloc.put("propositions", courant.propositions().stream()
						.map(proposition -> proposition(proposition, pseudos)).toList());
			}
			case JOUEUR -> completerManette(bloc, instantane.etatManche(), courant, morceau, destination.joueurId(),
					equipes);
			case TOUTES_LES_MANETTES -> throw new IllegalArgumentException("Chaque Manette reçoit sa propre vue.");
		}
		return bloc;
	}

	private static Map<String, Object> commun(UUID mancheId, EtatManche etat, MorceauEnCours courant, int total,
			Morceau morceau, Map<UUID, String> pseudos) {
		Map<String, Object> bloc = new LinkedHashMap<>();
		bloc.put("mancheId", mancheId);
		bloc.put("etat", etat.name());
		bloc.put("etapeId", courant.etapeId());
		bloc.put("numero", courant.numero());
		bloc.put("total", total);
		bloc.put("phase", courant.phase().name());
		bloc.put("lecture", lecture(courant));
		bloc.put("main", main(courant.main(), pseudos));
		bloc.put("partiesTrouvees", courant.partiesTrouvees().stream().map(partie -> partie(partie, pseudos)).toList());
		// Le nombre d'artistes ne s'annonce qu'après le premier trouvé : avant, il trahirait un featuring (#327).
		bloc.put("artistesRestants", courant.unArtisteTrouve()
				? courant.artistesRestants(morceau.artistes()).size() : null);
		bloc.put("revelation", courant.phase() == PhaseBlindTest.REVELATION ? revelation(morceau) : null);
		bloc.put("arbitrage", arbitrage(courant.arbitrage(), courant.phase(), pseudos));
		return bloc;
	}

	/**
	 * Annonce publique d'un arbitrage. Un artiste refusé avant la Révélation redevient à trouver : son nom n'est pas
	 * publié, sinon un Joueur le lirait dans sa capture ; accordé, il est déjà public parmi les parties trouvées.
	 */
	private static Object arbitrage(ArbitrageMorceau arbitrage, PhaseBlindTest phase, Map<UUID, String> pseudos) {
		if (arbitrage == null) {
			return null;
		}
		boolean nomPublic = arbitrage.verdict() == VerdictChamp.JUSTE || phase == PhaseBlindTest.REVELATION;
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("partie", arbitrage.partie().name());
		vue.put("artiste", nomPublic ? arbitrage.artiste() : null);
		vue.put(JOUEUR_ID, arbitrage.joueurId());
		vue.put(PSEUDO, pseudoCourant(pseudos, arbitrage.joueurId(), arbitrage.pseudo()));
		vue.put("verdict", arbitrage.verdict().name());
		return vue;
	}

	private static Map<String, Object> proposition(PropositionJugee proposition, Map<UUID, String> pseudos) {
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("propositionId", proposition.propositionId());
		vue.put(JOUEUR_ID, proposition.joueurId());
		vue.put(PSEUDO, pseudoCourant(pseudos, proposition.joueurId(), proposition.pseudo()));
		vue.put("titre", champ(proposition.titre()));
		vue.put("artistes", artistes(proposition.artistes()));
		vue.put("points", proposition.points());
		return vue;
	}

	private static Map<String, Object> artistes(ArtistesJuges artistes) {
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("saisies", artistes.saisies());
		vue.put("verdict", artistes.verdict().name());
		vue.put("trouves", artistes.trouves().stream().map(trouve -> {
			Map<String, Object> credit = new LinkedHashMap<>();
			credit.put("artiste", trouve.artiste());
			credit.put("points", trouve.points());
			credit.put("arbitre", trouve.arbitre());
			return credit;
		}).toList());
		return vue;
	}

	private static Map<String, Object> champ(ChampJuge champ) {
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("saisie", champ.saisie());
		vue.put("verdict", champ.verdict().name());
		vue.put("arbitre", champ.arbitre());
		return vue;
	}

	private static void completerManette(Map<String, Object> bloc, EtatManche etat, MorceauEnCours courant,
			Morceau morceau, UUID joueurId, Map<UUID, UUID> equipes) {
		// Format Équipe (#346) : le blocage et le jugement d'un membre valent pour toute son Équipe.
		Set<UUID> coequipiers = EquipesDesJoueurs.coequipiers(equipes, joueurId);
		boolean bloque = coequipiers.stream().anyMatch(courant.bloques()::contains);
		MainBlindTest main = courant.main();
		boolean aLaMain = main != null && main.joueurId().equals(joueurId);
		boolean dejaJuge = coequipiers.stream().anyMatch(courant.ontPropose()::contains);
		bloc.put("peutBuzzer", courant.phase() == PhaseBlindTest.EXTRAIT && etat == EtatManche.EN_COURS && !bloque
				&& !dejaJuge);
		bloc.put("bloque", bloque);
		bloc.put("aLaMain", aLaMain);
		// Le Joueur qui a la main voit les parties de son formulaire, celles qui seront jugées.
		var encore = courant.partiesDemandees(morceau.artistes());
		var formulaire = aLaMain ? main.formulaire(encore, courant.artistesRestants(morceau.artistes())) : null;
		var demandees = aLaMain ? formulaire.parties() : encore;
		bloc.put("champsDemandes", demandees.stream().sorted().map(Enum::name).toList());
		// Un champ par artiste de son formulaire encore à trouver, pour le seul Joueur qui a la main (#327).
		bloc.put("champsArtiste", aLaMain ? formulaire.champsArtiste() : null);
		bloc.put("monBrouillon", aLaMain && main.numeroBrouillon() > 0 ? brouillon(main) : null);
	}

	/** Le lien n'est publié qu'en phases EXTRAIT et PROPOSITION, quand la salle peut jouer l'extrait. */
	private static String lienPublie(MorceauEnCours courant) {
		boolean joue = courant.phase() == PhaseBlindTest.EXTRAIT || courant.phase() == PhaseBlindTest.PROPOSITION;
		return joue && courant.lienExtrait() != null ? courant.lienExtrait().toString() : null;
	}

	private static Object lecture(MorceauEnCours courant) {
		LectureExtrait lecture = courant.lecture();
		if (lecture == null || courant.phase() == PhaseBlindTest.PREPARATION
				|| courant.phase() == PhaseBlindTest.REVELATION) {
			return null;
		}
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("etat", lecture.enLecture() ? "EN_LECTURE" : "EN_PAUSE");
		vue.put("positionMs", lecture.positionMs());
		vue.put("depuisLe", instant(lecture.depuisLe()));
		return vue;
	}

	private static Object main(MainBlindTest main, Map<UUID, String> pseudos) {
		if (main == null) {
			return null;
		}
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put(JOUEUR_ID, main.joueurId());
		vue.put(PSEUDO, pseudoCourant(pseudos, main.joueurId(), main.pseudo()));
		vue.put("echeanceLe", instant(main.saisie().echeanceLe()));
		vue.put("tempsRestantMs", main.saisie().restantMs());
		return vue;
	}

	private static Map<String, Object> partie(PartieTrouvee partie, Map<UUID, String> pseudos) {
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("partie", partie.partie().name());
		vue.put("valeur", partie.valeur());
		vue.put(JOUEUR_ID, partie.joueurId());
		vue.put(PSEUDO, pseudoCourant(pseudos, partie.joueurId(), partie.pseudo()));
		vue.put("points", partie.points());
		return vue;
	}

	private static Map<String, Object> revelation(Morceau morceau) {
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("titre", morceau.titre());
		vue.put("artiste", morceau.artiste());
		vue.put("artistes", morceau.artistes());
		vue.put("pochette", morceau.pochette() == null ? null : morceau.pochette().toString());
		return vue;
	}

	private static Map<String, Object> brouillon(MainBlindTest main) {
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("numero", main.numeroBrouillon());
		vue.put("titre", main.brouillon().titre());
		vue.put("artistes", main.brouillon().artistes());
		return vue;
	}

	/** Pseudo courant du Joueur, ou celui enregistré dans la Manche s'il n'est plus présent (#359). */
	private static String pseudoCourant(Map<UUID, String> pseudos, UUID joueurId, String enregistre) {
		return pseudos.getOrDefault(joueurId, enregistre);
	}

	/** Instant au format du contrat (« Z » final) ; {@code null} reste nul. */
	private static String instant(Instant instant) {
		return instant == null ? null : instant.toString();
	}

}
