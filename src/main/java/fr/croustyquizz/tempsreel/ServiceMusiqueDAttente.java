package fr.croustyquizz.tempsreel;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.EtatDeSoiree;
import fr.croustyquizz.manche.Pouvoir;
import fr.croustyquizz.manche.PouvoirsDelegues;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.ResultatDeCommande;
import fr.croustyquizz.manche.SocleDeManche;

@Service
class ServiceMusiqueDAttente {
	private static final String MUSIQUE_MODIFIEE = "musique-attente-modifiee";
	private final DepotMusiqueDAttente depot;
	private final EtatDeSoiree etatDeSoiree;
	private final SocleDeManche socle;
	private final TransactionTemplate transaction;
	private final PouvoirsDelegues pouvoirs;

	ServiceMusiqueDAttente(DepotMusiqueDAttente depot, EtatDeSoiree etatDeSoiree, SocleDeManche socle,
			ObjectProvider<PouvoirsDelegues> pouvoirs) {
		this.pouvoirs = pouvoirs.getIfAvailable(() -> PouvoirsDelegues.ANIMATEUR_SEUL);
		this.depot = depot;
		this.etatDeSoiree = etatDeSoiree;
		this.socle = socle;
		this.transaction = new TransactionTemplate(socle.transactions());
		this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	ResultatDeCommande regler(Acteur acteur, MusiqueDAttenteControleur.Reglage reglage, EnvoiDeCommande envoi) {
		UUID soireeId = acteur.soireeId();
		return socle.verrous().executer(soireeId, () -> transaction.execute(statut -> {
			boolean libreService = socle.pilotage().estLibreService(soireeId);
			if (libreService) {
				AccesAuxVues.verifierPilotage(acteur, socle.pilotage(), true);
			} else {
				pouvoirs.autoriser(acteur, Pouvoir.MUSIQUE_ATTENTE);
			}
			if (libreService && acteur.type() == Acteur.Type.JOUEUR && (envoi == null || reglage.etatAttendu() == null)) {
				return new Refuse(400, "REQUETE_INVALIDE", "Indique l’état affiché de la musique et une clé d’envoi.");
			}
			if (envoi != null) {
				var precedent = socle.envois().retrouver(envoi);
				if (precedent != null) {
					return precedent;
				}
			}
			verifierSoiree(soireeId);
			var resultat = appliquer(acteur, reglage);
			if (envoi != null) {
				socle.envois().enregistrer(envoi, resultat, socle.horloge().maintenant());
			}
			return resultat;
		}));
	}

	private ResultatDeCommande appliquer(Acteur acteur, MusiqueDAttenteControleur.Reglage reglage) {
		UUID soireeId = acteur.soireeId();
		if (acteur.type() == Acteur.Type.JOUEUR && etatDeSoiree.estTerminee(soireeId)) {
			return new Refuse(409, "ETAT_INCOMPATIBLE", "La Soirée est terminée.");
		}
		var courant = depot.lire(soireeId);
		if (reglage.etatAttendu() != null && !reglage.etatAttendu().equals(courant.etat().name())) {
			return new Refuse(409, "COMMANDE_PERIMEE", "L’état de la musique a changé depuis l’affichage.");
		}
		var etat = MusiqueDAttente.Etat.valueOf(reglage.etat());
		var destinations = etat == courant.etat() ? Set.<Destination>of() : destinations(soireeId);
		var resultat = new Accepte(Map.of("etat", reglage.etat()), destinations, MUSIQUE_MODIFIEE);
		if (!destinations.isEmpty()) {
			depot.enregistrer(soireeId, new MusiqueDAttente(etat, courant.morceauxDisponibles()));
			socle.vues().publier(soireeId, resultat);
		}
		return resultat;
	}

	void signaler(UUID soireeId, boolean morceauxDisponibles) {
		socle.verrous().executer(soireeId, () -> {
			transaction.executeWithoutResult(statut -> {
				verifierSoiree(soireeId);
				var courant = depot.lire(soireeId);
				var musique = new MusiqueDAttente(courant.etat(), morceauxDisponibles);
				if (!courant.equals(musique)) {
					depot.enregistrer(soireeId, musique);
					socle.vues().publier(soireeId, Set.of(Destination.SALLE, Destination.CONSOLE), MUSIQUE_MODIFIEE);
				}
			});
			return null;
		});
	}

	private Set<Destination> destinations(UUID soireeId) {
		return socle.pilotage().estLibreService(soireeId)
				? Set.of(Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES)
				: Set.of(Destination.SALLE, Destination.CONSOLE);
	}

	private void verifierSoiree(UUID soireeId) {
		if (!etatDeSoiree.existe(soireeId)) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Soirée introuvable.").exception();
		}
	}
}
