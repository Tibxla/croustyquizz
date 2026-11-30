package fr.croustyquizz.soiree;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.AjoutDeManche;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.RefusDeCommande;
import fr.croustyquizz.manche.ResultatDeCommande;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.ManchePersistante;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.RegistreServicesDeManche;
import fr.croustyquizz.manche.SocleDeManche;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import fr.croustyquizz.tempsreel.DiffuseurStomp;
import fr.croustyquizz.tempsreel.VueSynchronisee;
import tools.jackson.databind.JsonNode;

/** Composition du programme et ajout de Manches pendant le Libre-service. */
@Service
class ServiceProgramme {
	private final DepotDeSoirees soirees;
	private final SocleDeManche socle;
	private final RegistreServicesDeManche modes;
	private final DiffuseurStomp vues;
	private final TransactionTemplate transaction;
	private final TransactionTemplate lecture;

	ServiceProgramme(DepotDeSoirees soirees, SocleDeManche socle, RegistreServicesDeManche modes, DiffuseurStomp vues) {
		this.soirees = soirees;
		this.socle = socle;
		this.modes = modes;
		this.vues = vues;
		this.transaction = new TransactionTemplate(socle.transactions());
		this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.lecture = new TransactionTemplate(socle.transactions());
		this.lecture.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.lecture.setReadOnly(true);
	}

	void verifierAccesAjout(Acteur acteur) {
		AccesAuxVues.verifierPilotage(acteur, socle.pilotage(), true);
	}

	ResultatDeCommande ajouter(Acteur acteur, ModeDeJeu mode, JsonNode reglages, EnvoiDeCommande envoi) {
		UUID soireeId = acteur.soireeId();
		boolean ajoutDeJoueur = acteur.type() == Acteur.Type.JOUEUR;
		// Écarte le rejeu, les états incompatibles et la limite avant la préparation externe.
		ResultatDeCommande precedent = socle.verrous().executer(soireeId, () -> verifierAvantAjout(acteur, envoi));
		if (precedent != null) {
			return precedent;
		}
		AjoutDeManche ajout = preparerAjout(soireeId, mode, reglages == null ? reglagesParDefaut(mode) : reglages);
		return socle.verrous().executer(soireeId, () -> transaction.execute(statut -> {
			verifierAccesAjout(acteur);
			var dejaRecu = retrouver(envoi);
			if (dejaRecu != null) {
				return dejaRecu;
			}
			Soiree soiree = soirees.verrouiller(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
			try {
				verifierAjoutPossible(soiree, ajoutDeJoueur);
			} catch (RefusDeCommande refus) {
				return conserver(envoi, refus.refus());
			}
			if (ajoutDeJoueur) {
				ajout.manche().marquerAjouteeParUnJoueur();
			}
			ajout.enregistrer(socle.depot());
			var resultat = new Accepte(ProjectionManche.de(ajout.manche(), socle.json()), destinations(soiree),
					"programme-modifie", 201);
			socle.vues().publier(soireeId, resultat);
			return conserver(envoi, resultat);
		}));
	}

	/**
	 * Ajout par l'Assistant du Lieu (ADR 0016) : sans Acteur ni clé d'envoi, en Préparation ou Ouverte seulement,
	 * même en Libre-service. Une Soirée d'un autre Lieu est introuvable.
	 */
	ProjectionManche ajouterPourLeLieu(UUID lieuId, UUID soireeId, DemandeDeManche demande) {
		// La Console peut préparer un Quiz avant son déroulement ; l'Assistant ne prépare que ce qui se lance (#368).
		modes.pourMode(demande.mode());
		lecture.executeWithoutResult(statut -> {
			Soiree soiree = duLieu(soirees.findById(soireeId), lieuId);
			verifierModifiable(soiree, socle.depot().deLaSoiree(soireeId));
		});
		AjoutDeManche ajout = preparerAjout(soireeId, demande.mode(),
				demande.reglages() == null ? reglagesParDefaut(demande.mode()) : demande.reglages());
		return socle.verrous().executer(soireeId, () -> transaction.execute(statut -> {
			Soiree soiree = duLieu(soirees.verrouiller(soireeId), lieuId);
			verifierModifiable(soiree, socle.depot().deLaSoiree(soireeId));
			ajout.enregistrer(socle.depot());
			var manche = ProjectionManche.de(ajout.manche(), socle.json());
			socle.vues().publier(soireeId, new Accepte(manche, destinations(soiree), "programme-modifie", 201));
			return manche;
		}));
	}

	/** Programme d'une Soirée, dans l'ordre de jeu. */
	List<ProjectionManche> programme(UUID soireeId) {
		return lecture.execute(statut -> socle.depot().deLaSoiree(soireeId).stream()
				.sorted(java.util.Comparator.comparingInt(ManchePersistante::getPositionProgramme))
				.map(manche -> ProjectionManche.de(manche, socle.json())).toList());
	}

	private static Soiree duLieu(java.util.Optional<Soiree> soiree, UUID lieuId) {
		return soiree.filter(trouvee -> lieuId.equals(trouvee.getLieuId())).orElseThrow(() ->
				new Refuse(404, "RESSOURCE_INTROUVABLE", "Cette Soirée n’existe pas dans ce Lieu.").exception());
	}

	private ResultatDeCommande verifierAvantAjout(Acteur acteur, EnvoiDeCommande envoi) {
		verifierAccesAjout(acteur);
		var precedent = retrouver(envoi);
		if (precedent != null) {
			return precedent;
		}
		try {
			lecture.executeWithoutResult(statut -> verifierAjoutPossible(soirees.findById(acteur.soireeId())
					.orElseThrow(() -> new SoireeIntrouvable(acteur.soireeId())), acteur.type() == Acteur.Type.JOUEUR));
			return null;
		} catch (RefusDeCommande refus) {
			return transaction.execute(statut -> conserver(envoi, refus.refus()));
		}
	}

	private AjoutDeManche preparerAjout(UUID soireeId, ModeDeJeu mode, JsonNode reglages) {
		// Le Quiz peut être préparé avant la livraison de son service de déroulement.
		return mode == ModeDeJeu.QUIZ
				? new AjoutDeManche(new ManchePersistante(UUID.randomUUID(), soireeId, mode, reglages.toString(),
						socle.horloge().maintenant()), manche -> { })
				: modes.pourMode(mode).preparerAjout(soireeId, reglages);
	}

	private JsonNode reglagesParDefaut(ModeDeJeu mode) {
		return switch (mode) {
			case KARAOKE -> socle.json().createObjectNode();
			case BLIND_TEST -> socle.json().valueToTree(Map.of("nombreMorceaux", 10,
					"source", Map.of("type", "GENRE", "idDeezer", 132)));
			default -> throw new Refuse(400, "REQUETE_INVALIDE", "Ce Mode de jeu ne propose pas de réglages par défaut.").exception();
		};
	}

	private void verifierAjoutPossible(Soiree soiree, boolean ajoutDeJoueur) {
		boolean libreServiceEnCours = ProgrammeLibreService.estEnCours(soiree);
		if (libreServiceEnCours && !ajoutDeJoueur) {
			return;
		}
		var programme = socle.depot().deLaSoiree(soiree.getId());
		if (!libreServiceEnCours) {
			verifierModifiable(soiree, programme);
		}
		if (ajoutDeJoueur && !ProgrammeLibreService.peutAjouterManche(programme)) {
			throw new Refuse(409, "LIMITE_ATTEINTE",
					"Deux Manches ajoutées par les Joueurs sont déjà en attente.").exception();
		}
	}

	private ResultatDeCommande retrouver(EnvoiDeCommande envoi) {
		return envoi == null ? null : socle.envois().retrouver(envoi);
	}

	private ResultatDeCommande conserver(EnvoiDeCommande envoi, ResultatDeCommande resultat) {
		if (envoi != null) {
			socle.envois().enregistrer(envoi, resultat, socle.horloge().maintenant());
		}
		return resultat;
	}

	private static Set<Destination> destinations(Soiree soiree) {
		return soiree.getPilotage() == Pilotage.LIBRE_SERVICE
				? Set.of(Destination.CONSOLE, Destination.TOUTES_LES_MANETTES) : Set.of(Destination.CONSOLE);
	}

	void retirer(UUID soireeId, UUID mancheId) {
		socle.verrous().executer(soireeId, () -> modifier(soireeId, (soiree, programme) -> {
			boolean libreServiceEnCours = ProgrammeLibreService.estEnCours(soiree);
			if (!libreServiceEnCours) {
				verifierModifiable(soiree, programme);
			}
			ManchePersistante cible = programme.stream().filter(manche -> manche.getMancheId().equals(mancheId))
					.findFirst().orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Manche introuvable.").exception());
			if (libreServiceEnCours && !ProgrammeLibreService.estAjoutDeJoueurEnAttente(cible)) {
				throw new Refuse(409, "ETAT_INCOMPATIBLE",
						"Pendant la Soirée, seules les Manches en attente ajoutées par les Joueurs peuvent être retirées.").exception();
			}
			socle.depot().retirer(cible);
			reindexer(programme.stream().filter(manche -> !manche.getMancheId().equals(mancheId)).toList());
		}));
	}

	VueSynchronisee ordonner(UUID soireeId, List<UUID> mancheIds) {
		return socle.verrous().executer(soireeId, () -> {
			modifier(soireeId, (soiree, programme) -> {
				verifierModifiable(soiree, programme);
				Map<UUID, ManchePersistante> manches = programme.stream()
						.collect(Collectors.toMap(ManchePersistante::getMancheId, Function.identity()));
				if (mancheIds.size() != manches.size() || !manches.keySet().equals(Set.copyOf(mancheIds))) {
					throw new Refuse(422, "DONNEES_INVALIDES",
							"L’ordre doit contenir une seule fois chaque Manche de la Soirée.").exception();
				}
				reindexer(mancheIds.stream().map(manches::get).toList());
			});
			// Le commit a publié la nouvelle révision. Le verrou garde la capture à cette révision.
			return vues.capturerConsole(soireeId, null);
		});
	}

	/** À appeler sous le verrou de la Soirée. */
	private Void modifier(UUID soireeId, BiConsumer<Soiree, List<ManchePersistante>> mutation) {
		return transaction.execute(statut -> {
			Soiree soiree = soirees.verrouiller(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
			var programme = socle.depot().deLaSoiree(soireeId);
			mutation.accept(soiree, programme);
			socle.vues().publier(soireeId, new Accepte(null, destinations(soiree), "programme-modifie"));
			return null;
		});
	}

	private static void reindexer(List<ManchePersistante> programme) {
		for (int position = 0; position < programme.size(); position++) {
			programme.get(position).placerDansLeProgramme(position);
		}
	}

	private static void verifierModifiable(Soiree soiree, List<ManchePersistante> programme) {
		if ((soiree.getEtat() != EtatSoiree.PREPARATION && soiree.getEtat() != EtatSoiree.OUVERTE)
				// Le démarrage d'une Manche par la route de test ne fait pas avancer l'état de Soirée.
				|| programme.stream().anyMatch(manche -> manche.getEtat() != EtatManche.PRETE)) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE", "La Soirée a commencé. Son programme est figé.").exception();
		}
	}
}
