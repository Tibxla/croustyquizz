package fr.croustyquizz.blindtest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Apparie les champs Artiste d'une Proposition aux artistes encore à trouver (#327). Les champs sont
 * interchangeables : le résultat ne dépend pas de leur ordre. Deux saisies équivalentes (une forme exacte en commun)
 * ne comptent qu'une fois, puis l'appariement crédite le plus d'artistes possible, en privilégiant les formes exactes :
 * avec « Tonic » et « Toxic » attendus, « Toxic, Toxic » ne crédite que Toxic, et « Toxic, Tonix » crédite les deux
 * dans n'importe quel ordre.
 */
final class AppariementDesArtistes {

	private final CorrecteurTolerant correcteur;

	AppariementDesArtistes(CorrecteurTolerant correcteur) {
		this.correcteur = correcteur;
	}

	/** Artistes crédités, dans l'ordre des champs qui les ont trouvés. */
	List<String> apparier(List<String> saisies, List<String> attendus) {
		List<String> distinctes = distinctes(saisies);
		int champs = distinctes.size();
		boolean[][] juste = new boolean[champs][attendus.size()];
		boolean[][] exact = new boolean[champs][attendus.size()];
		for (int i = 0; i < champs; i++) {
			Set<String> formes = CorrecteurTolerant.formesExactes(distinctes.get(i));
			for (int j = 0; j < attendus.size(); j++) {
				juste[i][j] = correcteur.estJuste(distinctes.get(i), attendus.get(j));
				exact[i][j] = juste[i][j]
						&& !Collections.disjoint(formes, CorrecteurTolerant.formesExactes(attendus.get(j)));
			}
		}
		int[] champDeLArtiste = new int[attendus.size()];
		Arrays.fill(champDeLArtiste, -1);
		// D'abord les formes exactes, puis les fautes de frappe : un chemin augmentant ne fait jamais perdre un artiste
		// déjà crédité, il ne peut que le confier à un autre champ.
		for (boolean[][] aretes : List.of(exact, juste)) {
			for (int i = 0; i < champs; i++) {
				if (!estApparie(i, champDeLArtiste)) {
					augmenter(i, aretes, champDeLArtiste, new boolean[attendus.size()]);
				}
			}
		}
		List<String> credites = new ArrayList<>();
		for (int i = 0; i < champs; i++) {
			for (int j = 0; j < attendus.size(); j++) {
				if (champDeLArtiste[j] == i) {
					credites.add(attendus.get(j));
				}
			}
		}
		return credites;
	}

	/** Champs non vides, sans ceux qui partagent une forme exacte avec un champ précédent. */
	private static List<String> distinctes(List<String> saisies) {
		List<String> gardees = new ArrayList<>();
		List<Set<String>> formesGardees = new ArrayList<>();
		for (String saisie : saisies) {
			if (saisie == null || saisie.isBlank()) {
				continue;
			}
			Set<String> formes = CorrecteurTolerant.formesExactes(saisie);
			if (formesGardees.stream().allMatch(gardee -> Collections.disjoint(gardee, formes))) {
				gardees.add(saisie);
				formesGardees.add(formes);
			}
		}
		return gardees;
	}

	private static boolean estApparie(int champ, int... champDeLArtiste) {
		return Arrays.stream(champDeLArtiste).anyMatch(occupe -> occupe == champ);
	}

	/** Chemin augmentant de Kuhn depuis ce champ. */
	private static boolean augmenter(int champ, boolean[][] aretes, int[] champDeLArtiste, boolean... vus) {
		for (int artiste = 0; artiste < champDeLArtiste.length; artiste++) {
			if (!aretes[champ][artiste] || vus[artiste]) {
				continue;
			}
			vus[artiste] = true;
			if (champDeLArtiste[artiste] < 0 || augmenter(champDeLArtiste[artiste], aretes, champDeLArtiste, vus)) {
				champDeLArtiste[artiste] = champ;
				return true;
			}
		}
		return false;
	}

}
