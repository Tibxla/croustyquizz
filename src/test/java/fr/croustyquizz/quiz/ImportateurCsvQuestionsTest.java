package fr.croustyquizz.quiz;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ImportateurCsvQuestionsTest {

	private final ImportateurCsvQuestions importateur = new ImportateurCsvQuestions();

	@Test
	void importeUnFichierCsvValideAvecEnTete() {
		String csv = """
				enonce;categorie;difficulte;prop1;prop2;prop3;prop4;bonneReponse
				Capitale du Japon ?;Géographie;FACILE;Tokyo;Osaka;Kyoto;Nagoya;Tokyo
				Qui a peint Guernica ?;Art;MOYENNE;Picasso;Dalí;Monet;Matisse;Picasso
				""";

		var rapport = importateur.importer(csv);

		assertThat(rapport.importees()).isEqualTo(2);
		assertThat(rapport.refusees()).isEmpty();
		assertThat(rapport.questionsValides()).hasSize(2);
		assertThat(rapport.questionsValides().getFirst().enonce()).isEqualTo("Capitale du Japon ?");
		assertThat(rapport.questionsValides().getFirst().difficulte()).isEqualTo(Difficulte.FACILE);
	}

	@Test
	void refuseLesLignesInvalidesAvecUnRapportDetaille() {
		String csv = """
				enonce;categorie;difficulte;prop1;prop2;prop3;prop4;bonneReponse
				Question valide ?;Sport;FACILE;A;B;C;D;A
				Ligne trop courte;Sport;FACILE;A;B
				;Sport;FACILE;A;B;C;D;A
				Mauvaise diff ?;Sport;EXPERT_PLUS;A;B;C;D;A
				Prop vide ?;Sport;FACILE;A;;C;D;A
				Bonne reponse absente ?;Sport;DIFFICILE;A;B;C;D;Z
				""";

		var rapport = importateur.importer(csv);

		assertThat(rapport.importees()).isEqualTo(1);
		assertThat(rapport.refusees()).hasSize(5);
		assertThat(rapport.refusees().get(0).numeroLigne()).isEqualTo(3);
		assertThat(rapport.refusees().get(0).motif()).contains("colonnes");
		assertThat(rapport.refusees().get(1).numeroLigne()).isEqualTo(4);
		assertThat(rapport.refusees().get(1).motif()).contains("Énoncé ou catégorie");
		assertThat(rapport.refusees().get(2).numeroLigne()).isEqualTo(5);
		assertThat(rapport.refusees().get(2).motif()).contains("Difficulté invalide");
		assertThat(rapport.refusees().get(3).numeroLigne()).isEqualTo(6);
		assertThat(rapport.refusees().get(3).motif()).contains("vide");
		assertThat(rapport.refusees().get(4).numeroLigne()).isEqualTo(7);
		assertThat(rapport.refusees().get(4).motif()).contains("aucune des 4 propositions");
	}
}
