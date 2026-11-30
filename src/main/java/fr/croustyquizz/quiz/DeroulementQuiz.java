package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.ActionJoueur;
import fr.croustyquizz.manche.AttributionDePoints;
import fr.croustyquizz.manche.CommandeDeManche;
import fr.croustyquizz.manche.CommandePilotage;
import fr.croustyquizz.manche.ContexteDeManche;
import fr.croustyquizz.manche.DeroulementDeManche;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.Minuteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.ResultatDeCommande;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class DeroulementQuiz implements DeroulementDeManche {

	private static final int POINTS_FIXES_PAR_BONNE_REPONSE = 100;
	private static final int POINTS_MIN_RAPIDITE = 50;
	private static final int POINTS_BONUS_RAPIDITE = 50;
	private static final Duration DELAI_CORRECTION_AUTOMATIQUE = Duration.ofSeconds(5);

	private record ReponseInterne(UUID joueurId, UUID propositionId, long tempsEcouleMs) {}

	private final ContexteDeManche contexte;
	private final List<Question> questions;
	private final VarianteQuiz varianteChoisie;
	private final List<AttributionDePoints> pointsAttribues = new ArrayList<>();
	private final Map<UUID, ReponseInterne> reponsesParJoueur = new HashMap<>();
	private final Map<UUID, AccuseReponse> envoisParEnvoiId = new HashMap<>();
	private final Map<UUID, AccuseReponse> accusesParJoueur = new HashMap<>();
	private final Set<UUID> idsJoueursElimines = new HashSet<>();
	private final Set<UUID> joueursPresents = new HashSet<>();

	private int indexQuestion;
	private UUID etapeId;
	private PhaseQuiz phase = PhaseQuiz.ATTENTE;
	private Instant ouverteLe;
	private Instant echeanceLe;
	private Instant miseEnPauseLe;
	private Duration resteAuMomentDeLaPause;
	private long dureePauseCumuleeMs;
	private Minuteur minuteur = () -> {};
	private boolean terminee;

	public DeroulementQuiz(ContexteDeManche contexte, List<Question> questions) {
		this(contexte, questions, VarianteQuiz.RAPIDITE, Set.of());
	}

	public DeroulementQuiz(ContexteDeManche contexte, List<Question> questions, VarianteQuiz variante) {
		this(contexte, questions, variante, Set.of());
	}

	public DeroulementQuiz(ContexteDeManche contexte, List<Question> questions, VarianteQuiz variante, Set<UUID> joueursInitiaux) {
		if (questions == null || questions.isEmpty()) {
			throw new IllegalArgumentException("Une Manche de Quiz nécessite au moins une Question.");
		}
		this.contexte = contexte;
		this.questions = List.copyOf(questions);
		this.varianteChoisie = variante != null ? variante : VarianteQuiz.RAPIDITE;
		if (joueursInitiaux != null) {
			this.joueursPresents.addAll(joueursInitiaux);
		}
		this.etapeId = UUID.randomUUID();
	}

	public DeroulementQuiz(ContexteDeManche contexte, EtatQuizPersiste etat) {
		this.contexte = contexte;
		this.questions = etat.questions();
		this.indexQuestion = etat.indexQuestion();
		this.etapeId = etat.etapeCouranteId();
		this.phase = etat.phase();
		this.ouverteLe = etat.ouverteLe();
		this.echeanceLe = etat.echeanceLe();
		this.varianteChoisie = etat.variante() != null ? etat.variante() : VarianteQuiz.RAPIDITE;
		this.dureePauseCumuleeMs = etat.dureePauseCumuleeMs();
		this.miseEnPauseLe = etat.miseEnPauseLe();
		if (etat.resteAuMomentDeLaPauseMs() != null) {
			this.resteAuMomentDeLaPause = Duration.ofMillis(etat.resteAuMomentDeLaPauseMs());
		}
		this.envoisParEnvoiId.putAll(etat.envoisParEnvoiId());
		this.accusesParJoueur.putAll(etat.accusesParJoueur());
		for (Map.Entry<UUID, UUID> entree : etat.reponsesParJoueur().entrySet()) {
			UUID joueur = entree.getKey();
			long ecouleMs = etat.tempsEcouleParJoueurMs().getOrDefault(joueur, 0L);
			this.reponsesParJoueur.put(joueur, new ReponseInterne(joueur, entree.getValue(), ecouleMs));
			this.joueursPresents.add(joueur);
		}
		this.pointsAttribues.addAll(etat.points());
		this.idsJoueursElimines.addAll(etat.joueursElimines());
		this.joueursPresents.addAll(etat.joueursPresents());
		this.terminee = (phase == PhaseQuiz.TERMINEE);

		if (!this.terminee && this.phase == PhaseQuiz.QUESTION_OUVERTE && this.echeanceLe != null) {
			Duration restant = Duration.between(contexte.horloge().maintenant(), this.echeanceLe);
			Duration delai = restant.isNegative() ? Duration.ZERO : restant;
			this.minuteur = contexte.horloge().programmer(delai, this::cloturerQuestion);
		} else if (!this.terminee && this.phase == PhaseQuiz.CORRECTION && contexte.enchaineLesEtapes()) {
			this.minuteur = contexte.horloge().programmer(DELAI_CORRECTION_AUTOMATIQUE, this::avancerDepuisCorrection);
		}
	}

	public EtatQuizPersiste etatPersiste() {
		Map<UUID, UUID> rep = new HashMap<>();
		Map<UUID, Long> tempsParJoueur = new HashMap<>();
		for (Map.Entry<UUID, ReponseInterne> e : reponsesParJoueur.entrySet()) {
			rep.put(e.getKey(), e.getValue().propositionId());
			tempsParJoueur.put(e.getKey(), e.getValue().tempsEcouleMs());
		}
		Long pauseMs = phase == PhaseQuiz.EN_PAUSE && resteAuMomentDeLaPause != null
				? resteAuMomentDeLaPause.toMillis()
				: null;
		Instant pauseLe = phase == PhaseQuiz.EN_PAUSE ? miseEnPauseLe : null;
		return new EtatQuizPersiste(
				questions,
				indexQuestion,
				etapeId,
				phase,
				ouverteLe,
				echeanceLe,
				pauseMs,
				rep,
				envoisParEnvoiId,
				pointsAttribues,
				varianteChoisie,
				idsJoueursElimines,
				joueursPresents,
				tempsParJoueur,
				dureePauseCumuleeMs,
				pauseLe,
				accusesParJoueur
		);
	}

	public UUID etapeCouranteId() {
		return etapeId;
	}

	public VarianteQuiz variante() {
		return varianteChoisie;
	}

	public Set<UUID> joueursElimines() {
		return Set.copyOf(idsJoueursElimines);
	}

	@Override
	public boolean viseEtape(UUID etapeViseeId) {
		return etapeViseeId != null && etapeViseeId.equals(etapeId);
	}

	@Override
	public String phaseCourante() {
		if (terminee || phase == PhaseQuiz.ATTENTE || phase == PhaseQuiz.EN_PAUSE || phase == PhaseQuiz.TERMINEE) {
			return null;
		}
		return phase.name();
	}

	@Override
	public void demarrer() {
		if (terminee || phase != PhaseQuiz.ATTENTE) {
			return;
		}
		ouvrirQuestion(0);
	}

	private void ouvrirQuestion(int index) {
		minuteur.annuler();
		indexQuestion = index;
		etapeId = UUID.randomUUID();
		phase = PhaseQuiz.QUESTION_OUVERTE;
		ouverteLe = contexte.horloge().maintenant();
		Duration duree = contexte.reglages().tempsParEtape();
		echeanceLe = ouverteLe.plus(duree);
		dureePauseCumuleeMs = 0L;
		reponsesParJoueur.clear();
		accusesParJoueur.clear();
		minuteur = contexte.horloge().programmer(duree, this::cloturerQuestion);
	}

	private void cloturerQuestion() {
		if (terminee || phase != PhaseQuiz.QUESTION_OUVERTE) {
			return;
		}
		minuteur.annuler();
		phase = PhaseQuiz.CORRECTION;

		Question q = questions.get(indexQuestion);
		long totalMs = contexte.reglages().tempsParEtape().toMillis();

		for (ReponseInterne reponse : reponsesParJoueur.values()) {
			boolean estJuste = reponse.propositionId().equals(q.propositionJusteId());
			if (estJuste) {
				long elapsedMs = Math.max(0L, Math.min(totalMs, reponse.tempsEcouleMs()));
				int valeur = calculerPoints(totalMs, elapsedMs);
				pointsAttribues.add(new AttributionDePoints(
						reponse.joueurId(),
						valeur,
						"Bonne réponse à la question " + (indexQuestion + 1),
						true,
						elapsedMs
				));
			} else if (varianteChoisie == VarianteQuiz.ELIMINATION) {
				idsJoueursElimines.add(reponse.joueurId());
			}
		}

		if (varianteChoisie == VarianteQuiz.ELIMINATION) {
			for (UUID joueur : joueursPresents) {
				if (!reponsesParJoueur.containsKey(joueur)) {
					idsJoueursElimines.add(joueur);
				}
			}
		}

		if (contexte.enchaineLesEtapes()) {
			minuteur = contexte.horloge().programmer(DELAI_CORRECTION_AUTOMATIQUE, this::avancerDepuisCorrection);
		}
	}

	private int calculerPoints(long totalMs, long elapsedMs) {
		if (varianteChoisie == VarianteQuiz.POINTS_FIXES || varianteChoisie == VarianteQuiz.ELIMINATION) {
			return POINTS_FIXES_PAR_BONNE_REPONSE;
		}
		int valeur = POINTS_MIN_RAPIDITE;
		if (totalMs > 0) {
			valeur = (int) (POINTS_MIN_RAPIDITE + (POINTS_BONUS_RAPIDITE * (totalMs - elapsedMs)) / totalMs);
		}
		return valeur;
	}

	private void avancerDepuisCorrection() {
		if (terminee || phase != PhaseQuiz.CORRECTION) {
			return;
		}
		minuteur.annuler();
		if (indexQuestion + 1 < questions.size()) {
			ouvrirQuestion(indexQuestion + 1);
		} else {
			terminerManche(false);
		}
	}

	@Override
	public ResultatDeCommande recevoir(ActionJoueur action) {
		if (terminee || !(action instanceof EnvoyerReponse envoi)) {
			return refusGenerique();
		}

		AccuseReponse existant = envoisParEnvoiId.get(envoi.envoiId());
		if (existant != null) {
			AccuseReponse accuseDuJoueur = accusesParJoueur.get(envoi.joueurId());
			if (existant.propositionId().equals(envoi.propositionId())
					&& existant.etapeId().equals(envoi.etapeId())
					&& ((accuseDuJoueur != null && accuseDuJoueur.envoiId().equals(envoi.envoiId()))
						|| (reponsesParJoueur.containsKey(envoi.joueurId())
							&& reponsesParJoueur.get(envoi.joueurId()).propositionId().equals(envoi.propositionId())))) {
				return new Accepte(existant, Set.of(Destination.joueur(envoi.joueurId())), "reponse-enregistree");
			}
			return new Refuse(409, "ENVOI_REUTILISE", "Identifiant d'envoi réutilisé pour un autre contenu.");
		}

		if (varianteChoisie == VarianteQuiz.ELIMINATION && idsJoueursElimines.contains(envoi.joueurId())) {
			return new Refuse(409, "ETAT_INCOMPATIBLE", "Le joueur a été éliminé de cette Manche de Quiz.");
		}

		if (phase != PhaseQuiz.QUESTION_OUVERTE) {
			if (echeanceLe != null && !contexte.horloge().maintenant().isBefore(echeanceLe)) {
				return new Refuse(409, "HORS_DELAI", "Réponse reçue hors délai.");
			}
			return refusGenerique();
		}

		if (!envoi.etapeId().equals(etapeId)) {
			return new Refuse(409, "ETAPE_INACTIVE", "L'étape visée n'est pas l'étape courante.");
		}

		for (UUID membreId : envoi.coequipiers()) {
			if (reponsesParJoueur.containsKey(membreId)) {
				return new Refuse(409, "REPONSE_DEJA_ENREGISTREE", "Une réponse a déjà été enregistrée pour ce joueur.");
			}
		}

		if (!envoi.recueLe().isBefore(echeanceLe)) {
			return new Refuse(409, "HORS_DELAI", "Réponse reçue hors délai.");
		}

		Question q = questions.get(indexQuestion);
		boolean propositionValide = q.propositions().stream().anyMatch(p -> p.id().equals(envoi.propositionId()));
		if (!propositionValide) {
			return new Refuse(422, "DONNEES_INVALIDES", "Proposition inconnue pour cette question.");
		}

		long tempsBrutMs = Duration.between(ouverteLe, envoi.recueLe()).toMillis();
		long tempsActifMs = Math.max(0L, tempsBrutMs - dureePauseCumuleeMs);

		UUID reponseId = UUID.randomUUID();
		AccuseReponse accuse = new AccuseReponse(envoi.envoiId(), reponseId, etapeId, envoi.propositionId(), envoi.recueLe());
		envoisParEnvoiId.put(envoi.envoiId(), accuse);
		accusesParJoueur.put(envoi.joueurId(), accuse);
		reponsesParJoueur.put(envoi.joueurId(), new ReponseInterne(envoi.joueurId(), envoi.propositionId(), tempsActifMs));
		joueursPresents.add(envoi.joueurId());

		return new Accepte(accuse, Set.of(Destination.joueur(envoi.joueurId())), "reponse-enregistree");
	}

	@Override
	public ResultatDeCommande commander(CommandeDeManche commande) {
		return refusGenerique();
	}

	@Override
	public ResultatDeCommande mettreEnPause(CommandePilotage commande) {
		if (terminee || phase != PhaseQuiz.QUESTION_OUVERTE) {
			return refusGenerique();
		}
		minuteur.annuler();
		phase = PhaseQuiz.EN_PAUSE;
		miseEnPauseLe = contexte.horloge().maintenant();
		resteAuMomentDeLaPause = Duration.between(miseEnPauseLe, echeanceLe);
		return acceptePilotage(commande, "manche-en-pause");
	}

	@Override
	public ResultatDeCommande reprendre(CommandePilotage commande) {
		if (terminee || phase != PhaseQuiz.EN_PAUSE) {
			return refusGenerique();
		}
		Instant maintenant = contexte.horloge().maintenant();
		if (miseEnPauseLe != null) {
			dureePauseCumuleeMs += Math.max(0L, Duration.between(miseEnPauseLe, maintenant).toMillis());
		}
		phase = PhaseQuiz.QUESTION_OUVERTE;
		echeanceLe = maintenant.plus(resteAuMomentDeLaPause);
		minuteur = contexte.horloge().programmer(resteAuMomentDeLaPause, this::cloturerQuestion);
		return acceptePilotage(commande, "manche-reprise");
	}

	@Override
	public ResultatDeCommande passerEtape(CommandePilotage commande) {
		if (terminee || phase == PhaseQuiz.EN_PAUSE || phase == PhaseQuiz.ATTENTE) {
			return refusGenerique();
		}

		if (phase == PhaseQuiz.QUESTION_OUVERTE) {
			cloturerQuestion();
			return acceptePilotage(commande, "question-corrigee");
		}

		if (phase == PhaseQuiz.CORRECTION) {
			avancerDepuisCorrection();
			return acceptePilotage(commande, terminee ? "manche-terminee" : "question-ouverte");
		}

		return refusGenerique();
	}

	@Override
	public ResultatDeCommande terminer(CommandePilotage commande) {
		if (terminee) {
			return refusGenerique();
		}
		terminerManche(true);
		return acceptePilotage(commande, "manche-terminee");
	}

	private Accepte acceptePilotage(CommandePilotage commande, String typeEvenement) {
		Object accuse = commande != null ? commande.accuse() : null;
		return new Accepte(accuse, Set.of(Destination.CONSOLE, Destination.SALLE, Destination.TOUTES_LES_MANETTES), typeEvenement);
	}

	private void terminerManche(boolean annuleeSansSignalement) {
		terminee = true;
		phase = PhaseQuiz.TERMINEE;
		minuteur.annuler();
		if (!annuleeSansSignalement && contexte.signalerFin() != null) {
			contexte.signalerFin().run();
		}
	}

	@Override
	public Object instantane() {
		EtatQuizPersiste etatComplet = etatPersiste();
		if (phase == PhaseQuiz.ATTENTE || phase == PhaseQuiz.TERMINEE) {
			return new InstantaneQuiz(phase, null, null, null, null, null, etatComplet);
		}

		Question q = questions.get(indexQuestion);
		QuestionPublique qPub = new QuestionPublique(etapeId, q.id(), indexQuestion + 1, questions.size(), q.enonce(),
				q.propositions().stream().map(p -> new PropositionPublique(p.id(), p.texte())).toList());

		if (phase == PhaseQuiz.QUESTION_OUVERTE) {
			return new InstantaneQuiz(phase, qPub, ouverteLe, echeanceLe, null, null, etatComplet);
		}

		if (phase == PhaseQuiz.EN_PAUSE) {
			Long tempsRestantMs = resteAuMomentDeLaPause != null ? resteAuMomentDeLaPause.toMillis() : null;
			return new InstantaneQuiz(phase, qPub, ouverteLe, echeanceLe, tempsRestantMs, null, etatComplet);
		}

		List<ReponseDistribution> dist = q.propositions().stream()
				.map(p -> {
					int count = (int) reponsesParJoueur.values().stream()
							.filter(r -> r.propositionId().equals(p.id()))
							.count();
					return new ReponseDistribution(p.id(), count);
				})
				.toList();
		CorrectionPublique correction = new CorrectionPublique(q.propositionJusteId(), dist);

		return new InstantaneQuiz(phase, qPub, ouverteLe, echeanceLe, null, correction, etatComplet);
	}

	@Override
	public List<AttributionDePoints> points() {
		return List.copyOf(pointsAttribues);
	}

	@Override
	public boolean estTerminee() {
		return terminee;
	}

	private ResultatDeCommande refusGenerique() {
		return new Refuse(409, "ETAT_INCOMPATIBLE", "Action non autorisée dans l'état actuel de la Manche de Quiz.");
	}
}
