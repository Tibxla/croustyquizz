package fr.croustyquizz.blindtest;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Morceau du catalogue Deezer, tel que le serveur le garde : jamais publié avant sa Révélation (ADR 0009).
 *
 * @param idDeezer identifiant Deezer, qui sert à redemander le lien d'extrait au moment de jouer
 * @param titre    titre court Deezer ({@code title_short}) : « Halo », pas « Halo (Remastered) »
 * @param artiste  nom de l'artiste principal
 * @param pochette image de l'album, ou {@code null}
 * @param artistes tous les artistes, l'artiste principal en premier, sans doublon ; lus à la préparation du Morceau
 *                 (ADR 0009, point 6, #326), l'artiste principal seul avant, ou dans un état enregistré avant #326
 */
public record Morceau(long idDeezer, String titre, String artiste, URI pochette, List<String> artistes) {

	public Morceau {
		Objects.requireNonNull(titre, "titre");
		Objects.requireNonNull(artiste, "artiste");
		if (titre.isBlank() || artiste.isBlank()) {
			throw new IllegalArgumentException("Un Morceau a un titre et un artiste.");
		}
		Set<String> uniques = new LinkedHashSet<>();
		uniques.add(artiste);
		if (artistes != null) {
			artistes.stream().filter(Objects::nonNull).map(String::strip).filter(nom -> !nom.isEmpty())
					.forEach(uniques::add);
		}
		artistes = List.copyOf(uniques);
	}

	public Morceau(long idDeezer, String titre, String artiste, URI pochette) {
		this(idDeezer, titre, artiste, pochette, null);
	}

	/** Le même Morceau, avec tous ses artistes lus à sa préparation. */
	public Morceau avecArtistes(List<String> tous) {
		return new Morceau(idDeezer, titre, artiste, pochette, tous);
	}

}
