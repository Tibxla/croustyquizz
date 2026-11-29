package fr.croustyquizz.blindtest;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.List;
import java.util.Objects;

/**
 * Contenu d'une Proposition de titre : un champ Titre et un champ par artiste encore à trouver (ADR 0009, point 6,
 * #327). Un champ absent vaut vide, et un champ demandé vide est faux.
 *
 * @param artistes champs Artiste, interchangeables ; un brouillon enregistré avant #327 portait un seul « artiste »
 */
public record BrouillonProposition(String titre,
		@JsonAlias("artiste") @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY) List<String> artistes) {

	public static final BrouillonProposition VIDE = new BrouillonProposition("", List.of());

	public BrouillonProposition {
		titre = Objects.requireNonNullElse(titre, "");
		artistes = artistes == null ? List.of()
				: artistes.stream().map(champ -> Objects.requireNonNullElse(champ, "")).toList();
	}

	/**
	 * Les champs Artiste au-delà de {@code champs} sont ignorés. Sans champ Artiste demandé, il en reste un vide : le
	 * contrat montre toujours au moins un champ dans {@code monBrouillon}.
	 */
	BrouillonProposition limiteeA(int champs) {
		if (champs <= 0) {
			return new BrouillonProposition(titre, List.of(""));
		}
		return artistes.size() <= champs ? this : new BrouillonProposition(titre, artistes.subList(0, champs));
	}

	/** Proposition à un seul champ Artiste. */
	public BrouillonProposition(String titre, String artiste) {
		this(titre, List.of(Objects.requireNonNullElse(artiste, "")));
	}

}
