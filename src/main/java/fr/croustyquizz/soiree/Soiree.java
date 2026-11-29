package fr.croustyquizz.soiree;

import static java.time.temporal.ChronoUnit.MICROS;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import fr.croustyquizz.manche.Refuse;

/**
 * Événement organisé dans une Salle du Lieu, que les Joueurs rejoignent grâce à son code
 * d'accès. Le temps est toujours passé en paramètre : la Soirée ne lit jamais
 * l'heure elle-même.
 */
@Entity
public class Soiree {

	static final int LONGUEUR_MAX_TITRE = 150;

	@Id
	private UUID id;

	private String titre;

	@Column(updatable = false)
	private UUID lieuId;

	@ManyToOne
	@JoinColumn(name = "salle_id", updatable = false)
	private Salle salle;

	@Enumerated(EnumType.STRING)
	private Format format;

	@Enumerated(EnumType.STRING)
	private Pilotage pilotage;

	@Enumerated(EnumType.STRING)
	private EtatSoiree etat;

	@Column(name = "code_acces")
	private String codeAcces;

	private Instant creeeLe;

	private Instant ouverteLe;

	private Instant debuteeLe;

	private UUID envoiLancement;

	private Instant termineeLe;

	private Instant heureFin;

	/** Qui crée les Équipes en Format Équipe (#343) ; les Joueurs par défaut. */
	@Enumerated(EnumType.STRING)
	private CreationEquipes creationEquipes = CreationEquipes.JOUEURS;

	@Embedded
	private Buzz dernierBuzz;

	/** Nombre de Buzz du socle acceptés : un Buzz de Manche retenu dans dernierBuzz ne le change pas. */
	@Column(name = "buzz_rang_soiree")
	private long rangBuzzSoiree;

	protected Soiree() {
		// Pour JPA.
	}

	/** Une Soirée naît en Préparation, sans code d'accès. */
	public Soiree(String titre, Format format, Pilotage pilotage, Instant creeeLe) {
		this(titre, format, pilotage, creeeLe, null, null);
	}

	Soiree(String titre, Format format, Pilotage pilotage, Instant creeeLe, UUID lieuId, Salle salle) {
		if (titre == null) {
			throw new TitreInvalide();
		}
		String titreNettoye = titre.strip();
		if (titreNettoye.isEmpty() || titreNettoye.codePointCount(0, titreNettoye.length()) > LONGUEUR_MAX_TITRE) {
			throw new TitreInvalide();
		}
		this.id = UUID.randomUUID();
		this.lieuId = lieuId;
		this.salle = salle;
		this.titre = titreNettoye;
		this.format = Objects.requireNonNull(format, "format");
		this.pilotage = Objects.requireNonNull(pilotage, "pilotage");
		this.etat = EtatSoiree.PREPARATION;
		this.creeeLe = Objects.requireNonNull(creeeLe, "creeeLe");
	}

	/**
	 * Ouvre la Soirée aux Joueurs avec ce code d'accès, dont l'appelant a vérifié
	 * l'unicité. Sans effet si elle est déjà ouverte : elle garde son code.
	 *
	 * @return vrai si la Soirée vient d'être ouverte, faux si elle l'était déjà
	 * @throws SoireeDejaLancee si la Soirée est en cours ou terminée
	 */
	public boolean ouvrir(String code, Instant maintenant) {
		switch (etat) {
			case OUVERTE -> {
				return false;
			}
			case EN_COURS, TERMINEE -> throw new SoireeDejaLancee(etat);
			case PREPARATION -> {
				if (!CodeAcces.estValide(code)) {
					throw new IllegalArgumentException("Code d'accès invalide : " + code);
				}
				this.codeAcces = code;
				this.ouverteLe = Objects.requireNonNull(maintenant, "maintenant");
				this.etat = EtatSoiree.OUVERTE;
				return true;
			}
		}
		throw new IllegalStateException("État inconnu : " + etat);
	}

	/** Retrouve un lancement interrompu entre la validation de la Soirée et celle de sa première Manche. */
	boolean reprendLancement(UUID cle) {
		return etat == EtatSoiree.EN_COURS && cle.equals(envoiLancement);
	}

	void lancer(Instant maintenant, UUID cle) {
		debuteeLe = maintenant;
		envoiLancement = cle;
		etat = EtatSoiree.EN_COURS;
	}

	void terminer(Instant maintenant) {
		termineeLe = maintenant;
		etat = EtatSoiree.TERMINEE;
	}

	boolean aAtteintSonHeureDeFin(Instant maintenant) {
		return heureFin != null && !maintenant.isBefore(heureFin);
	}

	void fixerHeureDeFin(Instant heure, Instant maintenant) {
		if (etat == EtatSoiree.TERMINEE) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE", "La Soirée est terminée.").exception();
		}
		Instant echeance = heure.truncatedTo(MICROS);
		if (!echeance.isAfter(maintenant)) {
			throw new Refuse(422, "DONNEES_INVALIDES", "Choisis une Heure de fin dans le futur.").exception();
		}
		heureFin = echeance;
	}

	/**
	 * Un Joueur peut arriver dans une Soirée ouverte ou déjà commencée (contrat
	 * {@code rejoindreSoiree}). S'il arrive en cours de Manche, il y joue aussitôt
	 * quand le Mode de jeu admet les arrivées en cours (Quiz, Karaoké, Freestyle) :
	 * voir {@code eligiblePourMancheActive} dans {@code docs/api/schemas.yaml}.
	 */
	public boolean accepteLesArrivees() {
		return EtatSoiree.AVEC_CODE_ACTIF.contains(etat);
	}

	Buzz enregistrerBuzz(Joueur joueur, UUID envoiId, Instant reception) {
		rangBuzzSoiree++;
		dernierBuzz = new Buzz(envoiId, joueur.getId(), joueur.getPseudo(), reception.truncatedTo(MICROS), rangBuzzSoiree);
		return dernierBuzz;
	}

	/** Buzz décidé par la Manche active (Blind test, ADR 0009) : la Soirée le reprend comme dernierBuzz. */
	void retenirBuzz(Buzz buzz) {
		dernierBuzz = buzz;
	}

	Buzz getDernierBuzz() {
		return dernierBuzz;
	}

	public UUID getId() {
		return id;
	}

	UUID getLieuId() {
		return lieuId;
	}

	Salle getSalle() {
		return salle;
	}

	public String getTitre() {
		return titre;
	}

	public Format getFormat() {
		return format;
	}

	public Pilotage getPilotage() {
		return pilotage;
	}

	public EtatSoiree getEtat() {
		return etat;
	}

	/** Absent tant que la Soirée est en Préparation. */
	public String getCodeAcces() {
		return codeAcces;
	}

	public Instant getCreeeLe() {
		return creeeLe;
	}

	public Instant getOuverteLe() {
		return ouverteLe;
	}

	public Instant getDebuteeLe() {
		return debuteeLe;
	}

	public Instant getTermineeLe() {
		return termineeLe;
	}

	public CreationEquipes getCreationEquipes() {
		return creationEquipes;
	}

	/**
	 * Change qui crée les Équipes ; les Équipes existantes restent.
	 *
	 * @return {@code true} si le réglage change
	 */
	boolean reglerCreationEquipes(CreationEquipes reglage) {
		if (creationEquipes == reglage) {
			return false;
		}
		creationEquipes = Objects.requireNonNull(reglage, "reglage");
		return true;
	}

	Instant getHeureFin() {
		return heureFin;
	}

}
