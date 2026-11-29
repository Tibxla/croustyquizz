package fr.croustyquizz.blindtest;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * État immuable du Morceau courant. Chaque transition rend une nouvelle valeur.
 *
 * @param numero          rang du Morceau dans la Manche, à partir de 1
 * @param etapeId         identifiant attribué par le serveur, jamais l'identifiant Deezer
 * @param lienExtrait     lien signé, en phases EXTRAIT et PROPOSITION seulement
 * @param lecture         état de lecture, en phases EXTRAIT et PROPOSITION seulement
 * @param main            Joueur qui a la main, en phase PROPOSITION seulement
 * @param buzzAcceptes    nombre de Buzz qui ont donné la main sur ce Morceau
 * @param bloques         Joueurs bloqués jusqu'au Morceau suivant
 * @param ontPropose      Joueurs dont une Proposition de titre a déjà été jugée sur ce Morceau
 * @param partiesTrouvees parties trouvées, dans l'ordre
 * @param attente         délai avant le Morceau suivant en Pilotage Automatique, pendant la Révélation
 * @param propositions    Propositions jugées sur ce Morceau, dans l'ordre, pour l'arbitrage ; vide dans un état
 *                        enregistré avant #294
 * @param arbitrage       dernier verdict renversé par l'Animateur sur ce Morceau, nul sinon
 */
public record MorceauEnCours(int numero, UUID etapeId, PhaseBlindTest phase, URI lienExtrait, LectureExtrait lecture,
		MainBlindTest main, int buzzAcceptes, List<UUID> bloques, List<UUID> ontPropose,
		List<PartieTrouvee> partiesTrouvees, Delai attente, List<PropositionJugee> propositions,
		ArbitrageMorceau arbitrage) {

	public MorceauEnCours {
		Objects.requireNonNull(etapeId, "etapeId");
		Objects.requireNonNull(phase, "phase");
		bloques = List.copyOf(bloques);
		ontPropose = List.copyOf(ontPropose);
		partiesTrouvees = List.copyOf(partiesTrouvees);
		List<PartieTrouvee> trouvees = partiesTrouvees;
		propositions = propositions == null ? List.of()
				: propositions.stream().map(proposition -> proposition.avecArtisteRetrouve(trouvees)).toList();
	}

	static MorceauEnCours enPreparation(int numero, UUID etapeId) {
		return new MorceauEnCours(numero, etapeId, PhaseBlindTest.PREPARATION, null, null, null, 0,
				List.of(), List.of(), List.of(), null, List.of(), null);
	}

	/** Parties que le prochain Joueur doit encore trouver : le titre, et l'artiste tant qu'un artiste reste. */
	public Set<PartieDuMorceau> partiesDemandees(List<String> artistes) {
		Set<PartieDuMorceau> demandees = EnumSet.allOf(PartieDuMorceau.class);
		if (partiesTrouvees.stream().anyMatch(trouvee -> trouvee.partie() == PartieDuMorceau.TITRE)) {
			demandees.remove(PartieDuMorceau.TITRE);
		}
		if (artistesRestants(artistes).isEmpty()) {
			demandees.remove(PartieDuMorceau.ARTISTE);
		}
		return demandees;
	}

	/**
	 * Artistes du Morceau que personne n'a encore trouvés, dans l'ordre du Morceau (#327). Aucun ne reste quand les
	 * points d'artiste sont tous attribués : les parts ne les atteignent qu'avec tous les artistes, et une partie
	 * Artiste trouvée avant #327 les avait déjà tous donnés, invité d'un duo compris. Un Morceau ne dépasse donc jamais
	 * 100 points.
	 */
	public List<String> artistesRestants(List<String> artistes) {
		Set<String> trouves = new HashSet<>();
		int points = 0;
		for (PartieTrouvee trouvee : partiesTrouvees) {
			if (trouvee.partie() == PartieDuMorceau.ARTISTE) {
				trouves.add(trouvee.valeur());
				points += trouvee.points();
			}
		}
		if (points >= PartieDuMorceau.ARTISTE.points()) {
			return List.of();
		}
		return artistes.stream().filter(artiste -> !trouves.contains(artiste)).toList();
	}

	/** Un artiste au moins a été trouvé : le nombre d'artistes restants peut alors s'annoncer (ADR 0009, point 10). */
	public boolean unArtisteTrouve() {
		return partiesTrouvees.stream().anyMatch(trouvee -> trouvee.partie() == PartieDuMorceau.ARTISTE);
	}

	Optional<PropositionJugee> proposition(UUID propositionId) {
		return propositions.stream().filter(proposition -> proposition.propositionId().equals(propositionId))
				.findFirst();
	}

	MorceauEnCours ouvert(URI lien, LectureExtrait premiereLecture) {
		return new MorceauEnCours(numero, etapeId, PhaseBlindTest.EXTRAIT, Objects.requireNonNull(lien),
				premiereLecture, null, buzzAcceptes, bloques, ontPropose, partiesTrouvees, null, propositions,
				arbitrage);
	}

	MorceauEnCours mainDonnee(MainBlindTest nouvelleMain, LectureExtrait lectureEnPause) {
		return new MorceauEnCours(numero, etapeId, PhaseBlindTest.PROPOSITION, lienExtrait, lectureEnPause,
				nouvelleMain, buzzAcceptes + 1, bloques, ontPropose, partiesTrouvees, null, propositions, arbitrage);
	}

	MorceauEnCours avecMain(MainBlindTest nouvelleMain) {
		return new MorceauEnCours(numero, etapeId, phase, lienExtrait, lecture, nouvelleMain, buzzAcceptes, bloques,
				ontPropose, partiesTrouvees, attente, propositions, arbitrage);
	}

	/** Le Joueur qui avait la main a été jugé ; l'appelant enchaîne aussitôt sur la reprise ou la Révélation. */
	MorceauEnCours juge(PropositionJugee proposition, List<PartieTrouvee> trouvees) {
		List<UUID> nouveauxBloques = new ArrayList<>(bloques);
		if (proposition.aUnChampFaux()) {
			nouveauxBloques.add(proposition.joueurId());
		}
		List<UUID> nouveauxProposants = new ArrayList<>(ontPropose);
		nouveauxProposants.add(proposition.joueurId());
		List<PartieTrouvee> toutesTrouvees = new ArrayList<>(partiesTrouvees);
		toutesTrouvees.addAll(trouvees);
		List<PropositionJugee> toutes = new ArrayList<>(propositions);
		toutes.add(proposition);
		return new MorceauEnCours(numero, etapeId, phase, lienExtrait, lecture, null, buzzAcceptes, nouveauxBloques,
				nouveauxProposants, toutesTrouvees, attente, toutes, arbitrage);
	}

	/**
	 * Verdict renversé par l'Animateur : la Proposition, la partie trouvée ou retirée et le blocage du Joueur suivent
	 * le nouveau verdict. L'appelant décide ensuite de la Révélation.
	 */
	MorceauEnCours arbitre(PropositionJugee modifiee, List<PartieTrouvee> trouvees, ArbitrageMorceau annonce) {
		List<PropositionJugee> toutes = propositions.stream()
				.map(proposition -> proposition.propositionId().equals(modifiee.propositionId()) ? modifiee
						: proposition)
				.toList();
		List<UUID> nouveauxBloques = new ArrayList<>(bloques);
		nouveauxBloques.remove(modifiee.joueurId());
		if (modifiee.aUnChampFaux()) {
			nouveauxBloques.add(modifiee.joueurId());
		}
		return new MorceauEnCours(numero, etapeId, phase, lienExtrait, lecture, main, buzzAcceptes, nouveauxBloques,
				ontPropose, trouvees, attente, toutes, annonce);
	}

	MorceauEnCours repris(LectureExtrait reprise) {
		return new MorceauEnCours(numero, etapeId, PhaseBlindTest.EXTRAIT, lienExtrait, reprise, null, buzzAcceptes,
				bloques, ontPropose, partiesTrouvees, null, propositions, arbitrage);
	}

	MorceauEnCours revele(Delai avantSuivant) {
		return new MorceauEnCours(numero, etapeId, PhaseBlindTest.REVELATION, null, null, null, buzzAcceptes, bloques,
				ontPropose, partiesTrouvees, avantSuivant, propositions, arbitrage);
	}

	/** Pause de la Manche : l'extrait, la saisie et l'attente du Morceau suivant s'arrêtent. */
	MorceauEnCours geleA(Instant maintenant) {
		return new MorceauEnCours(numero, etapeId, phase, lienExtrait,
				lecture == null ? null : lecture.geleeA(maintenant),
				main == null ? null : main.avecSaisie(main.saisie().geleA(maintenant)),
				buzzAcceptes, bloques, ontPropose, partiesTrouvees,
				attente == null ? null : attente.geleA(maintenant), propositions, arbitrage);
	}

	/** Reprise de la Manche : pendant une saisie, l'extrait reste en pause jusqu'au jugement. */
	MorceauEnCours relanceA(Instant maintenant) {
		LectureExtrait relancee = phase == PhaseBlindTest.EXTRAIT ? lecture.lanceeA(maintenant) : lecture;
		return new MorceauEnCours(numero, etapeId, phase, lienExtrait, relancee,
				main == null ? null : main.avecSaisie(main.saisie().relanceA(maintenant)),
				buzzAcceptes, bloques, ontPropose, partiesTrouvees,
				attente == null ? null : attente.relanceA(maintenant), propositions, arbitrage);
	}

}
