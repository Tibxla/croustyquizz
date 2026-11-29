package fr.croustyquizz.blindtest;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Champs Artiste d'une Proposition jugée (contrat : ArtistesJuges, #327) : le texte saisi, et les artistes attendus
 * crédités à ce Joueur, par la correction ou par l'Animateur.
 *
 * @param saisies  texte tapé dans chaque champ Artiste
 * @param demandes vrai si au moins un artiste restait à trouver pour ce formulaire
 * @param trouves  artistes attendus crédités à ce Joueur, avec leur part des points
 */
public record ArtistesJuges(List<String> saisies, boolean demandes, List<ArtisteCredite> trouves) {

	public ArtistesJuges {
		saisies = List.copyOf(saisies);
		trouves = List.copyOf(trouves);
		if (!demandes && !trouves.isEmpty()) {
			throw new IllegalArgumentException("Aucun artiste ne se trouve dans un formulaire qui n'en demandait pas.");
		}
	}

	/** Artiste attendu crédité à une Proposition. */
	public record ArtisteCredite(String artiste, int points, boolean arbitre) {

		public ArtisteCredite {
			Objects.requireNonNull(artiste, "artiste");
		}

	}

	/** Verdict de la partie Artiste : juste dès qu'un artiste est crédité (ADR 0009, point 9). */
	public VerdictChamp verdict() {
		if (!demandes) {
			return VerdictChamp.NON_DEMANDE;
		}
		return trouves.isEmpty() ? VerdictChamp.FAUX : VerdictChamp.JUSTE;
	}

	int points() {
		return trouves.stream().mapToInt(ArtisteCredite::points).sum();
	}

	boolean estVide() {
		return saisies.stream().allMatch(String::isBlank);
	}

	Optional<ArtisteCredite> credit(String artiste) {
		return trouves.stream().filter(trouve -> trouve.artiste().equals(artiste)).findFirst();
	}

	ArtistesJuges avec(ArtisteCredite credit) {
		List<ArtisteCredite> tous = new ArrayList<>(trouves);
		tous.add(credit);
		return new ArtistesJuges(saisies, demandes, tous);
	}

	ArtistesJuges sans(String artiste) {
		return new ArtistesJuges(saisies, demandes,
				trouves.stream().filter(trouve -> !trouve.artiste().equals(artiste)).toList());
	}

}
