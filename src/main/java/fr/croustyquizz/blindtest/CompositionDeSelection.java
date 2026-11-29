package fr.croustyquizz.blindtest;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Sélection composée par l'Animateur depuis le catalogue (ADR 0009, point 1, #295). Le serveur ne croit pas la Console :
 * il redemande au catalogue chaque Morceau qu'il ne connaît pas encore. Appelle le catalogue : hors du verrou de la Soirée.
 */
public final class CompositionDeSelection {

	/** Au plus 20 résultats de recherche montrés à l'Animateur. */
	public static final int RESULTATS_MAX = 20;
	/** Longueur maximale d'une recherche, en points de code, comme celle des Chansons. */
	static final int RECHERCHE_MAX = 120;
	private static final Pattern BLANCS = Pattern.compile("[\\p{Z}\\s]+");
	private static final Pattern LETTRE_OU_CHIFFRE = Pattern.compile("[\\p{L}\\p{N}]");

	private final CatalogueMusical catalogue;

	public CompositionDeSelection(CatalogueMusical catalogue) {
		this.catalogue = Objects.requireNonNull(catalogue, "catalogue");
	}

	/**
	 * Rend les Morceaux dans l'ordre demandé. {@code connus} est la Sélection précédente : ses Morceaux ne sont pas
	 * redemandés. Lève {@link SelectionInvalide} pour un Morceau inconnu ou sans extrait, ou deux Morceaux que la
	 * correction ne distingue pas ; {@link IllegalArgumentException} pour une demande hors contrat.
	 */
	public List<Morceau> composer(List<Long> idsDeezer, List<Morceau> connus) {
		if (idsDeezer.size() > ReglagesBlindTest.NOMBRE_MAX_MORCEAUX || Set.copyOf(idsDeezer).size() != idsDeezer.size()) {
			throw new IllegalArgumentException("Une Sélection compte au plus 50 Morceaux distincts.");
		}
		Map<Long, Morceau> parId = connus.stream()
				.collect(Collectors.toMap(Morceau::idDeezer, Function.identity(), (premier, second) -> premier));
		List<Morceau> selection = new ArrayList<>();
		for (long idDeezer : idsDeezer) {
			Morceau morceau = parId.get(idDeezer);
			if (morceau == null) {
				morceau = catalogue.morceau(idDeezer).orElseThrow(() -> new SelectionInvalide("Le Morceau " + idDeezer
						+ " n’existe pas dans le catalogue ou n’a pas d’extrait : retire-le."));
			}
			selection.add(morceau);
		}
		refuserLesDoublons(selection);
		return List.copyOf(selection);
	}

	/** Le premier Morceau qui se confond avec un précédent est nommé, avec celui qu'il rappelle. */
	private static void refuserLesDoublons(List<Morceau> selection) {
		Map<String, Morceau> parForme = new HashMap<>();
		for (Morceau morceau : selection) {
			Set<Morceau> rappeles = new HashSet<>();
			for (String forme : TirageDeMorceaux.formes(morceau)) {
				Morceau precedent = parForme.putIfAbsent(forme, morceau);
				if (precedent != null && !precedent.equals(morceau)) {
					rappeles.add(precedent);
				}
			}
			rappeles.stream().findFirst().ifPresent(precedent -> {
				// Deux versions au même titre : nommer le titre deux fois ne dirait pas ce qui cloche.
				if (precedent.titre().equalsIgnoreCase(morceau.titre())) {
					throw new SelectionInvalide("« " + morceau.titre() + " » de " + morceau.artiste()
							+ " est déjà dans la Sélection, dans une autre version : garde l’une des deux.");
				}
				throw new SelectionInvalide("« " + morceau.titre() + " » de " + morceau.artiste() + " se confond avec « "
						+ precedent.titre() + " » : garde l’un des deux.");
			});
		}
	}

	/**
	 * Recherche nettoyée comme celle des Chansons : NFC, blancs regroupés, extrémités retirées. Vide si elle ne compte
	 * aucune lettre ni aucun chiffre, ou plus de {@value #RECHERCHE_MAX} points de code.
	 */
	public static Optional<String> nettoyerRecherche(String saisie) {
		String nettoyee = BLANCS.matcher(Normalizer.normalize(saisie, Normalizer.Form.NFC)).replaceAll(" ").strip();
		if (!LETTRE_OU_CHIFFRE.matcher(nettoyee).find() || nettoyee.codePointCount(0, nettoyee.length()) > RECHERCHE_MAX) {
			return Optional.empty();
		}
		return Optional.of(nettoyee);
	}

}
