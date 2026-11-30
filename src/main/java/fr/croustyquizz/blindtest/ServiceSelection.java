package fr.croustyquizz.blindtest;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.ManchePersistante;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.SocleDeManche;
import fr.croustyquizz.soiree.EtatSoiree;
import fr.croustyquizz.soiree.ServiceSoiree;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sélection composée par l'Animateur depuis le catalogue (ADR 0009, point 1, #295). Le catalogue est consulté hors du
 * verrou de la Soirée ; la Sélection et son nombre de Morceaux s'écrivent ensuite sous le verrou, après avoir revérifié
 * que la Manche peut encore changer.
 */
public class ServiceSelection {

	private static final Accepte PROGRAMME_MODIFIE = new Accepte(null, Set.of(Destination.CONSOLE), "programme-modifie");

	private final SocleDeManche socle;
	private final ServiceSoiree soirees;
	private final PersistanceBlindTestJpa persistance;
	private final CatalogueMusical catalogue;
	private final CompositionDeSelection composition;
	private final TransactionTemplate transaction;
	private final TransactionTemplate lecture;

	public ServiceSelection(SocleDeManche socle, ServiceSoiree soirees, PersistanceBlindTestJpa persistance,
			CatalogueMusical catalogue) {
		this.socle = socle;
		this.soirees = soirees;
		this.persistance = persistance;
		this.catalogue = catalogue;
		this.composition = new CompositionDeSelection(catalogue);
		this.transaction = new TransactionTemplate(socle.transactions());
		this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.lecture = new TransactionTemplate(socle.transactions());
		this.lecture.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.lecture.setReadOnly(true);
	}

	/** Au plus 20 Morceaux qui ont un extrait ; une recherche sans lettre ni chiffre est refusée. */
	public List<Morceau> rechercher(UUID soireeId, UUID mancheId, String recherche) {
		String nettoyee = CompositionDeSelection.nettoyerRecherche(recherche).orElseThrow(() -> new Refuse(400,
				"REQUETE_INVALIDE", "Tape au moins une lettre ou un chiffre, en 120 caractères au plus.").exception());
		lire(() -> verifierModifiable(soireeId, mancheComposee(soireeId, mancheId)));
		return consulter(() -> catalogue.rechercher(nettoyee, CompositionDeSelection.RESULTATS_MAX));
	}

	/**
	 * Remplace la Sélection d'un bloc, dans l'ordre joué, et tient le nombre de Morceaux des réglages à jour. Sous le
	 * verrou, une liste identique à la Sélection courante la rend telle quelle, sans écriture ni publication ; sinon la
	 * version relue par la Console doit être la courante (409 COMMANDE_PERIMEE), pour qu'un second onglet ou un envoi
	 * rejoué en retard n'écrase pas un changement plus récent.
	 */
	public SelectionVersionnee composer(UUID soireeId, UUID mancheId, long version, List<Long> idsDeezer) {
		List<Morceau> connus = lire(() -> {
			verifierModifiable(soireeId, mancheComposee(soireeId, mancheId));
			return persistance.de(mancheId);
		});
		List<Morceau> selection = consulter(() -> {
			try {
				return composition.composer(idsDeezer, connus);
			} catch (SelectionInvalide | IllegalArgumentException erreur) {
				// Plus de 50 Morceaux ou un doublon : l'Assistant peut l'envoyer, le contrat HTTP l'écarte avant (#368).
				throw new Refuse(422, "SELECTION_INVALIDE", erreur.getMessage()).exception(erreur);
			}
		});
		return socle.verrous().executer(soireeId, () -> transaction.execute(statut -> {
			ManchePersistante manche = mancheComposee(soireeId, mancheId);
			verifierModifiable(soireeId, manche);
			List<Morceau> courante = persistance.de(mancheId);
			int actuelle = persistance.versionSelection(mancheId);
			if (courante.stream().map(Morceau::idDeezer).toList().equals(idsDeezer)) {
				return new SelectionVersionnee(actuelle, courante);
			}
			if (version != actuelle) {
				throw new Refuse(409, "COMMANDE_PERIMEE",
						"La Sélection a changé depuis ta dernière lecture. Relis-la avant de la modifier.").exception();
			}
			persistance.remplacerSelection(mancheId, selection);
			manche.changerReglages(socle.json().writeValueAsString(ReglagesBlindTest.composee(selection.size())),
					socle.horloge().maintenant());
			socle.vues().publier(soireeId, PROGRAMME_MODIFIE);
			return new SelectionVersionnee(actuelle + 1, selection);
		}));
	}

	/** Sélection relue par la Console, à tout moment, avec la version à renvoyer au prochain remplacement. */
	public SelectionVersionnee selection(UUID soireeId, UUID mancheId) {
		return lire(() -> {
			mancheComposee(soireeId, mancheId);
			return new SelectionVersionnee(persistance.versionSelection(mancheId), persistance.de(mancheId));
		});
	}

	/** Sélection et version sur laquelle la Console décidera son prochain remplacement. */
	public record SelectionVersionnee(int version, List<Morceau> morceaux) {
	}

	private <T> T lire(Supplier<T> lecteur) {
		return lecture.execute(statut -> lecteur.get());
	}

	private void lire(Runnable verification) {
		lecture.executeWithoutResult(statut -> verification.run());
	}

	private static <T> T consulter(Supplier<T> appel) {
		try {
			return appel.get();
		} catch (SourceMusicaleIndisponible erreur) {
			throw new Refuse(503, "SOURCE_MUSICALE_INDISPONIBLE",
					"Le catalogue musical ne répond pas. Réessaie dans un instant.").exception(erreur);
		}
	}

	/** La Manche de cette Soirée, si c'est un Blind test sur une Sélection composée. */
	private ManchePersistante mancheComposee(UUID soireeId, UUID mancheId) {
		ManchePersistante manche = socle.depot().charger(mancheId);
		if (manche == null || !manche.getSoireeId().equals(soireeId)) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Manche introuvable.").exception();
		}
		if (manche.getMode() != ModeDeJeu.BLIND_TEST
				|| !socle.json().readValue(manche.getReglages(), ReglagesBlindTest.class).source().estComposee()) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE",
					"Seule une Manche de Blind test sur une Sélection composée se compose Morceau par Morceau.").exception();
		}
		return manche;
	}

	private void verifierModifiable(UUID soireeId, ManchePersistante manche) {
		EtatSoiree etat = soirees.consulter(soireeId).getEtat();
		if (etat != EtatSoiree.PREPARATION && etat != EtatSoiree.OUVERTE || manche.getEtat() != EtatManche.PRETE) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE", "La Soirée a commencé. Sa Sélection est figée.").exception();
		}
	}

}
