package fr.croustyquizz.soiree;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.PublicationDeVues;
import fr.croustyquizz.tempsreel.VerrousSoiree;

/**
 * Création et ouverture des Soirées, arrivée des Joueurs. Les contrôleurs HTTP
 * et le serveur MCP passent par ce service et appliquent donc les mêmes règles.
 */
@Service
public class ServiceSoiree {

	/**
	 * Avec 32^6 codes possibles, une collision est déjà rare ; plusieurs de suite
	 * signaleraient un problème plutôt que de la malchance.
	 */
	static final int ESSAIS_DE_CODE = 20;

	/** Index qui garantit qu'un code ne désigne qu'une Soirée qu'on peut rejoindre. */
	static final String INDEX_CODE_ACTIF = "soiree_code_acces_actif";
	private static final Accepte SOIREE_OUVERTE = new Accepte(null, Set.of(Destination.CONSOLE, Destination.SALLE), "soiree-ouverte");
	private static final Accepte JOUEURS_MODIFIES = new Accepte(null,
			Set.of(Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES), "joueurs-modifies");

	/** Index qui garantit qu'un pseudo ne désigne qu'un Joueur dans une Soirée. */
	static final String INDEX_PSEUDO = "joueur_pseudo_par_soiree";

	private final DepotDeSoirees depotDeSoirees;
	private final DepotDeJoueurs depotDeJoueurs;
	private final Clock horloge;
	private final TirageDeCode tirage;
	private final FiltreDePseudos filtre;
	private final TransactionTemplate nouvelleTransaction;
	private final VerrousSoiree verrous;
	private final PublicationDeVues vues;
	private final ServiceSalles salles;
	private final SecureRandom hasard = new SecureRandom();

	ServiceSoiree(DepotDeSoirees depotDeSoirees, DepotDeJoueurs depotDeJoueurs, Clock horloge, TirageDeCode tirage,
			FiltreDePseudos filtre, PlatformTransactionManager transactions, VerrousSoiree verrous,
			PublicationDeVues vues, ServiceSalles salles) {
		this.depotDeSoirees = depotDeSoirees;
		this.depotDeJoueurs = depotDeJoueurs;
		this.horloge = horloge;
		this.tirage = tirage;
		this.filtre = filtre;
		this.verrous = verrous;
		this.vues = vues;
		this.salles = salles;
		this.nouvelleTransaction = new TransactionTemplate(transactions);
		this.nouvelleTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/**
	 * Crée une Soirée en Préparation, sans code d'accès.
	 *
	 * @throws TitreInvalide si le titre est absent, vide ou trop long
	 */
	@Transactional
	public Soiree creer(String titre, Format format, Pilotage pilotage) {
		return creer(titre, format, pilotage, null);
	}

	@Transactional
	public Soiree creer(String titre, Format format, Pilotage pilotage, UUID lieuId) {
		return creer(titre, format, pilotage, lieuId, null);
	}

	@Transactional
	Soiree creer(String titre, Format format, Pilotage pilotage, UUID lieuId, UUID salleId) {
		return creer(titre, format, pilotage, lieuId, salleId, null, horloge.instant());
	}

	@Transactional
	Soiree creer(String titre, Format format, Pilotage pilotage, UUID lieuId, UUID salleId, Instant heureFin,
			Instant maintenant) {
		return creer(titre, format, pilotage, lieuId, salleId, heureFin, maintenant, null);
	}

	/** Création sans heure de fin, avec le réglage de création des Équipes (#343). */
	@Transactional
	Soiree creer(String titre, Format format, Pilotage pilotage, UUID lieuId, UUID salleId,
			CreationEquipes creationEquipes) {
		return creer(titre, format, pilotage, lieuId, salleId, null, horloge.instant(), creationEquipes);
	}

	/**
	 * Le réglage de création des Équipes (#343) s'écrit dans la même transaction que la Soirée : il n'a de sens qu'en
	 * Format Équipe, et nul vaut JOUEURS.
	 */
	@Transactional
	Soiree creer(String titre, Format format, Pilotage pilotage, UUID lieuId, UUID salleId, Instant heureFin,
			Instant maintenant, CreationEquipes creationEquipes) {
		Salle salle = lieuId == null ? null : salles.choisir(lieuId, salleId);
		Soiree soiree = new Soiree(titre, format, pilotage, maintenant, lieuId, salle);
		if (heureFin != null) {
			soiree.fixerHeureDeFin(heureFin, maintenant);
		}
		if (creationEquipes != null && format == Format.EQUIPE) {
			soiree.reglerCreationEquipes(creationEquipes);
		}
		return depotDeSoirees.save(soiree);
	}

	/** @throws SoireeIntrouvable si aucune Soirée ne porte cet identifiant */
	@Transactional(readOnly = true)
	public Soiree consulter(UUID soireeId) {
		return depotDeSoirees.findById(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
	}

	/** Soirées du Lieu, passées et à venir, de la plus récemment créée à la plus ancienne. */
	@Transactional(readOnly = true)
	public List<Soiree> duLieu(UUID lieuId) {
		return depotDeSoirees.findByLieuIdOrderByCreeeLeDescIdDesc(lieuId);
	}

	/** Distingue une Soirée enregistrée d'une Soirée fictive de démonstration. */
	@Transactional(readOnly = true)
	public boolean estEnregistree(UUID soireeId) {
		return depotDeSoirees.existsById(soireeId);
	}

	/**
	 * Ouvre la Soirée avec un code d'accès libre. Répéter l'ouverture d'une Soirée
	 * déjà ouverte la renvoie telle quelle, avec le même code.
	 * <p>
	 * L'index {@value #INDEX_CODE_ACTIF} est seul juge de l'unicité du code : un
	 * code déjà pris par une autre Soirée, même ouverte au même instant, fait
	 * échouer l'essai, et l'ouverture est retentée avec un nouveau tirage. Chaque
	 * essai a sa propre transaction, car PostgreSQL abandonne une transaction
	 * après une violation de contrainte : l'appeler hors de toute transaction.
	 *
	 * @throws SoireeIntrouvable si aucune Soirée ne porte cet identifiant
	 * @throws SoireeDejaLancee  si la Soirée est en cours ou terminée
	 */
	public Soiree ouvrir(UUID soireeId) {
		return verrous.executer(soireeId, () -> {
			Ouverture ouverture = enregistrerOuverture(soireeId);
			if (ouverture.nouvelle()) {
				vues.publier(soireeId, SOIREE_OUVERTE);
			}
			return ouverture.soiree();
		});
	}

	private Ouverture enregistrerOuverture(UUID soireeId) {
		for (int essai = 1; essai <= ESSAIS_DE_CODE; essai++) {
			try {
				return nouvelleTransaction.execute(statut -> ouvrirAvecUnTirage(soireeId));
			} catch (DataIntegrityViolationException refus) {
				if (!violeIndex(refus, INDEX_CODE_ACTIF)) {
					throw refus;
				}
			}
		}
		throw new AucunCodeLibre(ESSAIS_DE_CODE);
	}

	private Ouverture ouvrirAvecUnTirage(UUID soireeId) {
		// Le verrou sérialise les ouvertures d'une même Soirée : la seconde la trouve ouverte et garde son code.
		Soiree soiree = depotDeSoirees.verrouiller(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
		if (soiree.getEtat() == EtatSoiree.PREPARATION) {
			if (soiree.getSalle() != null) {
				salles.verifierPourOuverture(soiree.getLieuId(), soiree.getSalle());
			}
			soiree.ouvrir(tirage.tirer(), horloge.instant());
			// Écrit maintenant, pour qu'une collision lève ici une exception traduite par Spring.
			depotDeSoirees.flush();
			return new Ouverture(soiree, true);
		}
		soiree.ouvrir(soiree.getCodeAcces(), horloge.instant());
		return new Ouverture(soiree, false);
	}

	private record Ouverture(Soiree soiree, boolean nouvelle) { }

	static boolean violeIndex(Throwable refus, String index) {
		for (Throwable cause = refus; cause != null; cause = cause.getCause()) {
			if (cause instanceof ConstraintViolationException violation
					&& index.equals(violation.getConstraintName())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Joueurs de la Soirée, du premier arrivé au dernier.
	 *
	 * @throws SoireeIntrouvable si aucune Soirée ne porte cet identifiant
	 */
	@Transactional(readOnly = true)
	public List<Joueur> joueurs(UUID soireeId) {
		if (!depotDeSoirees.existsById(soireeId)) {
			throw new SoireeIntrouvable(soireeId);
		}
		return depotDeJoueurs.findBySoireeIdOrderByArriveLeAsc(soireeId);
	}

	/**
	 * Fait arriver un Joueur dans la Soirée ouverte ou en cours qui porte ce code.
	 * <p>
	 * L'index {@value #INDEX_PSEUDO} garantit l'unicité du pseudo, même entre deux
	 * arrivées simultanées ; la vérification préalable évite seulement d'aller
	 * jusqu'à l'erreur de la base dans le cas courant.
	 *
	 * @param saisieDuCode code tel que tapé ou lu dans le QR code ; casse et espaces sont tolérés
	 * @throws CodeAccesInvalide si aucune Soirée à rejoindre ne porte ce code
	 * @throws PseudoInvalide    si le pseudo est absent, vide ou trop long
	 * @throws PseudoRefuse      si le filtre de pseudos l'écarte
	 * @throws PseudoDejaPris    si un Joueur de la Soirée le porte déjà, même parti ou exclu
	 */
	public ArriveeDeJoueur rejoindre(String saisieDuCode, String pseudo) {
		return rejoindre(saisieDuCode, pseudo, null);
	}

	/**
	 * Arrivée depuis une Manette qui garde le jeton d'un Joueur précédent pour cette Soirée (#11) : s'il désigne un
	 * Joueur exclu de la Soirée du code, l'arrivée est refusée, quel que soit le pseudo. Tout autre jeton est ignoré.
	 *
	 * @param jetonGarde jeton de reconnexion conservé par la Manette, ou {@code null}
	 * @throws JoueurExclu si ce jeton désigne un Joueur exclu de cette Soirée
	 */
	public ArriveeDeJoueur rejoindre(String saisieDuCode, String pseudo, String jetonGarde) {
		String code = CodeAcces.normaliser(saisieDuCode).orElseThrow(CodeAccesInvalide::new);
		UUID soireeId = depotDeSoirees.findByCodeAccesAndEtatIn(code, EtatSoiree.AVEC_CODE_ACTIF)
				.map(Soiree::getId)
				.orElseThrow(CodeAccesInvalide::new);
		return verrous.executer(soireeId, () -> nouvelleTransaction.execute(statut -> {
			// La Soirée a pu se terminer pendant l'attente du verrou.
			Soiree soiree = depotDeSoirees.verrouiller(soireeId)
					.filter(Soiree::accepteLesArrivees)
					.filter(active -> code.equals(active.getCodeAcces()))
					.orElseThrow(CodeAccesInvalide::new);
			if (jetonGarde != null && Secrets.aLaForme(jetonGarde)) {
				Optional<Joueur> precedent = depotDeJoueurs.findByEmpreinteJeton(Secrets.empreinte(jetonGarde))
						.filter(trouve -> soireeId.equals(trouve.getSoireeId()));
				if (precedent.filter(Joueur::isExclu).isPresent()) {
					throw new JoueurExclu();
				}
				if (precedent.filter(Joueur::isAverti).isPresent()) {
					throw new Refuse(409, "JOUEUR_AVERTI",
							"L'Animateur t'a demandé de changer de pseudo avant de continuer.").exception();
				}
			}
			ArriveeDeJoueur arrivee = enregistrerArrivee(soiree, pseudo);
			vues.publier(soireeId, JOUEURS_MODIFIES);
			return arrivee;
		}));
	}

	private ArriveeDeJoueur enregistrerArrivee(Soiree soiree, String pseudo) {
		JetonDeReconnexion jeton = JetonDeReconnexion.generer(hasard);
		Joueur joueur = new Joueur(soiree.getId(), pseudo, jeton, horloge.instant());
		if (!filtre.estAcceptable(joueur.getPseudo())) {
			throw new PseudoRefuse();
		}
		if (depotDeJoueurs.existsBySoireeIdAndPseudoNormalise(soiree.getId(), joueur.getPseudoNormalise())) {
			throw new PseudoDejaPris();
		}
		try {
			depotDeJoueurs.saveAndFlush(joueur);
		} catch (DataIntegrityViolationException refus) {
			if (violeIndex(refus, INDEX_PSEUDO)) {
				throw new PseudoDejaPris(refus);
			}
			throw refus;
		}
		return new ArriveeDeJoueur(joueur, jeton, soiree);
	}

}
