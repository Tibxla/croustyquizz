package fr.croustyquizz.blindtest;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import fr.croustyquizz.manche.AttributionDePoints;
import java.util.List;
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

	/**
	 * Artiste crédité dans un état enregistré avant #327, qui ne nommait pas l'artiste : {@link MorceauEnCours} le
	 * retrouve dans la partie trouvée par ce Joueur, avec ses points.
	 */
	static final String ARTISTE_A_RETROUVER = "\0artiste enregistré avant #327";

	/**
	 * Relit une Proposition enregistrée, y compris avant #327, quand elle portait un seul champ {@code artiste}
	 * (ChampJuge) : sa saisie devient l'unique champ Artiste, et un verdict juste crédite l'artiste à retrouver.
	 */
	@JsonCreator
	static PropositionJugee relue(@JsonProperty("propositionId") UUID propositionId,
			@JsonProperty("joueurId") UUID joueurId, @JsonProperty("pseudo") String pseudo,
			@JsonProperty("tempsBuzzMs") long tempsBuzzMs, @JsonProperty("titre") ChampJuge titre,
			@JsonProperty("artistes") ArtistesJuges artistes, @JsonProperty("artiste") ChampJuge artiste) {
		ArtistesJuges lus = artistes;
		if (lus == null && artiste != null) {
			List<ArtistesJuges.ArtisteCredite> trouves = artiste.verdict() == VerdictChamp.JUSTE
					? List.of(new ArtistesJuges.ArtisteCredite(ARTISTE_A_RETROUVER, PartieDuMorceau.ARTISTE.points(),
							artiste.arbitre()))
					: List.of();
			lus = new ArtistesJuges(List.of(artiste.saisie()), artiste.verdict() != VerdictChamp.NON_DEMANDE, trouves);
		}
		return new PropositionJugee(propositionId, joueurId, pseudo, tempsBuzzMs, titre, lus);
	}

	/**
	 * Nomme l'artiste crédité dans un état d'avant #327 : celui de la partie Artiste trouvée par ce Joueur, avec ses
	 * points. Sans partie trouvée, le crédit tombe, comme le verdict qui l'aurait retirée.
	 */
	PropositionJugee avecArtisteRetrouve(List<PartieTrouvee> trouvees) {
		var aRetrouver = artistes.credit(ARTISTE_A_RETROUVER);
		if (aRetrouver.isEmpty()) {
			return this;
		}
		ArtistesJuges sans = artistes.sans(ARTISTE_A_RETROUVER);
		return avecArtistes(trouvees.stream()
				.filter(trouvee -> trouvee.partie() == PartieDuMorceau.ARTISTE && trouvee.joueurId().equals(joueurId))
				.findFirst()
				.map(trouvee -> sans.avec(new ArtistesJuges.ArtisteCredite(trouvee.valeur(), trouvee.points(),
						aRetrouver.get().arbitre())))
				.orElse(sans));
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
