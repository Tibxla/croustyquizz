package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Sélection composée par l'Animateur (#295) : le serveur redemande chaque Morceau au catalogue. */
class CompositionDeSelectionTest {

	private static final Morceau ONE_MORE_TIME = new Morceau(3135553, "One More Time", "Daft Punk", null);
	private static final Morceau GET_LUCKY = new Morceau(67238735, "Get Lucky (feat. Pharrell Williams)", "Daft Punk",
			null);
	private static final Morceau GET_LUCKY_RADIO = new Morceau(66609426, "Get Lucky (Radio Edit)", "Daft Punk", null);
	private static final Morceau HALO = new Morceau(3135556, "Halo", "Beyoncé", null);

	private final FauxCatalogueMusical catalogue = new FauxCatalogueMusical()
			.avecMorceaux(ONE_MORE_TIME, GET_LUCKY, GET_LUCKY_RADIO, HALO);
	private final CompositionDeSelection composition = new CompositionDeSelection(catalogue);

	@Test
	void garde_l_ordre_compose_par_l_animateur() {
		assertThat(composition.composer(List.of(3135556L, 3135553L, 67238735L), List.of()))
				.containsExactly(HALO, ONE_MORE_TIME, GET_LUCKY);
	}

	@Test
	void une_selection_vide_est_permise() {
		assertThat(composition.composer(List.of(), List.of(HALO))).isEmpty();
	}

	@Test
	void ne_redemande_pas_un_morceau_deja_dans_la_selection() {
		catalogue.compterLesConsultations();
		composition.composer(List.of(3135556L, 3135553L), List.of(HALO));
		assertThat(catalogue.consultations()).containsExactly(3135553L);
	}

	@Test
	void refuse_un_morceau_que_le_catalogue_ne_connait_pas() {
		assertThatThrownBy(() -> composition.composer(List.of(3135556L, 42L), List.of()))
				.isInstanceOf(SelectionInvalide.class)
				.hasMessage("Le Morceau 42 n’existe pas dans le catalogue ou n’a pas d’extrait : retire-le.");
	}

	@Test
	void refuse_un_morceau_sans_extrait() {
		catalogue.sansExtrait(3135556L);
		assertThatThrownBy(() -> composition.composer(List.of(3135556L), List.of()))
				.isInstanceOf(SelectionInvalide.class)
				.hasMessageStartingWith("Le Morceau 3135556 n’existe pas");
	}

	@Test
	void refuse_deux_morceaux_que_la_correction_ne_distingue_pas() {
		assertThatThrownBy(() -> composition.composer(List.of(67238735L, 3135553L, 66609426L), List.of()))
				.isInstanceOf(SelectionInvalide.class)
				.hasMessage("« Get Lucky (Radio Edit) » de Daft Punk se confond avec « Get Lucky (feat. Pharrell "
						+ "Williams) » : garde l’un des deux.");
	}

	@Test
	void deux_versions_au_meme_titre_sont_nommees_comme_un_titre_deja_choisi() {
		Morceau autreVersion = new Morceau(68442505, "Get Lucky (feat. Pharrell Williams)", "Daft Punk", null);
		catalogue.avecMorceaux(autreVersion);

		assertThatThrownBy(() -> composition.composer(List.of(67238735L, 68442505L), List.of()))
				.isInstanceOf(SelectionInvalide.class)
				.hasMessage("« Get Lucky (feat. Pharrell Williams) » de Daft Punk est déjà dans la Sélection, dans une "
						+ "autre version : garde l’une des deux.");
	}

	@Test
	void refuse_un_identifiant_repete() {
		assertThatThrownBy(() -> composition.composer(List.of(3135553L, 3135553L), List.of()))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void refuse_plus_de_cinquante_morceaux() {
		List<Long> trop = java.util.stream.LongStream.rangeClosed(1, 51).boxed().toList();
		assertThatThrownBy(() -> composition.composer(trop, List.of())).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void nettoie_la_recherche_comme_celle_des_chansons() {
		assertThat(CompositionDeSelection.nettoyerRecherche("  daft   punk ")).isEqualTo(Optional.of("daft punk"));
		assertThat(CompositionDeSelection.nettoyerRecherche("Beyoncé")).isEqualTo(Optional.of("Beyoncé"));
		assertThat(CompositionDeSelection.nettoyerRecherche("   ")).isEmpty();
		assertThat(CompositionDeSelection.nettoyerRecherche("?!")).isEmpty();
		assertThat(CompositionDeSelection.nettoyerRecherche("a".repeat(121))).isEmpty();
	}

}
