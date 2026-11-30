package fr.croustyquizz.quiz;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class ImportateurCsvQuestions {

	private static final int COLONNES_ATTENDUES = 8;

	public record LigneRefusee(int numeroLigne, String contenu, String motif) {}

	public record RapportImportCsv(int importees, List<LigneRefusee> refusees, List<Question> questionsValides) {}

	public RapportImportCsv importer(String contenuCsv) {
		if (contenuCsv == null || contenuCsv.isBlank()) {
			return new RapportImportCsv(0, List.of(), List.of());
		}

		String[] lignes = contenuCsv.split("\\r?\\n");
		List<Question> valides = new ArrayList<>();
		List<LigneRefusee> refusees = new ArrayList<>();

		for (int i = 0; i < lignes.length; i++) {
			int numeroLigne = i + 1;
			String ligne = lignes[i].trim();
			if (ligne.isEmpty()) {
				continue;
			}
			if (i == 0 && ligne.toLowerCase(Locale.ROOT).startsWith("enonce")) {
				continue;
			}

			String separateur = ligne.contains(";") ? ";" : ",";
			String[] cols = ligne.split(separateur, -1);
			if (cols.length != COLONNES_ATTENDUES) {
				refusees.add(new LigneRefusee(numeroLigne, ligne, "Nombre de colonnes invalide (8 attendues)"));
				continue;
			}

			String enonce = cols[0].trim();
			String categorie = cols[1].trim();
			String diffTexte = cols[2].trim().toUpperCase(Locale.ROOT);
			if (enonce.isEmpty() || categorie.isEmpty()) {
				refusees.add(new LigneRefusee(numeroLigne, ligne, "Énoncé ou catégorie manquant"));
				continue;
			}

			Difficulte difficulte;
			try {
				difficulte = Difficulte.valueOf(diffTexte);
			} catch (IllegalArgumentException e) {
				refusees.add(new LigneRefusee(numeroLigne, ligne, "Difficulté invalide (FACILE, MOYENNE ou DIFFICILE attendue)"));
				continue;
			}

			List<String> textesProps = List.of(cols[3].trim(), cols[4].trim(), cols[5].trim(), cols[6].trim());
			if (textesProps.stream().anyMatch(String::isEmpty)) {
				refusees.add(new LigneRefusee(numeroLigne, ligne, "Une des 4 propositions est vide"));
				continue;
			}

			String bonneReponse = cols[7].trim();
			List<Proposition> propositions = new ArrayList<>();
			UUID bonneId = null;
			for (String tp : textesProps) {
				UUID pId = UUID.randomUUID();
				propositions.add(new Proposition(pId, tp));
				if (tp.equals(bonneReponse)) {
					bonneId = pId;
				}
			}

			if (bonneId == null) {
				refusees.add(new LigneRefusee(numeroLigne, ligne, "La bonne réponse ne correspond à aucune des 4 propositions"));
				continue;
			}

			valides.add(new Question(UUID.randomUUID(), enonce, categorie, difficulte, propositions, bonneId));
		}

		return new RapportImportCsv(valides.size(), List.copyOf(refusees), List.copyOf(valides));
	}
}
