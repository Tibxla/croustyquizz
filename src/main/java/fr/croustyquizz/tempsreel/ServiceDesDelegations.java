package fr.croustyquizz.tempsreel;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatDeSoiree;
import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.Pouvoir;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.passage.ParticipantsDePassage;
import fr.croustyquizz.soiree.ExclusionDeJoueur;

/**
 * Délégation (#67) : l'Animateur confie à un Joueur présent un ensemble de pouvoirs, qu'il modifie ou retire
 * à tout moment. Attribution et retrait passent par le verrou de la Soirée, comme le contrôle de
 * {@link ControleDesDelegations} : une commande déléguée qui tient ce verrou ne peut pas croiser un retrait.
 */
@Service
public class ServiceDesDelegations {
	static final String EVENEMENT = "delegation-modifiee";
	private static final Logger JOURNAL = LoggerFactory.getLogger(ServiceDesDelegations.class);
	private final DepotDeDelegations depot;
	private final ControleDesDelegations controle;
	private final EtatDeSoiree soirees;
	private final ParticipantsDePassage participants;
	private final PublicationDeVues publication;
	private final VerrousSoiree verrous;
	private final Horloge horloge;
	private final TransactionTemplate transaction;
	private final TransactionTemplate nouvelleTransaction;

	ServiceDesDelegations(DepotDeDelegations depot, ControleDesDelegations controle, EtatDeSoiree soirees,
			ParticipantsDePassage participants, PublicationDeVues publication, VerrousSoiree verrous, Horloge horloge,
			PlatformTransactionManager transactions) {
		this.depot = depot;
		this.controle = controle;
		this.soirees = soirees;
		this.participants = participants;
		this.publication = publication;
		this.verrous = verrous;
		this.horloge = horloge;
		transaction = new TransactionTemplate(transactions);
		nouvelleTransaction = new TransactionTemplate(transactions);
		nouvelleTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/** Remplace l'ensemble des pouvoirs du Joueur ; le même ensemble ne publie rien. */
	Delegation attribuer(Acteur acteur, UUID soireeId, UUID joueurId, Set<Pouvoir> pouvoirs) {
		verifierAnimateur(acteur, soireeId);
		return verrous.executer(soireeId, () -> enOubliantApres(soireeId, () -> transaction.execute(statut -> {
			if (!soirees.accepteLesDelegations(soireeId)) {
				verifierSoiree(soireeId);
				throw new Refuse(409, "ETAT_INCOMPATIBLE", "La Délégation demande une Soirée ouverte ou en cours.").exception();
			}
			String pseudo = participants.pseudos(soireeId).get(joueurId);
			if (pseudo == null) {
				throw joueurIntrouvable();
			}
			if (!depot.pouvoirs(soireeId, joueurId).equals(pouvoirs)) {
				depot.enregistrer(soireeId, joueurId, pouvoirs, horloge.maintenant());
				publier(soireeId, joueurId);
			}
			return new Delegation(joueurId, pseudo, List.copyOf(EnumSet.copyOf(pouvoirs)));
		})));
	}

	/** Retire la Délégation ; un Joueur sans Délégation n'entraîne aucune publication. */
	void retirer(Acteur acteur, UUID soireeId, UUID joueurId) {
		verifierAnimateur(acteur, soireeId);
		verrous.executer(soireeId, () -> enOubliantApres(soireeId, () -> {
			transaction.executeWithoutResult(statut -> {
				verifierSoiree(soireeId);
				if (depot.retirer(soireeId, joueurId)) {
					publier(soireeId, joueurId);
				} else if (!participants.estPresent(soireeId, joueurId)) {
					throw joueurIntrouvable();
				}
			});
			return null;
		}));
	}

	/**
	 * La Délégation vit avec la Soirée : la fin de Soirée l'efface. Ce cycle arrive après le commit de la vue
	 * finale, sous le verrou ; aucune erreur ne doit en ressortir, les lectures ignorant déjà une Soirée terminée.
	 */
	@EventListener
	public void effacerALaFin(CycleDeScene cycle) {
		if (!cycle.soireeTerminee()) {
			return;
		}
		try {
			enOubliantApres(cycle.soireeId(), () -> {
				nouvelleTransaction.executeWithoutResult(statut -> depot.effacer(cycle.soireeId()));
				return null;
			});
		} catch (RuntimeException erreur) {
			if (JOURNAL.isErrorEnabled()) {
				JOURNAL.error("Effacement des Délégations impossible pour la Soirée {}", cycle.soireeId(), erreur);
			}
		}
	}

	/**
	 * Un Joueur exclu perd sa Délégation (#11). Reçu dans la transaction de l'Exclusion, sous le verrou et avant la
	 * publication de ses vues : la Console ne montre plus la Délégation, et l'effacement suit le sort de l'Exclusion.
	 */
	@EventListener
	public void effacerALExclusion(ExclusionDeJoueur exclusion) {
		if (depot.retirer(exclusion.soireeId(), exclusion.joueurId())) {
			controle.oublier(exclusion.soireeId());
		}
	}

	/**
	 * Les vues relisent les Délégations modifiées : oubli avant la publication, qui les lit dans la transaction,
	 * puis de nouveau après, validée ou annulée, pour qu'aucune lecture non validée ne reste en mémoire.
	 */
	private <T> T enOubliantApres(UUID soireeId, Supplier<T> modification) {
		try {
			return modification.get();
		} finally {
			controle.oublier(soireeId);
		}
	}

	private void publier(UUID soireeId, UUID joueurId) {
		controle.oublier(soireeId);
		publication.publier(soireeId, Set.of(Destination.CONSOLE, Destination.joueur(joueurId)), EVENEMENT);
	}

	/** Animateur de la Soirée seulement : le contrôleur l'appelle aussi avant de lire le corps. */
	void verifierAnimateur(Acteur acteur, UUID soireeId) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		if (acteur.type() != Acteur.Type.ANIMATEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Seul l’Animateur attribue ou retire une Délégation.").exception();
		}
	}

	/** Seules les Soirées enregistrées ont de vrais Joueurs à qui confier un pouvoir. */
	private void verifierSoiree(UUID soireeId) {
		if (!soirees.estEnregistree(soireeId)) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Soirée introuvable.").exception();
		}
	}

	private static RuntimeException joueurIntrouvable() {
		return new Refuse(404, "RESSOURCE_INTROUVABLE", "Joueur introuvable.").exception();
	}

	/** Délégation d'un Joueur présent, pouvoirs dans l'ordre de l'énumération. */
	record Delegation(UUID joueurId, String pseudo, List<Pouvoir> pouvoirs) { }
}
