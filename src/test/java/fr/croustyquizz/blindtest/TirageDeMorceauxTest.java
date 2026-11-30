package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TirageDeMorceauxTest {

	private static final Morceau HALO = new Morceau(1, "Halo", "Beyoncé", null);
	private static final Morceau HALO_REMASTER = new Morceau(11, "Halo", "Beyoncé", null);
	private static final Morceau GET_LUCKY = new Morceau(2, "Get Lucky", "Daft Punk", null);
	private static final Morceau RESPECT = new Morceau(3, "Respect", "Aretha Franklin", null);
	private static final Morceau DANCING_QUEEN = new Morceau(4, "Dancing Queen", "ABBA", null);

	private final FauxCatalogueMusical catalogue = new FauxCatalogueMusical()
			.avecPlaylist(908_622_995L, HALO, GET_LUCKY, RESPECT, DANCING_QUEEN)
			.avecGenre(132, HALO, HALO_REMASTER, HALO, GET_LUCKY);

	@Test
	void tireLeNombreDemandeSansDoublonDansLaPlaylist() {
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue, new Random(7));

		List<Morceau> tires = tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 908_622_995L, 3));

		assertThat(tires).hasSize(3).doesNotHaveDuplicates()
				.allSatisfy(morceau -> assertThat(List.of(HALO, GET_LUCKY, RESPECT, DANCING_QUEEN)).contains(morceau));
	}

	@Test
	void leHasardChangeLOrdreEtLaSelection() {
		ReglagesBlindTest reglages = reglages(SourceDeMorceaux.Type.PLAYLIST, 908_622_995L, 4);

		List<Morceau> premier = new TirageDeMorceaux(catalogue, new Random(1)).tirer(reglages);
		List<Morceau> autre = new TirageDeMorceaux(catalogue, new Random(2)).tirer(reglages);

		assertThat(premier).containsExactlyInAnyOrderElementsOf(autre).isNotEqualTo(autre);
	}

	@Test
	void compteDeuxVersionsDuMemeTitreCommeUnDoublon() {
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue, new Random(3));

		List<Morceau> tires = tirage.tirer(reglages(SourceDeMorceaux.Type.GENRE, 132, 2));

		assertThat(tires).extracting(Morceau::titre).containsExactlyInAnyOrder("Halo", "Get Lucky");
		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.GENRE, 132, 3)))
				.isInstanceOf(SourceMusicaleInvalide.class)
				.hasMessage("Ce genre n’a que 2 Morceaux jouables pour 3 demandés : demandes-en moins ou choisis une autre source.");
	}

	@Test
	void unTitreAvecOuSansArticleEstUnDoublon() {
		FauxCatalogueMusical catalogue = new FauxCatalogueMusical().avecPlaylist(7,
				new Morceau(10, "The Cure", "Groupe fictif", null), new Morceau(11, "Cure", "Groupe fictif", null));
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue, new Random(7));

		assertThat(tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 7, 1))).hasSize(1);
		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 7, 2)))
				.isInstanceOf(SourceMusicaleInvalide.class);
	}

	/** #291 : deux versions d'un titre que seul l'allègement distingue sont un doublon. */
	@Test
	void deuxTitresDeMemeFormeAllegeeSontUnDoublon() {
		FauxCatalogueMusical catalogue = new FauxCatalogueMusical().avecPlaylist(7,
				new Morceau(30, "Get Lucky (feat. Pharrell Williams)", "Daft Punk", null),
				new Morceau(31, "Get Lucky (Radio Edit)", "Daft Punk", null));
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue, new Random(7));

		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 7, 2)))
				.isInstanceOf(SourceMusicaleInvalide.class);
	}

	/** Approbation de #293 : « A-ha » recouvre « Ha » et « Aha », qui ne se recouvrent pas entre eux. */
	@Test
	void ecarteLeMoinsDeMorceauxPossibleQuandLesDoublonsSeChevauchent() {
		FauxCatalogueMusical catalogue = new FauxCatalogueMusical().avecPlaylist(7,
				new Morceau(20, "A-ha", "Groupe fictif", null), new Morceau(21, "Ha", "Groupe fictif", null),
				new Morceau(22, "Aha", "Groupe fictif", null));
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue, new Random(7));

		assertThat(tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 7, 2))).extracting(Morceau::titre)
				.containsExactlyInAnyOrder("Ha", "Aha");
	}

	@Test
	void refuseUneSourceSansAssezDeMorceauxJouables() {
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue, new Random(4));

		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 908_622_995L, 10)))
				.isInstanceOf(SourceMusicaleInvalide.class)
				.hasMessage("Cette playlist n’a que 4 Morceaux jouables pour 10 demandés : demandes-en moins ou choisis une autre source.");
	}

	@Test
	void nommeLeCasDUnSeulOuDAucunMorceauJouable() {
		FauxCatalogueMusical petit = new FauxCatalogueMusical().avecPlaylist(1, HALO);
		TirageDeMorceaux tirage = new TirageDeMorceaux(petit, new Random(6));

		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 1, 5)))
				.hasMessage("Cette playlist n’a qu’un Morceau jouable pour 5 demandés : demandes-en moins ou choisis une autre source.");
		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 404, 1)))
				.isInstanceOf(SourceMusicaleInvalide.class)
				.hasMessage("Cette playlist n’a aucun Morceau jouable : choisis une autre source.");
	}

	@Test
	void laisseRemonterUnCatalogueEnPanne() {
		TirageDeMorceaux tirage = new TirageDeMorceaux(catalogue.enPanne(), new Random(5));

		assertThatThrownBy(() -> tirage.tirer(reglages(SourceDeMorceaux.Type.PLAYLIST, 908_622_995L, 1)))
				.isInstanceOf(SourceMusicaleIndisponible.class);
	}

	@Test
	void bornesLesReglages() {
		SourceDeMorceaux source = new SourceDeMorceaux(SourceDeMorceaux.Type.GENRE, 132L);

		assertThatThrownBy(() -> new ReglagesBlindTest(source, 0)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new ReglagesBlindTest(source, 51)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new SourceDeMorceaux(SourceDeMorceaux.Type.PLAYLIST, -1L))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void uneSelectionComposeeCommenceVideSansIdentifiantDeezerEtNeSeTirePas() {
		assertThat(ReglagesBlindTest.composee(0).nombreMorceaux()).isZero();
		assertThatThrownBy(() -> ReglagesBlindTest.composee(51)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new SourceDeMorceaux(SourceDeMorceaux.Type.SELECTION, 1L))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new SourceDeMorceaux(SourceDeMorceaux.Type.PLAYLIST, null))
				.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new TirageDeMorceaux(new FauxCatalogueMusical(), new java.util.Random(1))
				.tirer(ReglagesBlindTest.composee(1))).isInstanceOf(IllegalArgumentException.class);
	}

	private static ReglagesBlindTest reglages(SourceDeMorceaux.Type type, long id, int nombre) {
		return new ReglagesBlindTest(new SourceDeMorceaux(type, id), nombre);
	}

}
