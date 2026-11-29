package fr.croustyquizz.campagne;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.Minuteur;
import jakarta.annotation.PreDestroy;

@Component
class PlanificationCampagnes {
	private static final Logger JOURNAL = LoggerFactory.getLogger(PlanificationCampagnes.class);
	private static final Duration DELAI_INDISPONIBILITE = Duration.ofSeconds(30);
	private static final Minuteur INACTIF = () -> { };

	private final DepotCampagnesSms depot;
	private final ExecutionCampagnes execution;
	private final Horloge horloge;
	// Un réveil en attente suffit, car chacun relit toutes les échéances du dépôt.
	private final ThreadPoolExecutor executeur = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
			new ArrayBlockingQueue<>(1), Thread.ofPlatform().name("campagnes-sms").factory(),
			new ThreadPoolExecutor.DiscardPolicy());

	private Minuteur minuteur = INACTIF;

	PlanificationCampagnes(DepotCampagnesSms depot, ExecutionCampagnes execution, Horloge horloge) {
		this.depot = depot;
		this.execution = execution;
		this.horloge = horloge;
	}

	@EventListener(ApplicationReadyEvent.class)
	void recharger() {
		executeur.execute(this::traiterEcheances);
	}

	private void traiterEcheances() {
		Instant debut = horloge.maintenant().truncatedTo(ChronoUnit.MICROS);
		try {
			boolean indisponible = false;
			for (var id : depot.echues(debut)) {
				if (executeur.isShutdown()) {
					return;
				}
				try {
					indisponible |= !execution.executer(id);
				} catch (RuntimeException panne) {
					JOURNAL.warn("Impossible de traiter l’échéance de la Campagne SMS {}", id, panne);
					indisponible = true;
				}
			}
			Instant maintenant = horloge.maintenant();
			Instant reveil = depot.prochaineApres(debut).orElse(null);
			if (indisponible && (reveil == null || reveil.isAfter(maintenant.plus(DELAI_INDISPONIBILITE)))) {
				reveil = maintenant.plus(DELAI_INDISPONIBILITE);
			}
			programmer(reveil);
		} catch (RuntimeException panne) {
			JOURNAL.warn("Impossible de charger les échéances des Campagnes SMS", panne);
			programmer(horloge.maintenant().plus(DELAI_INDISPONIBILITE));
		}
	}

	private synchronized void programmer(Instant reveil) {
		annulerMinuteur();
		if (reveil != null && !executeur.isShutdown()) {
			Duration attente = Duration.between(horloge.maintenant(), reveil);
			// L’Horloge système programme en millisecondes. Arrondir vers le haut évite un réveil anticipé.
			long millisecondes = attente.isNegative() ? 0 : attente.toMillis();
			if (attente.compareTo(Duration.ofMillis(millisecondes)) > 0) {
				millisecondes++;
			}
			minuteur = horloge.programmer(Duration.ofMillis(millisecondes), this::recharger);
		}
	}

	synchronized void annulerMinuteur() {
		minuteur.annuler();
		minuteur = INACTIF;
	}

	@PreDestroy
	synchronized void arreter() {
		executeur.shutdownNow();
		annulerMinuteur();
	}
}
