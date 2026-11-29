package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import fr.croustyquizz.manche.RefusDeCommande;

class SalleTest {

	private final Salle salle = new Salle(UUID.randomUUID(), "   Salle commune   ");

	@Test
	void renommerNettoieLeNomEtConserveLIdentifiant() {
		UUID id = salle.getId();
		assertThat(salle.getNom()).isEqualTo("Salle commune");
		salle.renommer("  Scène côté jardin  ");
		assertThat(salle.getNom()).isEqualTo("Scène côté jardin");
		assertThat(salle.getId()).isEqualTo(id);
	}

	@Test
	void unNomInvalideConserveLeNomPrecedent() {
		assertThatThrownBy(() -> salle.renommer(" "))
				.isInstanceOf(RefusDeCommande.class);
		assertThatThrownBy(() -> salle.renommer("é".repeat(121)))
				.isInstanceOf(RefusDeCommande.class);
		assertThat(salle.getNom()).isEqualTo("Salle commune");
	}

	@Test
	void unRetraitRefuseLaisseLaSalleActive() {
		assertThatThrownBy(() -> salle.retirer(true, 0, false))
				.isInstanceOfSatisfying(RefusDeCommande.class,
						erreur -> assertThat(erreur.refus().code()).isEqualTo("SALLE_OCCUPEE"));
		assertThatThrownBy(() -> salle.retirer(false, 0, true))
				.isInstanceOfSatisfying(RefusDeCommande.class,
						erreur -> assertThat(erreur.refus().code()).isEqualTo("DERNIERE_SALLE"));
		assertThat(salle.estRetiree()).isFalse();
	}

	@Test
	void retirerPreserveLeNomPourLesSoireesRattachees() {
		salle.retirer(false, 0, false);
		assertThat(salle.estRetiree()).isTrue();
		assertThat(salle.getNom()).isEqualTo("Salle commune");
	}
}
