package fr.croustyquizz.quiz;

import java.time.Instant;

public record InstantaneQuiz(
		PhaseQuiz phase,
		QuestionPublique question,
		Instant ouverteLe,
		Instant echeanceLe,
		Long tempsRestantMs,
		CorrectionPublique correction,
		EtatQuizPersiste etatPersiste
) {
	public InstantaneQuiz(
			PhaseQuiz phase,
			QuestionPublique question,
			Instant ouverteLe,
			Instant echeanceLe,
			Long tempsRestantMs,
			CorrectionPublique correction
	) {
		this(phase, question, ouverteLe, echeanceLe, tempsRestantMs, correction, null);
	}
}
