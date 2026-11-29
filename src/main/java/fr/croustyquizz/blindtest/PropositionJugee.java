package fr.croustyquizz.blindtest;

import fr.croustyquizz.manche.AttributionDePoints;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Proposition de titre jugée sur le Morceau courant, conservée pour l'arbitrage de l'Animateur (ADR 0009, point 15).
 * Ses points se déduisent du titre juste et des artistes crédités : un arbitrage les recalcule sans autre état.
 *
 * @param propositionId identifiant attribué par le serveur, visé par l'arbitrage
 * @param tempsBuzzMs   temps d'extrait joué au Buzz qui a donné la main, compté au départage
 * @param artistes      champs Artiste et artistes crédités (#327)
 */
public record PropositionJugee(UUID propositionId, UUID joueurId, String pseudo, long tempsBuzzMs, ChampJuge titre,
		ArtistesJuges artistes) {

	public PropositionJugee {
		Objects.requireNonNull(propositionId, "propositionId");
		Objects.requireNonNull(joueurId, "joueurId");
		Objects.requireNonNull(pseudo, "pseudo");
		Objects.requireNonNull(titre, "titre");
		Objects.requireNonNull(artistes, "artistes");
	}

	PropositionJugee avecTitre(ChampJuge champ) {
		return new PropositionJugee(propositionId, joueurId, pseudo, tempsBuzzMs, champ, artistes);
	}

	PropositionJugee avecArtistes(ArtistesJuges juges) {
		return new PropositionJugee(propositionId, joueurId, pseudo, tempsBuzzMs, titre, juges);
	}

	/** Un titre demandé faux ou vide, ou aucun artiste trouvé, bloque le Joueur jusqu'au Morceau suivant. */
	boolean aUnChampFaux() {
		return titre.verdict() == VerdictChamp.FAUX || artistes.verdict() == VerdictChamp.FAUX;
	}

	int points() {
		return (titre.verdict() == VerdictChamp.JUSTE ? PartieDuMorceau.TITRE.points() : 0) + artistes.points();
	}

	/** Une seule attribution par Proposition, qui compte une bonne réponse au départage dès qu'une partie est juste. */
	Optional<AttributionDePoints> attribution() {
		int points = points();
		if (points == 0) {
			return Optional.empty();
		}
		boolean titreJuste = titre.verdict() == VerdictChamp.JUSTE;
		int nombre = artistes.trouves().size();
		String trouves = nombre <= 1 ? "artiste" : nombre + " artistes";
		String motif;
		if (titreJuste && nombre > 0) {
			motif = "Titre et " + trouves + " trouvés";
		} else if (titreJuste) {
			motif = "Titre trouvé";
		} else {
			motif = nombre <= 1 ? "Artiste trouvé" : nombre + " artistes trouvés";
		}
		return Optional.of(new AttributionDePoints(joueurId, points, motif, true, tempsBuzzMs));
	}

}
