package fr.croustyquizz.campagne;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.Horloge;

@Service
class ExecutionCampagnes {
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
	private final Set<UUID> campagnesActives = ConcurrentHashMap.newKeySet();

	ExecutionCampagnes(DepotCampagnesSms depot, ContactsDuLieu contacts, EnvoiDeSms sms, Horloge horloge,
			PlatformTransactionManager gestionnaire) {
		this.depot = depot;
		this.contacts = contacts;
		this.sms = sms;
		this.horloge = horloge;
		this.transactions = new TransactionTemplate(gestionnaire);
	}

	boolean executer(UUID id) {
		// Un réveil du minuteur peut coïncider avec un envoi immédiat dans la même instance.
		if (!campagnesActives.add(id)) {
			return false;
		}
		try {
			traiterContacts(id);
			return true;
		} finally {
			campagnesActives.remove(id);
		}
	}

	private void traiterContacts(UUID id) {
		var etape = transactions.execute(transaction -> preparer(id, true));
		while (etape.continuer()) {
			var tentative = etape.tentative();
			if (tentative != null) {
				var resultat = envoyer(tentative.texte(), tentative.contact());
				transactions.executeWithoutResult(transaction ->
						depot.enregistrer(id, tentative.contact().id(), resultat));
			}
			etape = transactions.execute(transaction -> preparer(id, false));
		}
	}

	private Etape preparer(UUID id, boolean reprise) {
		var plan = depot.verrouiller(id);
		Instant maintenant = horloge.maintenant();
		if (plan.etat() == CampagneSms.Etat.TERMINEE || plan.envoiPrevuLe().isAfter(maintenant)) {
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
		var contact = contacts.eligible(plan.lieuId(), contactId.get());
		Instant tentative = horloge.maintenant();
		Instant prochainCreneau = CreneauxSms.prochain(tentative);
		if (prochainCreneau.isAfter(tentative)) {
			depot.reporter(id, prochainCreneau);
			return Etape.ARRET;
		}
		if (plan.etat() == CampagneSms.Etat.PROGRAMMEE) {
			depot.changerEtat(id, CampagneSms.Etat.EN_COURS);
		}
		if (contact.isPresent()) {
			depot.commencerTentative(id, contactId.get(), tentative);
			return new Etape(true, new Tentative(plan.texte(), contact.get()));
		}
		depot.ecarter(id, contactId.get());
		return Etape.CONTACT_ECARTE;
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
