package fr.croustyquizz.soiree;

import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import fr.croustyquizz.manche.Refuse;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

@Entity
class EcranDeSalle {

	static final Duration VALIDITE_APPAIRAGE = Duration.ofMinutes(15);

	@Id
	private UUID salleId;
	private byte[] empreinteAppairage;
	private Instant expirationAppairage;
	private UUID installationId;
	private byte[] empreinteJeton;
	@Embedded
	private SignalEcran suivi;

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
		suivi = null;
		return precedente;
	}

	void signaler(EtatLecteur lecteur, Instant maintenant) {
		suivi = new SignalEcran(maintenant, lecteur);
	}

	boolean estConnecte(Instant maintenant) {
		return suivi != null && suivi.estRecent(maintenant);
	}

	EtatLecteur lecteur() {
		return suivi == null ? null : suivi.lecteur();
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

	enum EtatDossier {
		ATTENTE_ILLISIBLE, INACCESSIBLE
	}

	enum IncidentManche {
		AUTRE_LECTEUR_CHANSON, RELAIS_CHANSON_EN_ECHEC, CHANSON_ILLISIBLE, EXTRAIT_ILLISIBLE,
		AUTRE_LECTEUR_INSTRUMENTALE, DECLARATION_INSTRUMENTALES_EN_ECHEC, INSTRUMENTALE_ILLISIBLE
	}

	@Embeddable
	record EtatLecteur(Boolean sonAutorise, @Enumerated(EnumType.STRING) SourceMusique sourceMusique,
			@Enumerated(EnumType.STRING) EtatDossier etatDossier, @Enumerated(EnumType.STRING) IncidentManche incidentManche,
			Integer instrumentalesDeclarees) { }
}
