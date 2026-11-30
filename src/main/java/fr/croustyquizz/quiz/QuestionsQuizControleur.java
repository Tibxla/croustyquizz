package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(name = "croustyquizz.quiz.actif", havingValue = "true", matchIfMissing = true)
public class QuestionsQuizControleur {

	public record QuestionSaisieDto(
			@NotBlank String enonce,
			@NotBlank String categorie,
			@NotNull Difficulte difficulte,
			@NotNull @Size(min = 4, max = 4) List<@NotBlank String> propositions,
			@Min(0) @Max(3) int indexPropositionJuste
	) {}

	public record ImportCsvSaisieDto(@NotBlank String contenuCsv) {}

	public record PropositionPrepareeDto(UUID id, String texte, int position) {}

	public record QuestionPrepareeDto(
			UUID id,
			String enonce,
			String categorie,
			Difficulte difficulte,
			String source,
			List<PropositionPrepareeDto> propositions,
			UUID propositionJusteId
	) {}

	public record QuestionsPrepareesDto(List<QuestionPrepareeDto> questions) {}

	public record RapportImportCsvDto(int importees, List<ImportateurCsvQuestions.LigneRefusee> refusees) {}

	private final SourceDeQuestionsJdbc depot;
	private final ImportateurCsvQuestions importateur = new ImportateurCsvQuestions();

	public QuestionsQuizControleur(SourceDeQuestionsJdbc depot) {
		this.depot = depot;
	}

	@GetMapping("/api/quiz/questions")
	public ResponseEntity<QuestionsPrepareesDto> lister(
			@RequestParam(required = false) String categorie,
			@RequestParam(required = false) Difficulte difficulte,
			Acteur acteur
	) {
		verifierAnimateur(acteur);
		List<QuestionPrepareeDto> liste = depot.lister(categorie, difficulte).stream()
				.map(QuestionsQuizControleur::versPreparee)
				.toList();
		return ResponseEntity.ok(new QuestionsPrepareesDto(liste));
	}

	@PostMapping("/api/quiz/questions")
	public ResponseEntity<QuestionPrepareeDto> creer(
			@Valid @RequestBody QuestionSaisieDto saisie,
			Acteur acteur
	) {
		verifierAnimateur(acteur);
		Question question = construireQuestion(UUID.randomUUID(), saisie);
		depot.enregistrer(question);
		return ResponseEntity.status(HttpStatus.CREATED).body(versPreparee(question));
	}

	@PutMapping("/api/quiz/questions/{questionId}")
	public ResponseEntity<QuestionPrepareeDto> modifier(
			@PathVariable UUID questionId,
			@Valid @RequestBody QuestionSaisieDto saisie,
			Acteur acteur
	) {
		verifierAnimateur(acteur);
		if (!depot.existe(questionId)) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Question introuvable.").exception();
		}
		Question question = construireQuestion(questionId, saisie);
		depot.enregistrer(question);
		return ResponseEntity.ok(versPreparee(question));
	}

	@DeleteMapping("/api/quiz/questions/{questionId}")
	public ResponseEntity<Void> supprimer(
			@PathVariable UUID questionId,
			Acteur acteur
	) {
		verifierAnimateur(acteur);
		if (!depot.supprimer(questionId)) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Question introuvable.").exception();
		}
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/api/quiz/questions/import-csv")
	public ResponseEntity<RapportImportCsvDto> importerCsv(
			@Valid @RequestBody ImportCsvSaisieDto saisie,
			Acteur acteur
	) {
		verifierAnimateur(acteur);
		var rapport = importateur.importer(saisie.contenuCsv());
		for (Question q : rapport.questionsValides()) {
			depot.enregistrer(q);
		}
		return ResponseEntity.ok(new RapportImportCsvDto(rapport.importees(), rapport.refusees()));
	}

	private static void verifierAnimateur(Acteur acteur) {
		if (acteur == null || acteur.type() != Acteur.Type.ANIMATEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Cette opération est réservée à l'Animateur.").exception();
		}
	}

	private static Question construireQuestion(UUID questionId, QuestionSaisieDto saisie) {
		List<Proposition> propositions = new ArrayList<>();
		for (String texte : saisie.propositions()) {
			propositions.add(new Proposition(UUID.randomUUID(), texte.trim()));
		}
		UUID justeId = propositions.get(saisie.indexPropositionJuste()).id();
		return new Question(
				questionId,
				saisie.enonce().trim(),
				saisie.categorie().trim(),
				saisie.difficulte(),
				propositions,
				justeId
		);
	}

	private static QuestionPrepareeDto versPreparee(Question q) {
		List<PropositionPrepareeDto> props = new ArrayList<>();
		for (int i = 0; i < q.propositions().size(); i++) {
			Proposition p = q.propositions().get(i);
			props.add(new PropositionPrepareeDto(p.id(), p.texte(), i));
		}
		return new QuestionPrepareeDto(
				q.id(),
				q.enonce(),
				q.categorie(),
				q.difficulte(),
				"ANIMATEUR",
				props,
				q.propositionJusteId()
		);
	}
}
