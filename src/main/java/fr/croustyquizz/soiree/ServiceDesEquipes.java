package fr.croustyquizz.soiree;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import fr.croustyquizz.tempsreel.PublicationDeVues;
import fr.croustyquizz.tempsreel.VerrousSoiree;

/**
 * Choix de l'Équipe par le Joueur en Format Équipe (#342, ADR 0015). Le Joueur crée une Équipe ou en rejoint une
 * à son arrivée, et en change librement tant que la Soirée est ouverte ; une fois la Soirée lancée, son Équipe est
 * figée, et un retardataire sans Équipe en choisit une, puis la sienne est figée à son tour. Chaque changement passe
 * par le verrou de la Soirée et republie la liste des Joueurs aux trois destinations.
 */
@Service
public class ServiceDesEquipes {

	/** Index qui garantit qu'un nom ne désigne qu'une Équipe dans une Soirée. */
	static final String INDEX_NOM = "equipe_nom_par_soiree";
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

	ServiceDesEquipes(DepotDeSoirees soirees, DepotDeJoueurs joueurs, DepotDEquipes equipes, FiltreDePseudos filtre,
			Clock horloge, VerrousSoiree verrous, PublicationDeVues vues, PlatformTransactionManager transactions) {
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
	 * Crée une Équipe dont le Joueur devient membre. Recréer le nom de son Équipe rend celle-ci sans rien changer :
	 * un envoi répété n'échoue pas.
	 */
	public Creation creer(Acteur acteur, UUID soireeId, String nom) {
		return verrous.executer(soireeId, () -> enTransaction(() -> {
			Joueur joueur = joueurQuiChoisit(acteur, soireeId);
			Equipe nouvelle = nouvelle(soireeId, nom);
			var homonyme = equipes.findBySoireeIdAndNomNormalise(soireeId, nouvelle.getNomNormalise());
			if (homonyme.isPresent()) {
				if (homonyme.get().getId().equals(joueur.getEquipeId())) {
					return new Creation(homonyme.get(), false);
				}
				throw nomDejaPris().exception();
			}
			verifierChangementPermis(soireeId, joueur);
			if (equipes.countBySoireeId(soireeId) >= EQUIPES_MAX) {
				throw new Refuse(409, "LIMITE_ATTEINTE", "La Soirée compte déjà " + EQUIPES_MAX
						+ " Équipes : rejoins-en une.").exception();
			}
			if (!filtre.estAcceptable(nouvelle.getNom())) {
				throw new Refuse(422, "NOM_REFUSE", "Ce nom d’Équipe n’est pas accepté. Choisis-en un autre.").exception();
			}
			try {
				equipes.saveAndFlush(nouvelle);
			} catch (DataIntegrityViolationException refus) {
				if (ServiceSoiree.violeIndex(refus, INDEX_NOM)) {
					throw nomDejaPris().exception(refus);
				}
				throw refus;
			}
			changer(soireeId, joueur, nouvelle.getId());
			return new Creation(nouvelle, true);
		}));
	}

	/** Rejoint une Équipe existante ; rejoindre la sienne ne change ni ne publie rien. */
	public void choisir(Acteur acteur, UUID soireeId, UUID equipeId) {
		verrous.executer(soireeId, () -> enTransaction(() -> {
			Joueur joueur = joueurQuiChoisit(acteur, soireeId);
			Equipe equipe = equipes.findById(equipeId).filter(trouvee -> soireeId.equals(trouvee.getSoireeId()))
					.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Équipe introuvable.").exception());
			if (!equipe.getId().equals(joueur.getEquipeId())) {
				verifierChangementPermis(soireeId, joueur);
				changer(soireeId, joueur, equipe.getId());
			}
			return null;
		}));
	}

	private <T> T enTransaction(Supplier<T> action) {
		return transaction.execute(statut -> action.get());
	}

	/** Joueur présent d'une Soirée ouverte ou en cours, en Format Équipe. */
	private Joueur joueurQuiChoisit(Acteur acteur, UUID soireeId) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.JOUEUR);
		Soiree soiree = soirees.verrouiller(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
		if (soiree.getFormat() != Format.EQUIPE || !soiree.accepteLesArrivees()) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE",
					"Les Équipes se choisissent dans une Soirée en Format Équipe, ouverte ou en cours.").exception();
		}
		return joueurs.findById(acteur.identifiant())
				.filter(trouve -> soireeId.equals(trouve.getSoireeId()) && !trouve.isExclu())
				.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Joueur introuvable.").exception());
	}

	/** Une fois la Soirée lancée, l'Équipe d'un Joueur est figée : il n'aide jamais deux Équipes. */
	private void verifierChangementPermis(UUID soireeId, Joueur joueur) {
		Soiree soiree = soirees.findById(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
		if (soiree.getEtat() == EtatSoiree.EN_COURS && joueur.getEquipeId() != null) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE", "Ton Équipe est figée depuis le lancement de la Soirée.")
					.exception();
		}
	}

	/**
	 * Le Joueur rejoint l'Équipe. Avant le lancement, l'Équipe qu'il quitte disparaît si plus aucun Joueur présent
	 * n'en est membre : des Équipes vides ne s'accumulent pas.
	 */
	private void changer(UUID soireeId, Joueur joueur, UUID equipeId) {
		UUID quittee = joueur.getEquipeId();
		if (joueur.rejoindre(equipeId)) {
			joueurs.saveAndFlush(joueur);
			if (quittee != null && !joueurs.existsByEquipeIdAndExcluFalse(quittee)) {
				equipes.deleteById(quittee);
				equipes.flush();
			}
			vues.publier(soireeId, JOUEURS_MODIFIES);
		}
	}

	private Equipe nouvelle(UUID soireeId, String nom) {
		try {
			return new Equipe(soireeId, nom, horloge.instant());
		} catch (PseudoInvalide invalide) {
			throw new Refuse(422, "DONNEES_INVALIDES", "Choisis un nom d’Équipe de 1 à 30 caractères.")
					.exception(invalide);
		}
	}

	private static Refuse nomDejaPris() {
		return new Refuse(409, "NOM_DEJA_PRIS", "Ce nom d’Équipe est déjà pris dans la Soirée.");
	}

}
