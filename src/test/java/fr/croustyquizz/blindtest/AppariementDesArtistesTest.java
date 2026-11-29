package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;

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

}
