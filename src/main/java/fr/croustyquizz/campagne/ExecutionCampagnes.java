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

	private record Tentative(String texte, ContactsDuLieu.Contact contact) { }

	private record Etape(boolean continuer, Tentative tentative) {
		private static final Etape ARRET = new Etape(false, null);
		private static final Etape CONTACT_ECARTE = new Etape(true, null);
	}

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
			traiterContacts(id);
		} catch (RuntimeException panne) {
			JOURNAL.warn("Exécution interrompue pour la Campagne SMS {}", id, panne);
			transactions.executeWithoutResult(transaction -> reporterApresErreur(id));
		}
	}

	private void traiterContacts(UUID id) {
		boolean reprise = true;
		while (!Thread.currentThread().isInterrupted()) {
			var etape = preparerDansTransaction(id, reprise);
			if (!etape.continuer() || Thread.currentThread().isInterrupted()) {
				return;
			}
			var tentative = etape.tentative();
			if (tentative != null) {
				// La tentative est validée avant l’appel au prestataire, qui s’exécute hors transaction.
				var resultat = envoyer(tentative.texte(), tentative.contact());
				transactions.executeWithoutResult(transaction -> {
					depot.enregistrer(id, tentative.contact().id(), resultat);
					// Un Contact traité interrompt la série d’erreurs d’exécution.
					depot.reinitialiserErreursExecution(id);
				});
			}
			reprise = false;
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
			depot.classerTentativesInterrompues(id);
			depot.enregistrerErreurExecution(id, CampagneSms.Etat.ECHOUEE, plan.envoiPrevuLe());
		} else {
			Instant reprise = CreneauxSms.prochain(maintenant.plusSeconds(DELAIS_REPRISE_SECONDES.get(erreurs)));
			depot.enregistrerErreurExecution(id, plan.etat(), reprise);
		}
	}

	private Etape preparerDansTransaction(UUID id, boolean reprise) {
		return transactions.execute(transaction -> preparer(id, reprise));
	}

	private Etape preparer(UUID id, boolean reprise) {
		var plan = depot.verrouiller(id);
		Instant maintenant = horloge.maintenant();
		if (!plan.aTraiter(maintenant)) {
			return Etape.ARRET;
		}
		if (reprise) {
			depot.classerTentativesInterrompues(id);
		}
		var contactId = depot.prochainContact(id);
		if (contactId.isEmpty()) {
			depot.changerEtat(id, CampagneSms.Etat.TERMINEE);
			return Etape.ARRET;
		}
		if (reporterHorsCreneau(id, maintenant)) {
			return Etape.ARRET;
		}
		var contact = contacts.eligible(plan.lieuId(), contactId.get());
		Instant tentative = horloge.maintenant();
		if (reporterHorsCreneau(id, tentative)) {
			return Etape.ARRET;
		}
		if (plan.etat() == CampagneSms.Etat.PROGRAMMEE) {
			depot.changerEtat(id, CampagneSms.Etat.EN_COURS);
		}
		if (contact.isPresent()) {
			depot.commencerTentative(id, contactId.get(), tentative);
			return new Etape(true, new Tentative(plan.texte(), contact.get()));
		}
		if (plan.erreursExecution() > 0) {
			depot.reinitialiserErreursExecution(id);
		}
		depot.ecarter(id, contactId.get());
		return Etape.CONTACT_ECARTE;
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
			return new EnvoiDeSms.ConfirmationInconnue("L’envoi du SMS n’a pas pu être confirmé.");
		}
	}
}
