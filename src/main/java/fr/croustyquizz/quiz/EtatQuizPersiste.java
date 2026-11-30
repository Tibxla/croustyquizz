package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.AttributionDePoints;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public record EtatQuizPersiste(
		List<Question> questions,
		int indexQuestion,
		UUID etapeCouranteId,
		PhaseQuiz phase,
		Instant ouverteLe,
		Instant echeanceLe,
		Long resteAuMomentDeLaPauseMs,
		Map<UUID, UUID> reponsesParJoueur,
		Map<UUID, AccuseReponse> envoisParEnvoiId,
		List<AttributionDePoints> points,
		VarianteQuiz variante,
		Set<UUID> joueursElimines,
		Set<UUID> joueursPresents,
		Map<UUID, Long> tempsEcouleParJoueurMs,
		long dureePauseCumuleeMs,
		Instant miseEnPauseLe,
		Map<UUID, AccuseReponse> accusesParJoueur
) {
	public EtatQuizPersiste(
			List<Question> questions,
			int indexQuestion,
			UUID etapeCouranteId,
			PhaseQuiz phase,
			Instant ouverteLe,
			Instant echeanceLe,
			Long resteAuMomentDeLaPauseMs,
			Map<UUID, UUID> reponsesParJoueur,
			Map<UUID, AccuseReponse> envoisParEnvoiId,
			List<AttributionDePoints> points
	) {
		this(questions, indexQuestion, etapeCouranteId, phase, ouverteLe, echeanceLe,
				resteAuMomentDeLaPauseMs, reponsesParJoueur, envoisParEnvoiId, points,
				VarianteQuiz.RAPIDITE, Set.of(), Set.of(), Map.of(), 0L, null, Map.of());
	}

	public EtatQuizPersiste(
			List<Question> questions,
			int indexQuestion,
			UUID etapeCouranteId,
			PhaseQuiz phase,
			Instant ouverteLe,
			Instant echeanceLe,
			Long resteAuMomentDeLaPauseMs,
			Map<UUID, UUID> reponsesParJoueur,
			Map<UUID, AccuseReponse> envoisParEnvoiId,
			List<AttributionDePoints> points,
			VarianteQuiz variante,
			Set<UUID> joueursElimines
	) {
		this(questions, indexQuestion, etapeCouranteId, phase, ouverteLe, echeanceLe,
				resteAuMomentDeLaPauseMs, reponsesParJoueur, envoisParEnvoiId, points,
				variante, joueursElimines, Set.of(), Map.of(), 0L, null, Map.of());
	}

	public EtatQuizPersiste(
			List<Question> questions,
			int indexQuestion,
			UUID etapeCouranteId,
			PhaseQuiz phase,
			Instant ouverteLe,
			Instant echeanceLe,
			Long resteAuMomentDeLaPauseMs,
			Map<UUID, UUID> reponsesParJoueur,
			Map<UUID, AccuseReponse> envoisParEnvoiId,
			List<AttributionDePoints> points,
			VarianteQuiz variante,
			Set<UUID> joueursElimines,
			Set<UUID> joueursPresents,
			Map<UUID, Long> tempsEcouleParJoueurMs,
			long dureePauseCumuleeMs
	) {
		this(questions, indexQuestion, etapeCouranteId, phase, ouverteLe, echeanceLe,
				resteAuMomentDeLaPauseMs, reponsesParJoueur, envoisParEnvoiId, points,
				variante, joueursElimines, joueursPresents, tempsEcouleParJoueurMs, dureePauseCumuleeMs, null, Map.of());
	}

	public EtatQuizPersiste {
		questions = questions == null ? List.of() : List.copyOf(questions);
		reponsesParJoueur = reponsesParJoueur == null ? Map.of() : Map.copyOf(reponsesParJoueur);
		envoisParEnvoiId = envoisParEnvoiId == null ? Map.of() : Map.copyOf(envoisParEnvoiId);
		points = points == null ? List.of() : List.copyOf(points);
		variante = variante == null ? VarianteQuiz.RAPIDITE : variante;
		joueursElimines = joueursElimines == null ? Set.of() : Set.copyOf(joueursElimines);
		joueursPresents = joueursPresents == null ? Set.of() : Set.copyOf(joueursPresents);
		tempsEcouleParJoueurMs = tempsEcouleParJoueurMs == null ? Map.of() : Map.copyOf(tempsEcouleParJoueurMs);
		accusesParJoueur = accusesParJoueur == null ? Map.of() : Map.copyOf(accusesParJoueur);
	}
}
