package fr.croustyquizz.soiree;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.DepotDeManches;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.RegistreDesEnvois;
import fr.croustyquizz.manche.ResultatDeCommande;
import fr.croustyquizz.manche.Pouvoir;
import fr.croustyquizz.manche.PouvoirsDelegues;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import fr.croustyquizz.tempsreel.PublicationDeVues;
import fr.croustyquizz.tempsreel.VerrousSoiree;

/**
 * Équipes d'une Soirée en Format Équipe (ADR 0015). Le Joueur crée une Équipe ou en rejoint une à son arrivée (#342),
 * et en change librement tant que la Soirée est ouverte ; une fois la Soirée lancée, son Équipe est figée, et un
 * retardataire sans Équipe en choisit une, puis la sienne est figée à son tour. Selon le réglage de la Soirée (#343),
 * les Équipes sont créées par les Joueurs ou par l'Animateur ; l'Animateur, ou un Joueur délégué EQUIPES, les renomme
 * et les supprime. Chaque changement passe par le verrou de la Soirée et republie la liste des Joueurs aux trois
 * destinations.
 */
@Service
public class ServiceDesEquipes {

	/** Index qui garantit qu'un nom ne désigne qu'une Équipe dans une Soirée. */
	static final String INDEX_NOM = "equipe_nom_par_soiree";
	private static final String ETAT_INCOMPATIBLE = "ETAT_INCOMPATIBLE";
	/** Plafond d'Équipes par Soirée : un Joueur ne peut pas en créer sans fin, chacune republiant la liste. */
	static final int EQUIPES_MAX = 30;
	private static final Accepte JOUEURS_MODIFIES = new Accepte(null,
			Set.of(Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES), "joueurs-modifies");

	private final DepotDeSoirees soirees;
	private final DepotDeJoueurs joueurs;
	private final DepotDEquipes equipes;
	private final FiltreDePseudos filtre;
	private final Clock horloge;
	private final VerrousSoiree verrous;
	private final PublicationDeVues vues;
	private final TransactionTemplate transaction;
	private final PouvoirsDelegues pouvoirs;
	private final DepotDeManches manches;
	private final RegistreDesEnvois envois;

	ServiceDesEquipes(DepotDeSoirees soirees, DepotDeJoueurs joueurs, DepotDEquipes equipes, FiltreDePseudos filtre,
			Clock horloge, VerrousSoiree verrous, PublicationDeVues vues, PlatformTransactionManager transactions,
			PouvoirsDelegues pouvoirs, DepotDeManches manches, RegistreDesEnvois envois) {
		this.envois = envois;
		this.pouvoirs = pouvoirs;
		this.manches = manches;
		this.soirees = soirees;
		this.joueurs = joueurs;
		this.equipes = equipes;
		this.filtre = filtre;
		this.horloge = horloge;
		this.verrous = verrous;
		this.vues = vues;
		transaction = new TransactionTemplate(transactions);
		transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/** Équipe rendue par une création, et vrai si elle vient d'être créée (201) plutôt que retrouvée (200). */
	public record Creation(Equipe equipe, boolean creee) { }

	/**
	 * Crée une Équipe dont le Joueur devient membre, avec le réglage JOUEURS. Recréer le nom de son Équipe rend celle-ci
	 * sans rien changer : un envoi répété n'échoue pas. Avec le réglage ANIMATEUR, les Équipes se préparent (#343).
	 */
	public Creation creer(Acteur acteur, UUID soireeId, String nom) {
		return verrous.executer(soireeId, () -> enTransaction(() -> {
			AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.JOUEUR);
			Soiree soiree = soireeEnEquipe(soireeId);
			Joueur joueur = joueurPresent(acteur, soiree);
			Equipe nouvelle = nouvelle(soireeId, nom, false);
			var homonyme = equipes.findBySoireeIdAndNomNormalise(soireeId, nouvelle.getNomNormalise());
			if (homonyme.isPresent()) {
				if (homonyme.get().getId().equals(joueur.getEquipeId())) {
					return new Creation(homonyme.get(), false);
				}
				throw nomDejaPris().exception();
			}
			if (soiree.getCreationEquipes() == CreationEquipes.ANIMATEUR) {
				throw new Refuse(403, "ACCES_REFUSE", "L’Animateur prépare les Équipes de cette Soirée ; rejoins-en une.")
						.exception();
			}
			verifierChangementPermis(soiree, joueur);
			enregistrer(soireeId, nouvelle);
			changer(soiree, joueur, nouvelle.getId());
			return new Creation(nouvelle, true);
		}));
	}

	/**
	 * Prépare une Équipe sans membre, avec le réglage ANIMATEUR : l'Animateur dès la préparation, ou un Joueur délégué
	 * EQUIPES à sa place, dans une Soirée ouverte ou en cours (#343). Dédupliquée par son envoi : un rejeu rend le reçu
	 * initial, même après un renommage.
	 */
	public ResultatDeCommande preparer(EnvoiDeCommande envoi, String nom) {
		Acteur acteur = envoi.acteur();
		UUID soireeId = acteur.soireeId();
		return verrous.executer(soireeId, () -> enTransaction(() -> {
			pouvoirs.autoriser(acteur, Pouvoir.EQUIPES);
			Soiree soiree = soireeEnEquipe(soireeId);
			ResultatDeCommande precedent = envois.retrouver(envoi);
			if (precedent != null) {
				return precedent;
			}
			verifierGestionPossible(soiree);
			if (acteur.type() == Acteur.Type.JOUEUR && !soiree.accepteLesArrivees()) {
				throw new Refuse(409, ETAT_INCOMPATIBLE, "Les Équipes se préparent dans une Soirée ouverte ou en cours.")
						.exception();
			}
			if (soiree.getCreationEquipes() != CreationEquipes.ANIMATEUR) {
				throw new Refuse(409, ETAT_INCOMPATIBLE, "Les Joueurs créent eux-mêmes les Équipes de cette Soirée.")
						.exception();
			}
			Equipe nouvelle = nouvelle(soireeId, nom, true);
			if (equipes.findBySoireeIdAndNomNormalise(soireeId, nouvelle.getNomNormalise()).isPresent()) {
				throw nomDejaPris().exception();
			}
			enregistrer(soireeId, nouvelle);
			vues.publier(soireeId, JOUEURS_MODIFIES);
			Accepte creee = new Accepte(EquipesControleur.ProjectionEquipe.de(nouvelle), Set.of(), "joueurs-modifies", 201);
			envois.enregistrer(envoi, creee, horloge.instant());
			return creee;
		}));
	}

	/** Rejoint une Équipe existante ; rejoindre la sienne ne change ni ne publie rien. */
	public void choisir(Acteur acteur, UUID soireeId, UUID equipeId) {
		verrous.executer(soireeId, () -> enTransaction(() -> {
			AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.JOUEUR);
			Soiree soiree = soireeEnEquipe(soireeId);
			Joueur joueur = joueurPresent(acteur, soiree);
			Equipe equipe = equipeDeLaSoiree(soireeId, equipeId);
			if (!equipe.getId().equals(joueur.getEquipeId())) {
				verifierChangementPermis(soiree, joueur);
				changer(soiree, joueur, equipe.getId());
			}
			return null;
		}));
	}

	/** Renomme une Équipe : l'Animateur ou un Joueur délégué EQUIPES, jusqu'à la fin de la Soirée (#343). */
	public Equipe renommer(Acteur acteur, UUID soireeId, UUID equipeId, String nom) {
		return verrous.executer(soireeId, () -> enTransaction(() -> {
			Soiree soiree = soireeGeree(acteur, soireeId);
			Equipe equipe = equipeDeLaSoiree(soireeId, equipeId);
			Equipe candidate = nouvelle(soireeId, nom);
			var homonyme = equipes.findBySoireeIdAndNomNormalise(soireeId, candidate.getNomNormalise());
			if (homonyme.isPresent() && !homonyme.get().getId().equals(equipeId)) {
				throw nomDejaPris().exception();
			}
			if (!candidate.getNom().equals(equipe.getNom()) && !filtre.estAcceptable(candidate.getNom())) {
				throw nomRefuse().exception();
			}
			if (equipe.renommer(candidate.getNom())) {
				sauver(equipe);
				vues.publier(soiree.getId(), JOUEURS_MODIFIES);
			}
			return equipe;
		}));
	}

	/**
	 * Supprime une Équipe : ses membres sont sans Équipe et en choisissent une de nouveau (#343). Une fois la Soirée
	 * lancée, une Équipe qui a des Points reste, pour que le Classement ne change pas.
	 */
	public void supprimer(Acteur acteur, UUID soireeId, UUID equipeId) {
		verrous.executer(soireeId, () -> enTransaction(() -> {
			Soiree soiree = soireeGeree(acteur, soireeId);
			equipeDeLaSoiree(soireeId, equipeId);
			// Le délégué se libérerait de son Équipe et dissoudrait celle de ses coéquipiers : l'Animateur en décide.
			if (acteur.type() == Acteur.Type.JOUEUR && joueurs.findById(acteur.identifiant())
					.filter(joueur -> equipeId.equals(joueur.getEquipeId())).isPresent()) {
				throw new Refuse(403, "ACCES_REFUSE", "L’Animateur seul supprime ta propre Équipe.").exception();
			}
			if (soiree.getEtat() == EtatSoiree.EN_COURS && aDesPoints(soireeId, equipeId)) {
				throw new Refuse(409, ETAT_INCOMPATIBLE,
						"Cette Équipe a des Points ; elle reste jusqu’à la fin de la Soirée.").exception();
			}
			// La base rend ses membres sans Équipe (on delete set null).
			equipes.deleteById(equipeId);
			equipes.flush();
			vues.publier(soireeId, JOUEURS_MODIFIES);
			return null;
		}));
	}

	/** Choisit qui crée les Équipes : l'Animateur seul, en préparation ou tant que la Soirée est ouverte (#343). */
	public void reglerCreation(Acteur acteur, UUID soireeId, CreationEquipes reglage) {
		verrous.executer(soireeId, () -> enTransaction(() -> {
			AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
			Soiree soiree = soireeEnEquipe(soireeId);
			if (soiree.getEtat() != EtatSoiree.PREPARATION && soiree.getEtat() != EtatSoiree.OUVERTE) {
				throw new Refuse(409, ETAT_INCOMPATIBLE,
						"Le réglage des Équipes se choisit en préparation ou tant que la Soirée est ouverte.").exception();
			}
			if (soiree.reglerCreationEquipes(reglage)) {
				soirees.saveAndFlush(soiree);
				vues.publier(soireeId, JOUEURS_MODIFIES);
			}
			return null;
		}));
	}


	private <T> T enTransaction(Supplier<T> action) {
		return transaction.execute(statut -> action.get());
	}

	/** Soirée en Format Équipe, verrouillée (409 en Format Solo). */
	private Soiree soireeEnEquipe(UUID soireeId) {
		Soiree soiree = soirees.verrouiller(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
		if (soiree.getFormat() != Format.EQUIPE) {
			throw new Refuse(409, ETAT_INCOMPATIBLE, "Les Équipes n’existent qu’en Format Équipe.").exception();
		}
		return soiree;
	}

	/** Gestion des Équipes : l'Animateur ou un Joueur délégué EQUIPES, dans une Soirée en Format Équipe non terminée. */
	private Soiree soireeGeree(Acteur acteur, UUID soireeId) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		pouvoirs.autoriser(acteur, Pouvoir.EQUIPES);
		Soiree soiree = soireeEnEquipe(soireeId);
		verifierGestionPossible(soiree);
		return soiree;
	}

	private static void verifierGestionPossible(Soiree soiree) {
		if (soiree.getEtat() == EtatSoiree.TERMINEE) {
			throw new Refuse(409, ETAT_INCOMPATIBLE, "La Soirée est terminée.").exception();
		}
	}

	/** Joueur présent, non exclu, d'une Soirée ouverte ou en cours. */
	private Joueur joueurPresent(Acteur acteur, Soiree soiree) {
		if (acteur.type() != Acteur.Type.JOUEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Cet accès ne permet pas cette opération.").exception();
		}
		if (!soiree.accepteLesArrivees()) {
			throw new Refuse(409, ETAT_INCOMPATIBLE,
					"Les Équipes se choisissent dans une Soirée ouverte ou en cours.").exception();
		}
		Joueur joueur = joueurs.findById(acteur.identifiant())
				.filter(trouve -> soiree.getId().equals(trouve.getSoireeId()) && !trouve.isExclu())
				.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Joueur introuvable.").exception());
		if (!joueur.peutJouer()) {
			throw new Refuse(409, "JOUEUR_AVERTI", "L'Animateur t'a demandé de changer de pseudo avant de continuer.")
					.exception();
		}
		return joueur;
	}

	private Equipe equipeDeLaSoiree(UUID soireeId, UUID equipeId) {
		return equipes.findById(equipeId).filter(trouvee -> soireeId.equals(trouvee.getSoireeId()))
				.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Équipe introuvable.").exception());
	}

	/** Une fois la Soirée lancée, l'Équipe d'un Joueur est figée : il n'aide jamais deux Équipes. */
	private static void verifierChangementPermis(Soiree soiree, Joueur joueur) {
		if (soiree.getEtat() == EtatSoiree.EN_COURS && joueur.getEquipeId() != null) {
			throw new Refuse(409, ETAT_INCOMPATIBLE, "Ton Équipe est figée depuis le lancement de la Soirée.")
					.exception();
		}
	}

	/**
	 * Le Joueur rejoint l'Équipe. Avant le lancement, l'Équipe qu'il quitte disparaît si elle a été créée par un Joueur
	 * et que plus aucun Joueur présent n'en est membre : des Équipes vides ne s'accumulent pas. Une Équipe préparée
	 * reste, même si le réglage a changé depuis.
	 */
	private void changer(Soiree soiree, Joueur joueur, UUID equipeId) {
		UUID quittee = joueur.getEquipeId();
		if (joueur.rejoindre(equipeId)) {
			joueurs.saveAndFlush(joueur);
			if (quittee != null && equipes.findById(quittee).filter(equipe -> !equipe.isPreparee()).isPresent()
					&& !joueurs.existsByEquipeIdAndExcluFalse(quittee)) {
				equipes.deleteById(quittee);
				equipes.flush();
			}
			vues.publier(soiree.getId(), JOUEURS_MODIFIES);
		}
	}

	/** Plafond, filtre et unicité du nom, puis enregistrement d'une nouvelle Équipe. */
	private void enregistrer(UUID soireeId, Equipe nouvelle) {
		if (equipes.countBySoireeId(soireeId) >= EQUIPES_MAX) {
			throw new Refuse(409, "LIMITE_ATTEINTE", "La Soirée compte déjà " + EQUIPES_MAX
					+ " Équipes : rejoins-en une.").exception();
		}
		if (!filtre.estAcceptable(nouvelle.getNom())) {
			throw nomRefuse().exception();
		}
		sauver(nouvelle);
	}

	private void sauver(Equipe equipe) {
		try {
			equipes.saveAndFlush(equipe);
		} catch (DataIntegrityViolationException refus) {
			if (ServiceSoiree.violeIndex(refus, INDEX_NOM)) {
				throw nomDejaPris().exception(refus);
			}
			throw refus;
		}
	}

	/**
	 * Points de cette Équipe dans les Manches de la Soirée : les Modes de jeu les attribuent à ses membres, exclus
	 * compris, et le Classement les lui compte (#344).
	 */
	private boolean aDesPoints(UUID soireeId, UUID equipeId) {
		Set<UUID> membres = joueurs.findBySoireeIdOrderByArriveLeAsc(soireeId).stream()
				.filter(joueur -> equipeId.equals(joueur.getEquipeId())).map(Joueur::getId)
				.collect(Collectors.toSet());
		return manches.deLaSoiree(soireeId).stream().flatMap(manche -> manche.getPoints().stream())
				.anyMatch(attribution -> membres.contains(attribution.concurrentId()));
	}

	private Equipe nouvelle(UUID soireeId, String nom) {
		return nouvelle(soireeId, nom, false);
	}

	private Equipe nouvelle(UUID soireeId, String nom, boolean preparee) {
		try {
			return new Equipe(soireeId, nom, horloge.instant(), preparee);
		} catch (PseudoInvalide invalide) {
			throw new Refuse(422, "DONNEES_INVALIDES", "Choisis un nom d’Équipe de 1 à 30 caractères.")
					.exception(invalide);
		}
	}

	private static Refuse nomRefuse() {
		return new Refuse(422, "NOM_REFUSE", "Ce nom d’Équipe n’est pas accepté. Choisis-en un autre.");
	}

	private static Refuse nomDejaPris() {
		return new Refuse(409, "NOM_DEJA_PRIS", "Ce nom d’Équipe est déjà pris dans la Soirée.");
	}

}
