package fr.croustyquizz.blindtest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Apparie les champs Artiste d'une Proposition aux artistes encore à trouver (#327). Les champs sont
 * interchangeables : le nombre d'artistes crédités ne dépend pas de leur ordre. Les saisies équivalentes (reliées par
 * une forme exacte en commun) forment un seul groupe, qui trouve au plus un artiste parmi ceux que trouve l'une de ses
 * saisies. Puis l'appariement crédite le plus d'artistes possible, en privilégiant les formes exactes : avec « Tonic »
 * et « Toxic » attendus, « Toxic, Toxic » ne crédite que Toxic, et « Toxic, Tonix » crédite les deux dans n'importe
 * quel ordre.
 */
final class AppariementDesArtistes {

	private final CorrecteurTolerant correcteur;

	AppariementDesArtistes(CorrecteurTolerant correcteur) {
		this.correcteur = correcteur;
	}

	/** Artistes crédités, dans l'ordre des groupes de saisies qui les ont trouvés. */
	List<String> apparier(List<String> saisies, List<String> attendus) {
		List<List<String>> groupes = groupes(saisies);
		int champs = groupes.size();
		boolean[][] juste = new boolean[champs][attendus.size()];
		boolean[][] exact = new boolean[champs][attendus.size()];
		for (int i = 0; i < champs; i++) {
			for (String saisie : groupes.get(i)) {
				Set<String> formes = CorrecteurTolerant.formesExactes(saisie);
				for (int j = 0; j < attendus.size(); j++) {
					boolean trouve = correcteur.estJuste(saisie, attendus.get(j));
					juste[i][j] |= trouve;
					exact[i][j] |= trouve
							&& !Collections.disjoint(formes, CorrecteurTolerant.formesExactes(attendus.get(j)));
				}
			}
		}
		int[] champDeLArtiste = new int[attendus.size()];
		Arrays.fill(champDeLArtiste, -1);
		// D'abord les formes exactes, puis les fautes de frappe : un chemin augmentant ne fait jamais perdre un artiste
		// déjà crédité, il ne peut que le confier à un autre groupe.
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

	/**
	 * Champs non vides regroupés par équivalence : deux saisies qui partagent une forme exacte sont dans le même groupe,
	 * de proche en proche. Les groupes ne dépendent pas de l'ordre des champs, seul leur rang en dépend.
	 */
	private static List<List<String>> groupes(List<String> saisies) {
		List<String> remplies = saisies.stream().filter(saisie -> saisie != null && !saisie.isBlank()).toList();
		int[] parent = new int[remplies.size()];
		Map<String, Integer> premiereAvecForme = new LinkedHashMap<>();
		for (int i = 0; i < remplies.size(); i++) {
			parent[i] = i;
			for (String forme : CorrecteurTolerant.formesExactes(remplies.get(i))) {
				Integer deja = premiereAvecForme.putIfAbsent(forme, i);
				if (deja != null) {
					parent[racine(parent, i)] = racine(parent, deja);
				}
			}
		}
		Map<Integer, List<String>> parRacine = new LinkedHashMap<>();
		for (int i = 0; i < remplies.size(); i++) {
			parRacine.computeIfAbsent(racine(parent, i), cle -> new ArrayList<>()).add(remplies.get(i));
		}
		return List.copyOf(parRacine.values());
	}

	private static int racine(int[] parent, int element) {
		int courant = element;
		while (parent[courant] != courant) {
			courant = parent[courant];
		}
		return courant;
	}

	private static boolean estApparie(int champ, int... champDeLArtiste) {
		return Arrays.stream(champDeLArtiste).anyMatch(occupe -> occupe == champ);
	}

	/** Chemin augmentant de Kuhn depuis ce groupe. */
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
