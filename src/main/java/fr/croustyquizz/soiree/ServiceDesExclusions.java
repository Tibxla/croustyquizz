package fr.croustyquizz.soiree;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.RegistreServicesDeManche;
import fr.croustyquizz.tempsreel.PublicationDeVues;
import fr.croustyquizz.tempsreel.VerrousSoiree;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Exclusion d'un Joueur par l'Animateur (#11). Sous le verrou de la Soirée, une transaction marque le Joueur exclu,
 * publie {@link ExclusionDeJoueur} (la Délégation s'efface avec elle, les connexions de la Manette se ferment après
 * le commit) et republie la liste des Joueurs. Puis, toujours sous le verrou, le Départ retire le Joueur des Manches
 * actives : l'Exclusion est déjà validée, un échec à ce stade ne l'annule pas, et une Exclusion répétée relance
 * ce retrait.
 */
@Service
public class ServiceDesExclusions {

	private static final Accepte JOUEURS_MODIFIES = new Accepte(null,
			Set.of(Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES), "joueurs-modifies");

	private final DepotDeSoirees soirees;
	private final DepotDeJoueurs joueurs;
	private final VerrousSoiree verrous;
	private final PublicationDeVues vues;
	private final ApplicationEventPublisher evenements;
	private final RegistreServicesDeManche manches;
	private final TransactionTemplate transaction;
	private final DepotDEquipes equipes;
	private final JdbcClient sql;

	ServiceDesExclusions(DepotDeSoirees soirees, DepotDeJoueurs joueurs, VerrousSoiree verrous, PublicationDeVues vues,
			ApplicationEventPublisher evenements, RegistreServicesDeManche manches, PlatformTransactionManager transactions,
			DepotDEquipes equipes, JdbcClient sql) {
		this.equipes = equipes;
		this.soirees = soirees;
		this.joueurs = joueurs;
		this.verrous = verrous;
		this.vues = vues;
		this.evenements = evenements;
		this.manches = manches;
		this.sql = sql;
		transaction = new TransactionTemplate(transactions);
		transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	/**
	 * Exclut le Joueur de la Soirée. Exclure un Joueur déjà exclu ne change ni ne publie rien, mais relance son retrait
	 * des Manches.
	 *
	 * @throws fr.croustyquizz.manche.RefusDeCommande 404 pour une Soirée inconnue ou un Joueur d'une autre Soirée,
	 *                                                409 hors d'une Soirée ouverte ou en cours
	 */
	public void exclure(UUID soireeId, UUID joueurId) {
		verrous.executer(soireeId, () -> {
			transaction.executeWithoutResult(statut -> {
				Soiree soiree = soirees.verrouiller(soireeId)
						.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Soirée introuvable.").exception());
				Joueur joueur = joueurs.findById(joueurId).filter(trouve -> soireeId.equals(trouve.getSoireeId()))
						.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Joueur introuvable.").exception());
				if (!soiree.accepteLesArrivees()) {
					throw new Refuse(409, "ETAT_INCOMPATIBLE",
							"Seule une Soirée ouverte ou en cours permet d’exclure un Joueur.").exception();
				}
				UUID quittee = joueur.getEquipeId();
				if (joueur.exclure()) {
					joueurs.saveAndFlush(joueur);
					sql.sql("delete from signalement_joueur where soiree_id = ? and (cible_id = ? or auteur_id = ?)")
							.params(soireeId, joueurId, joueurId).update();
					// Avant le lancement, l'Équipe qu'il laisse sans membre disparaît, comme à un changement d'Équipe ;
					// après, elle reste, avec ses Points (ADR 0015).
					if (quittee != null && soiree.getEtat() == EtatSoiree.OUVERTE
							&& equipes.findById(quittee).filter(equipe -> !equipe.isPreparee()).isPresent()
							&& !joueurs.existsByEquipeIdAndExcluFalse(quittee)) {
						equipes.deleteById(quittee);
						equipes.flush();
					}
					evenements.publishEvent(new ExclusionDeJoueur(soireeId, joueurId));
					vues.publier(soireeId, JOUEURS_MODIFIES);
				}
			});
			// Relancé à chaque Exclusion, même répétée : si le retrait a échoué après un premier commit, un nouvel essai
			// le refait. Il est idempotent, et ne publie que si une File change.
			manches.retirerJoueurParti(soireeId, joueurId);
			return null;
		});
	}

}
