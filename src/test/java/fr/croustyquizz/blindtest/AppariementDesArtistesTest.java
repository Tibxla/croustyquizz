package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Appariement des champs Artiste aux artistes attendus (#327) : indépendant de l'ordre des champs. */
class AppariementDesArtistesTest {

	private final AppariementDesArtistes appariement = new AppariementDesArtistes(new CorrecteurTolerant());

	@Test
	void deuxSaisiesEquivalentesNeCreditentQuUnArtiste() {
		assertThat(appariement.apparier(List.of("Toxic", "Toxic"), List.of("Tonic", "Toxic"))).containsExactly("Toxic");
		assertThat(appariement.apparier(List.of("toxic", "TOXIC!"), List.of("Tonic", "Toxic"))).containsExactly("Toxic");
	}

	@Test
	void leResultatNeDependPasDeLOrdreDesChamps() {
		assertThat(appariement.apparier(List.of("Toxic", "Tonix"), List.of("Tonic", "Toxic")))
				.containsExactlyInAnyOrder("Tonic", "Toxic");
		assertThat(appariement.apparier(List.of("Tonix", "Toxic"), List.of("Tonic", "Toxic")))
				.containsExactlyInAnyOrder("Tonic", "Toxic");
		assertThat(appariement.apparier(List.of("Toxic", "Tonix"), List.of("Toxic", "Tonic")))
				.containsExactlyInAnyOrder("Tonic", "Toxic");
	}

	@Test
	void desSaisiesEquivalentesMettentEnCommunLeursCorrespondances() {
		// « The Tonic » et « Tonic » partagent la forme « tonic », mais seule la première est proche de « Theronic » :
		// le groupe peut trouver l'un ou l'autre, quel que soit le champ écrit en premier.
		List<String> attendus = List.of("Tonic", "Theronic");
		List<String> saisies = List.of("The Tonic", "Tonic", "Tonik");
		for (List<String> ordre : permutations(saisies)) {
			assertThat(appariement.apparier(ordre, attendus)).as(ordre.toString())
					.containsExactlyInAnyOrder("Tonic", "Theronic");
		}
	}

	@Test
	void uneFormeExacteGardeSonArtisteFaceAUneFauteDeFrappe() {
		// « Toxic » est juste pour les deux, mais exact pour Toxic : seul Toxic est crédité.
		assertThat(appariement.apparier(List.of("Toxic"), List.of("Tonic", "Toxic"))).containsExactly("Toxic");
	}

	@Test
	void lesChampsVidesEtFauxNeCreditentRien() {
		assertThat(appariement.apparier(List.of("", "  ", "Beyonce"), List.of("Daft Punk", "Pharrell Williams")))
				.isEmpty();
		assertThat(appariement.apparier(List.of("pharrell williams", "daft punk"), List.of("Daft Punk", "Pharrell Williams")))
				.containsExactly("Pharrell Williams", "Daft Punk");
	}

	private static List<List<String>> permutations(List<String> elements) {
		if (elements.isEmpty()) {
			return List.of(List.of());
		}
		List<List<String>> toutes = new ArrayList<>();
		for (int i = 0; i < elements.size(); i++) {
			List<String> reste = new ArrayList<>(elements);
			String premier = reste.remove(i);
			for (List<String> suite : permutations(reste)) {
				List<String> ordre = new ArrayList<>();
				ordre.add(premier);
				ordre.addAll(suite);
				toutes.add(ordre);
			}
		}
		return toutes;
	}

}
