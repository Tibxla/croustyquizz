package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.AttributionDePoints;
import fr.croustyquizz.manche.DepotDeManches;
import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.ServiceDeManche;
import fr.croustyquizz.soiree.ResultatsDeSoiree;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public final class ResultatsQuiz implements ResultatsDeSoiree {

	private final DepotDeManches depot;
	private final Supplier<ServiceDeManche<?, ?>> service;

	public ResultatsQuiz(DepotDeManches depot, Supplier<ServiceDeManche<?, ?>> service) {
		this.depot = depot;
		this.service = service;
	}

	@Override
	public Optional<AccuseReponse> derniereReponse(UUID soireeId, UUID joueurId) {
		InstantaneQuiz instantane = instantaneActif(soireeId);
		if (instantane == null || instantane.etatPersiste() == null) {
			return Optional.empty();
		}
		EtatQuizPersiste etat = instantane.etatPersiste();
		fr.croustyquizz.quiz.AccuseReponse parJoueur = etat.accusesParJoueur().get(joueurId);
		if (parJoueur != null && parJoueur.etapeId().equals(etat.etapeCouranteId())) {
			return Optional.of(new AccuseReponse(
					parJoueur.envoiId(),
					parJoueur.reponseId(),
					parJoueur.etapeId(),
					parJoueur.propositionId(),
					parJoueur.recueLe()
			));
		}
		UUID propId = etat.reponsesParJoueur().get(joueurId);
		if (propId == null) {
			return Optional.empty();
		}
		for (fr.croustyquizz.quiz.AccuseReponse accuse : etat.envoisParEnvoiId().values()) {
			if (accuse.etapeId().equals(etat.etapeCouranteId()) && accuse.propositionId().equals(propId)) {
				return Optional.of(new AccuseReponse(
						accuse.envoiId(),
						accuse.reponseId(),
						accuse.etapeId(),
						accuse.propositionId(),
						accuse.recueLe()
				));
			}
		}
		return Optional.empty();
	}

	@Override
	public Optional<ResultatPersonnel> resultatPersonnel(UUID soireeId, UUID joueurId) {
		InstantaneQuiz instantane = instantaneActif(soireeId);
		if (instantane == null || instantane.phase() != PhaseQuiz.CORRECTION || instantane.etatPersiste() == null) {
			return Optional.empty();
		}
		EtatQuizPersiste etat = instantane.etatPersiste();
		UUID propId = etat.reponsesParJoueur().get(joueurId);
		if (propId == null) {
			return Optional.empty();
		}
		Question question = etat.questions().get(etat.indexQuestion());
		boolean juste = propId.equals(question.propositionJusteId());
		int pointsGagnes = 0;
		if (juste) {
			String motifAttendu = "Bonne réponse à la question " + (etat.indexQuestion() + 1);
			for (AttributionDePoints p : etat.points()) {
				if (p.concurrentId().equals(joueurId) && motifAttendu.equals(p.motif())) {
					pointsGagnes = p.valeur();
				}
			}
		}
		return Optional.of(new ResultatPersonnel(etat.etapeCouranteId(), juste, pointsGagnes));
	}

	private InstantaneQuiz instantaneActif(UUID soireeId) {
		var manche = depot.deLaSoiree(soireeId).stream()
				.filter(m -> m.getMode() == ModeDeJeu.QUIZ
						&& (m.getEtat() == EtatManche.EN_COURS || m.getEtat() == EtatManche.EN_PAUSE))
				.findFirst()
				.orElse(null);
		if (manche == null) {
			return null;
		}
		Object obj = service.get().instantane(soireeId, manche.getMancheId());
		return obj instanceof InstantaneQuiz iq ? iq : null;
	}
}
