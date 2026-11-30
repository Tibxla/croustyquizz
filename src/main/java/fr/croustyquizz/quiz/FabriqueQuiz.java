package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.ContexteDeManche;
import fr.croustyquizz.manche.DeroulementDeManche;
import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.FabriqueDeDeroulement;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.ReglagesDeManche;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FabriqueQuiz implements FabriqueDeDeroulement<ReglagesQuiz, EtatQuizPersiste> {

	private static final SecureRandom ALEA = new SecureRandom();

	private final SourceDeQuestions sourceDeQuestions;
	private final Map<UUID, Set<UUID>> questionsPoseesParSoiree = new ConcurrentHashMap<>();

	public FabriqueQuiz(SourceDeQuestions sourceDeQuestions) {
		this.sourceDeQuestions = sourceDeQuestions;
	}

	@Override
	public ModeDeJeu mode() {
		return ModeDeJeu.QUIZ;
	}

	@Override
	public Class<ReglagesQuiz> typeReglages() {
		return ReglagesQuiz.class;
	}

	@Override
	public ReglagesDeManche reglagesCommuns(ReglagesQuiz reglages) {
		return new ReglagesDeManche(reglages.nombreEtapes(), Duration.ofSeconds(reglages.tempsParEtapeSecondes()));
	}

	@Override
	public DeroulementQuiz creer(ContexteDeManche contexte, ReglagesQuiz reglages) {
		List<String> categories = reglages != null ? reglages.categories() : List.of();
		int nbEtapes = reglages != null ? reglages.nombreEtapes() : 1;
		VarianteQuiz variante = reglages != null ? reglages.variante() : VarianteQuiz.RAPIDITE;
		Difficulte difficulte = reglages != null ? reglages.difficulte() : null;

		List<Question> questions = tirerSansDoublons(contexte.soireeId(), categories, difficulte, nbEtapes);
		return new DeroulementQuiz(contexte, questions, variante);
	}

	private List<Question> tirerSansDoublons(UUID soireeId, List<String> categories, Difficulte difficulte, int nbEtapes) {
		if (sourceDeQuestions == null) {
			return List.of();
		}
		Set<UUID> dejaPosees = soireeId != null
				? questionsPoseesParSoiree.computeIfAbsent(soireeId, k -> ConcurrentHashMap.newKeySet())
				: Set.of();

		List<Question> candidates = sourceDeQuestions.tirer(categories, difficulte, nbEtapes + dejaPosees.size());
		List<Question> retenues = new ArrayList<>();
		for (Question q : candidates) {
			if (!dejaPosees.contains(q.id())) {
				retenues.add(melangerPropositions(q));
				if (retenues.size() == nbEtapes) {
					break;
				}
			}
		}
		if (retenues.size() < nbEtapes) {
			for (Question q : candidates) {
				boolean dejaDansRetenues = retenues.stream().anyMatch(r -> r.id().equals(q.id()));
				if (!dejaDansRetenues) {
					retenues.add(melangerPropositions(q));
					if (retenues.size() == nbEtapes) {
						break;
					}
				}
			}
		}
		if (soireeId != null) {
			for (Question q : retenues) {
				dejaPosees.add(q.id());
			}
		}
		return retenues;
	}

	private static Question melangerPropositions(Question q) {
		List<Proposition> melangees = new ArrayList<>(q.propositions());
		Collections.shuffle(melangees, ALEA);
		return new Question(q.id(), q.enonce(), q.categorie(), q.difficulte(), melangees, q.propositionJusteId());
	}

	@Override
	public DeroulementQuiz restaurer(ContexteDeManche contexte, ReglagesQuiz reglages,
			EtatQuizPersiste etat, EtatManche etatManche) {
		if (etat == null) {
			return creer(contexte, reglages);
		}
		return new DeroulementQuiz(contexte, etat);
	}

	@Override
	public String typeEvenementMinuteur(DeroulementDeManche deroulement) {
		if (deroulement.estTerminee()) {
			return "manche-terminee";
		}
		if (deroulement.instantane() instanceof InstantaneQuiz instantane && instantane.phase() == PhaseQuiz.CORRECTION) {
			return "question-corrigee";
		}
		return "question-ouverte";
	}
}
