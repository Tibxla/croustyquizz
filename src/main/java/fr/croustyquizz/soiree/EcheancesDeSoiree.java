package fr.croustyquizz.soiree;

import static java.time.temporal.ChronoUnit.MICROS;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import fr.croustyquizz.manche.AccuseCommande;
import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.Minuteur;
import fr.croustyquizz.manche.RefusDeCommande;
import fr.croustyquizz.manche.ResultatDeCommande;
import fr.croustyquizz.manche.SocleDeManche;
import fr.croustyquizz.tempsreel.CycleDeScene;

/** L’Heure de fin en base fait foi. Un minuteur ne fait que réveiller son traitement. */
@Service
class EcheancesDeSoiree {
	private static final Logger JOURNAL = LoggerFactory.getLogger(EcheancesDeSoiree.class);
	private static final Duration DELAI_APRES_ECHEC = Duration.ofSeconds(5);
	private static final Set<Destination> ECRANS = Set.of(Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES);

	private final DepotDeSoirees soirees;
	private final ServiceSoiree service;
	private final OrchestrateurDeSoiree orchestrateur;
	private final SocleDeManche socle;
	private final TransactionTemplate transaction;
	private final Map<UUID, Rappel> minuteurs = new ConcurrentHashMap<>();

	EcheancesDeSoiree(DepotDeSoirees soirees, ServiceSoiree service, OrchestrateurDeSoiree orchestrateur, SocleDeManche socle) {
		this.soirees = soirees;
		this.service = service;
		this.orchestrateur = orchestrateur;
		this.socle = socle;
		transaction = new TransactionTemplate(socle.transactions());
		transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	Soiree creer(String titre, Format format, Pilotage pilotage, UUID lieuId, UUID salleId, Instant heureFin,
			CreationEquipes creationEquipes) {
		if (heureFin == null) {
			return service.creer(titre, format, pilotage, lieuId, salleId, creationEquipes);
		}
		Soiree soiree = service.creer(titre, format, pilotage, lieuId, salleId, heureFin, socle.horloge().maintenant(),
				creationEquipes);
		recharger(soiree.getId());
		return soiree;
	}

	ResultatDeCommande modifier(Acteur acteur, String route, UUID envoiId, Instant heureFin) {
		var envoi = new EnvoiDeCommande(acteur, route, envoiId, heureFin);
		UUID soireeId = acteur.soireeId();
		return socle.verrous().executer(soireeId, () -> {
			ResultatDeCommande precedent = socle.envois().retrouver(envoi);
			if (precedent != null) {
				return precedent;
			}
			Accepte resultat;
			try {
				resultat = transaction.execute(statut -> enregistrerHeureDeFin(envoi, heureFin));
			} catch (RefusDeCommande refus) {
				return transaction.execute(statut -> conserver(envoi, refus.refus()));
			}
			if (!resultat.aRepublier().isEmpty()) {
				traiter(soireeId, heureFin.truncatedTo(MICROS));
			}
			return resultat;
		});
	}

	private Accepte enregistrerHeureDeFin(EnvoiDeCommande envoi, Instant heureFin) {
		UUID id = envoi.acteur().soireeId();
		Soiree soiree = soirees.verrouiller(id).orElseThrow(() -> new SoireeIntrouvable(id));
		Instant maintenant = socle.horloge().maintenant();
		Instant precedente = soiree.getHeureFin();
		soiree.fixerHeureDeFin(heureFin, maintenant);
		boolean modifiee = !soiree.getHeureFin().equals(precedente);
		var resultat = new Accepte(new AccuseCommande(envoi.envoiId(), maintenant.truncatedTo(MICROS), id),
				modifiee ? ECRANS : Set.of(), "heure-fin-modifiee");
		if (modifiee) {
			socle.vues().publier(id, resultat);
		}
		conserver(envoi, resultat);
		return resultat;
	}

	private ResultatDeCommande conserver(EnvoiDeCommande envoi, ResultatDeCommande resultat) {
		socle.envois().enregistrer(envoi, resultat, socle.horloge().maintenant());
		return resultat;
	}

	@EventListener(ApplicationReadyEvent.class)
	void reprendreAuDemarrage() {
		soirees.avecHeureDeFinAReprendre().forEach(this::recharger);
	}

	private void recharger(UUID id) {
		socle.verrous().executer(id, () -> {
			Soiree soiree = soirees.findById(id).orElseThrow(() -> new SoireeIntrouvable(id));
			if (soiree.getEtat() != EtatSoiree.TERMINEE && soiree.getHeureFin() != null) {
				traiter(id, soiree.getHeureFin());
			}
			return null;
		});
	}

	private void traiter(UUID id, Instant echeance) {
		Duration restant = Duration.between(socle.horloge().maintenant(), echeance);
		if (restant.isPositive()) {
			// L’Horloge système programme en millisecondes. Un rappel précoce relit l’échéance et se réarme.
			programmer(id, echeance, restant.toMillis() > 0 ? restant : Duration.ofMillis(1));
			return;
		}
		try {
			orchestrateur.terminerALEcheance(id, echeance);
		} catch (RuntimeException erreur) {
			reessayer(id, echeance, erreur);
		}
	}

	private void programmer(UUID id, Instant echeance, Duration delai) {
		annuler(id);
		minuteurs.put(id, new Rappel(echeance, socle.horloge().programmer(delai, () -> rappeler(id, echeance))));
	}

	private void rappeler(UUID id, Instant echeance) {
		socle.verrous().executer(id, () -> {
			Rappel rappel = minuteurs.get(id);
			if (rappel == null || !rappel.echeance().equals(echeance)) {
				return null;
			}
			try {
				annuler(id);
				soirees.findById(id).filter(soiree -> soiree.getEtat() != EtatSoiree.TERMINEE)
						.filter(soiree -> echeance.equals(soiree.getHeureFin()))
						.ifPresent(soiree -> traiter(id, echeance));
			} catch (RuntimeException erreur) {
				reessayer(id, echeance, erreur);
			}
			return null;
		});
	}

	private void reessayer(UUID id, Instant echeance, RuntimeException erreur) {
		JOURNAL.error("Échec de clôture à l’Heure de fin de la Soirée {}", id, erreur);
		programmer(id, echeance, DELAI_APRES_ECHEC);
	}

	@EventListener
	void apresLaFin(CycleDeScene cycle) {
		if (cycle.soireeTerminee()) {
			annuler(cycle.soireeId());
		}
	}

	private void annuler(UUID id) {
		Rappel rappel = minuteurs.remove(id);
		if (rappel != null) {
			rappel.minuteur().annuler();
		}
	}

	@PreDestroy
	void arreter() {
		minuteurs.values().forEach(rappel -> rappel.minuteur().annuler());
		minuteurs.clear();
	}

	private record Rappel(Instant echeance, Minuteur minuteur) { }
}
