package fr.croustyquizz.soiree;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import fr.croustyquizz.manche.Refuse;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

@Entity
class EcranDeSalle {

	static final Duration VALIDITE_APPAIRAGE = Duration.ofMinutes(15);
	private static final Duration VALIDITE_SIGNAL = Duration.ofSeconds(15);

	@Id
	private UUID salleId;
	private byte[] empreinteAppairage;
	private Instant expirationAppairage;
	private UUID installationId;
	private byte[] empreinteJeton;
	private Instant dernierSignal;
	private Boolean sonAutorise;
	@Enumerated(EnumType.STRING)
	private SourceMusique sourceMusique;

	protected EcranDeSalle() {
		// Pour JPA.
	}

	EcranDeSalle(UUID salleId) {
		this.salleId = salleId;
	}

	Instant preparer(byte[] empreinte, Instant maintenant) {
		empreinteAppairage = empreinte.clone();
		expirationAppairage = maintenant.plus(VALIDITE_APPAIRAGE);
		return expirationAppairage;
	}

	@SuppressWarnings("PMD.NullAssignment") // La clé est consommée et le nouveau lecteur n’a encore rien signalé.
	UUID installer(byte[] appairage, byte[] jeton, Instant maintenant) {
		if (expirationAppairage == null || !maintenant.isBefore(expirationAppairage)
				|| !MessageDigest.isEqual(appairage, empreinteAppairage)) {
			throw appairageIntrouvable().exception();
		}
		UUID precedente = installationId;
		empreinteAppairage = null;
		expirationAppairage = null;
		installationId = UUID.randomUUID();
		empreinteJeton = jeton.clone();
		dernierSignal = null;
		sonAutorise = null;
		sourceMusique = null;
		return precedente;
	}

	void signaler(EtatLecteur lecteur, Instant maintenant) {
		dernierSignal = maintenant;
		sonAutorise = lecteur.sonAutorise();
		sourceMusique = lecteur.sourceMusique();
	}

	boolean estConnecte(Instant maintenant) {
		return dernierSignal != null && maintenant.isBefore(dernierSignal.plus(VALIDITE_SIGNAL));
	}

	EtatLecteur lecteur() {
		return dernierSignal == null ? null : new EtatLecteur(sonAutorise, sourceMusique);
	}

	UUID getSalleId() {
		return salleId;
	}

	UUID getInstallationId() {
		return installationId;
	}

	static Refuse appairageIntrouvable() {
		return new Refuse(404, "RESSOURCE_INTROUVABLE", "Le lien d’appairage est invalide, expiré ou déjà utilisé.");
	}

	enum SourceMusique {
		BIBLIOTHEQUE_DE_BASE, DOSSIER_DU_LIEU
	}

	record EtatLecteur(Boolean sonAutorise, SourceMusique sourceMusique) { }
}
