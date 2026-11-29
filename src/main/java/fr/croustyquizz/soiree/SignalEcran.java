package fr.croustyquizz.soiree;

import java.time.Duration;
import java.time.Instant;

import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;

@Embeddable
record SignalEcran(Instant dernierSignal, @Embedded EcranDeSalle.EtatLecteur lecteur) {

	private static final Duration VALIDITE = Duration.ofSeconds(15);

	boolean estRecent(Instant maintenant) {
		return maintenant.isBefore(dernierSignal.plus(VALIDITE));
	}
}
