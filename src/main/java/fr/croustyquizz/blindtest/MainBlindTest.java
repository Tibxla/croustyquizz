package fr.croustyquizz.blindtest;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Main donnée par un Buzz : le Joueur saisit sa Proposition de titre pendant {@code saisie}.
 *
 * @param tempsBuzzMs     temps d'extrait joué au moment du Buzz, hors pauses, compté au départage (ADR 0009, point 12)
 * @param brouillon       dernier brouillon retenu, montré à son seul auteur et jugé à l'échéance
 * @param numeroBrouillon numéro d'envoi du brouillon retenu, 0 avant le premier
 * @param demandees       parties que demandait le formulaire au Buzz ; nul dans un état enregistré avant #294
 * @param artistesDemandes artistes encore à trouver au Buzz, un champ Artiste chacun ; nul dans un état enregistré
 *                         avant #327, où tous les artistes restants comptent
 */
public record MainBlindTest(UUID joueurId, String pseudo, Delai saisie, long tempsBuzzMs,
		BrouillonProposition brouillon, long numeroBrouillon, Set<PartieDuMorceau> demandees,
		List<String> artistesDemandes) {

	/** Au plus 10 champs Artiste, comme dans le contrat : un Morceau à onze artistes n'en donne pas plus. */
	static final int CHAMPS_ARTISTE_MAX = 10;

	/**
	 * Formulaire de cette main, celui que la Manette affiche et que le jugement suit : les parties demandées au Buzz
	 * encore à trouver, et les artistes demandés au Buzz encore à trouver. La partie Artiste n'est demandée que s'il en
	 * reste un ; sinon elle n'est ni jugée, ni affichée.
	 */
	record Formulaire(Set<PartieDuMorceau> parties, List<String> artistes) {

		boolean demandeArtiste() {
			return parties.contains(PartieDuMorceau.ARTISTE);
		}

		int champsArtiste() {
			return demandeArtiste() ? Math.min(artistes.size(), CHAMPS_ARTISTE_MAX) : 0;
		}

	}

	public MainBlindTest {
		Objects.requireNonNull(joueurId, "joueurId");
		Objects.requireNonNull(pseudo, "pseudo");
		Objects.requireNonNull(saisie, "saisie");
		Objects.requireNonNull(brouillon, "brouillon");
		if (numeroBrouillon < 0) {
			throw new IllegalArgumentException("Le numéro d'un brouillon n'est jamais négatif.");
		}
		if (demandees != null) {
			demandees = Set.copyOf(demandees);
		}
		if (artistesDemandes != null) {
			artistesDemandes = List.copyOf(artistesDemandes);
		}
	}

	static MainBlindTest donnee(UUID joueurId, String pseudo, Delai saisie, long tempsBuzzMs,
			Set<PartieDuMorceau> demandees, List<String> artistesDemandes) {
		return new MainBlindTest(joueurId, pseudo, saisie, tempsBuzzMs, BrouillonProposition.VIDE, 0,
				Objects.requireNonNull(demandees, "demandees"), Objects.requireNonNull(artistesDemandes, "artistesDemandes"));
	}

	/**
	 * Artistes jugés sur cette Proposition : ceux que son formulaire demandait et qui restent à trouver. Un artiste
	 * accordé entre-temps ne l'est plus, un artiste rouvert par un arbitrage pendant la saisie ne l'est pas.
	 */
	List<String> artistesParmi(List<String> encoreDemandes) {
		return artistesDemandes == null ? encoreDemandes
				: encoreDemandes.stream().filter(artistesDemandes::contains).toList();
	}

	/**
	 * Parties jugées sur cette Proposition : celles que son formulaire demandait et qui restent à trouver. Une partie
	 * rouverte par un arbitrage pendant la saisie n'est pas jugée ; une partie accordée entre-temps ne l'est plus.
	 */
	Set<PartieDuMorceau> demandeesParmi(Set<PartieDuMorceau> encoreDemandees) {
		Set<PartieDuMorceau> jugees = EnumSet.noneOf(PartieDuMorceau.class);
		jugees.addAll(encoreDemandees);
		if (demandees != null) {
			jugees.retainAll(demandees);
		}
		return jugees;
	}

	Formulaire formulaire(Set<PartieDuMorceau> encoreDemandees, List<String> artistesRestants) {
		List<String> artistes = artistesParmi(artistesRestants);
		Set<PartieDuMorceau> parties = demandeesParmi(encoreDemandees);
		if (artistes.isEmpty()) {
			parties.remove(PartieDuMorceau.ARTISTE);
		}
		return new Formulaire(parties, artistes);
	}

	/**
	 * Champs Artiste donnés au Buzz, que ni un dépôt ni une validation ne dépassent : un Joueur ne fait pas juger plus de
	 * noms que son formulaire n'en montrait. Un état d'avant #327 n'en donnait qu'un.
	 */
	int champsAuBuzz() {
		return artistesDemandes == null ? 1 : Math.min(artistesDemandes.size(), CHAMPS_ARTISTE_MAX);
	}

	BrouillonProposition borne(BrouillonProposition proposition) {
		return proposition.limiteeA(champsAuBuzz());
	}

	/** Un brouillon plus ancien que le brouillon retenu ne le remplace pas : un rejeu en retard est ignoré. */
	boolean retiendrait(long numero) {
		return numero > numeroBrouillon;
	}

	MainBlindTest avecBrouillon(long numero, BrouillonProposition nouveau) {
		return new MainBlindTest(joueurId, pseudo, saisie, tempsBuzzMs, nouveau, numero, demandees, artistesDemandes);
	}

	MainBlindTest avecSaisie(Delai delai) {
		return new MainBlindTest(joueurId, pseudo, delai, tempsBuzzMs, brouillon, numeroBrouillon, demandees,
				artistesDemandes);
	}

	/** L'échéance est atteinte : la saisie court et il ne reste plus rien, même si le rappel n'est pas encore passé. */
	boolean echueA(Instant maintenant) {
		return !saisie.estGele() && saisie.restantA(maintenant).isZero();
	}

}
