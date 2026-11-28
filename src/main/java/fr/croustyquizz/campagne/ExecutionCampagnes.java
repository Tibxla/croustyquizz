package fr.croustyquizz.campagne;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Horloge;

@Service
class ExecutionCampagnes {
	private static final Logger JOURNAL = LoggerFactory.getLogger(ExecutionCampagnes.class);
	private static final List<Long> DELAIS_REPRISE_SECONDES = List.of(30L, 60L, 120L, 120L);

	private final DepotCampagnesSms depot;
	private final ContactsDuLieu contacts;
	private final EnvoiDeSms sms;
	private final Horloge horloge;
	private final TransactionTemplate transactions;

	ExecutionCampagnes(DepotCampagnesSms depot, ContactsDuLieu contacts, EnvoiDeSms sms, Horloge horloge,
			PlatformTransactionManager gestionnaire) {
		this.depot = depot;
		this.contacts = contacts;
		this.sms = sms;
		this.horloge = horloge;
		this.transactions = new TransactionTemplate(gestionnaire);
	}

	boolean executer(UUID id) {
		return depot.sousVerrouExecution(id, () -> executerSousVerrou(id));
	}

	private void executerSousVerrou(UUID id) {
		try {
			while (!Thread.currentThread().isInterrupted()
					&& Boolean.TRUE.equals(transactions.execute(transaction -> traiterUnContact(id)))) {
				// Chaque résultat est validé avant de traiter le Contact suivant.
			}
		} catch (RuntimeException panne) {
			JOURNAL.warn("Exécution interrompue pour la Campagne SMS {}", id, panne);
			transactions.executeWithoutResult(transaction -> reporterApresErreur(id));
		}
	}

	private void reporterApresErreur(UUID id) {
		var plan = depot.verrouiller(id);
		Instant maintenant = horloge.maintenant();
		if (!plan.aTraiter(maintenant)) {
			return;
		}
		int erreurs = plan.erreursExecution();
		if (erreurs >= DELAIS_REPRISE_SECONDES.size()) {
			depot.enregistrerErreurExecution(id, CampagneSms.Etat.ECHOUEE, plan.envoiPrevuLe());
		} else {
			Instant reprise = CreneauxSms.prochain(maintenant.plusSeconds(DELAIS_REPRISE_SECONDES.get(erreurs)));
			depot.enregistrerErreurExecution(id, plan.etat(), reprise);
		}
	}

	private boolean traiterUnContact(UUID id) {
		var plan = depot.verrouiller(id);
		Instant maintenant = horloge.maintenant();
		if (!plan.aTraiter(maintenant)) {
			return false;
		}
		var contactId = depot.prochainContact(id);
		if (contactId.isEmpty()) {
			depot.changerEtat(id, CampagneSms.Etat.TERMINEE);
			return false;
		}
		if (reporterHorsCreneau(id, maintenant)) {
			return false;
		}
		var contact = contacts.eligible(plan.lieuId(), contactId.get());
		Instant tentative = horloge.maintenant();
		if (reporterHorsCreneau(id, tentative)) {
			return false;
		}
		if (plan.etat() == CampagneSms.Etat.PROGRAMMEE) {
			depot.changerEtat(id, CampagneSms.Etat.EN_COURS);
		}
		if (contact.isPresent()) {
			var resultat = envoyer(plan.texte(), contact.get());
			depot.enregistrer(id, contactId.get(), resultat, tentative);
		} else {
			depot.ecarter(id, contactId.get());
		}
		if (plan.erreursExecution() > 0) {
			depot.reinitialiserErreursExecution(id);
		}
		return true;
	}

	private boolean reporterHorsCreneau(UUID id, Instant instant) {
		Instant prochainCreneau = CreneauxSms.prochain(instant);
		if (!prochainCreneau.isAfter(instant)) {
			return false;
		}
		depot.reporter(id, prochainCreneau);
		return true;
	}

	private EnvoiDeSms.Resultat envoyer(String texte, ContactsDuLieu.Contact contact) {
		String complet;
		try {
			complet = TexteSms.preparer(texte, contact.lienDeDesinscription());
		} catch (IllegalArgumentException invalide) {
			return new EnvoiDeSms.Echec(invalide.getMessage());
		}
		try {
			return sms.envoyer(complet, contact.numeroInternational());
		} catch (RuntimeException erreur) {
			return new EnvoiDeSms.Echec("L’envoi du SMS n’a pas pu être confirmé.");
		}
	}
}
