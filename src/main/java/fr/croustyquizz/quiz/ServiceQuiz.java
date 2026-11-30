package fr.croustyquizz.quiz;

import fr.croustyquizz.blindtest.EquipesDesJoueurs;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.FabriqueDeDeroulement;
import fr.croustyquizz.manche.ManchePersistante;
import fr.croustyquizz.manche.PersistanceDuMode;
import fr.croustyquizz.manche.PreparationDeCommande;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.ResultatDeCommande;
import fr.croustyquizz.manche.ServiceDeManche;
import fr.croustyquizz.manche.SocleDeManche;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class ServiceQuiz extends ServiceDeManche<ReglagesQuiz, EtatQuizPersiste> {

	private final SocleDeManche socle;
	private final SourceDeQuestions sourceDeQuestions;
	private final EquipesDesJoueurs equipes;

	public ServiceQuiz(
			FabriqueDeDeroulement<ReglagesQuiz, EtatQuizPersiste> fabrique,
			PersistanceDuMode<EtatQuizPersiste> persistance,
			SocleDeManche socle
	) {
		this(fabrique, persistance, socle, null, EquipesDesJoueurs.SOLO);
	}

	public ServiceQuiz(
			FabriqueDeDeroulement<ReglagesQuiz, EtatQuizPersiste> fabrique,
			PersistanceDuMode<EtatQuizPersiste> persistance,
			SocleDeManche socle,
			SourceDeQuestions sourceDeQuestions,
			EquipesDesJoueurs equipes
	) {
		super(fabrique, persistance, socle);
		this.socle = socle;
		this.sourceDeQuestions = sourceDeQuestions;
		this.equipes = equipes != null ? equipes : EquipesDesJoueurs.SOLO;
	}

	@Override
	public Optional<String> incompletude(ManchePersistante manche) {
		if (sourceDeQuestions == null) {
			return Optional.empty();
		}
		ReglagesQuiz reglages = socle.json().readValue(manche.getReglages(), ReglagesQuiz.class);
		List<Question> tirees = sourceDeQuestions.tirer(List.of(), Difficulte.FACILE, reglages.nombreEtapes());
		if (tirees.size() < reglages.nombreEtapes()) {
			return Optional.of("La banque de Questions ne contient pas assez de Questions pour cette Manche de Quiz.");
		}
		return Optional.empty();
	}

	public ResultatDeCommande repondre(UUID mancheId, EnvoiDeCommande envoi, UUID etapeId, UUID propositionId) {
		return executer(mancheId, envoi, () -> PreparationDeCommande.prete((deroulement, recueLe) -> {
			UUID soireeId = envoi.acteur().soireeId();
			UUID joueurId = envoi.acteur().identifiant();
			Map<UUID, UUID> equipesDeLaSoiree = equipes.equipeParJoueur(soireeId);
			if (equipes.formatEquipe(soireeId) && !equipesDeLaSoiree.containsKey(joueurId)) {
				return new Refuse(409, "EQUIPE_REQUISE", "Choisis une Équipe pour jouer.");
			}
			Set<UUID> membres = EquipesDesJoueurs.coequipiers(equipesDeLaSoiree, joueurId);
			EnvoyerReponse action = new EnvoyerReponse(
					envoi.acteur(),
					recueLe,
					envoi.envoiId(),
					etapeId,
					propositionId,
					membres
			);
			return deroulement.recevoir(action);
		}));
	}
}
