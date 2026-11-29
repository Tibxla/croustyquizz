package fr.croustyquizz.soiree;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Équipe d'une Soirée en Format Équipe (ADR 0015) : des Joueurs qui marquent leurs points ensemble, sans capitaine.
 * Son nom suit les règles du pseudo ; ses membres sont les Joueurs qui la désignent.
 */
@Entity
public class Equipe {

	@Id
	private UUID id;

	private UUID soireeId;

	private String nom;

	/** Clé d'unicité du nom dans la Soirée, celle d'un pseudo ({@link Joueur#cleDePseudo(String)}). */
	private String nomNormalise;

	private Instant creeeLe;

	/** Préparée par l'Animateur ou son délégué EQUIPES (#343) : elle reste quand ses membres la quittent. */
	private boolean preparee;

	protected Equipe() {
		// Pour JPA.
	}

	/** @throws PseudoInvalide si le nom est vide ou dépasse 30 caractères, comme un pseudo */
	Equipe(UUID soireeId, String nom, Instant creeeLe) {
		this(soireeId, nom, creeeLe, false);
	}

	/** @param preparee vrai pour une Équipe préparée sans membre par l'Animateur ou son délégué (#343) */
	Equipe(UUID soireeId, String nom, Instant creeeLe, boolean preparee) {
		this.preparee = preparee;
		this.id = UUID.randomUUID();
		this.soireeId = Objects.requireNonNull(soireeId, "soireeId");
		this.nom = Joueur.nettoyerPseudo(nom);
		this.nomNormalise = Joueur.cleDePseudo(this.nom);
		this.creeeLe = Objects.requireNonNull(creeeLe, "creeeLe");
	}

	public UUID getId() {
		return id;
	}

	public UUID getSoireeId() {
		return soireeId;
	}

	public String getNom() {
		return nom;
	}

	String getNomNormalise() {
		return nomNormalise;
	}

	boolean isPreparee() {
		return preparee;
	}

	/**
	 * Renomme l'Équipe (#343) ; le nom suit les règles du pseudo.
	 *
	 * @return {@code true} si le nom change
	 * @throws PseudoInvalide si le nom est vide ou dépasse 30 caractères
	 */
	boolean renommer(String nouveau) {
		String nettoye = Joueur.nettoyerPseudo(nouveau);
		if (nettoye.equals(nom)) {
			return false;
		}
		nom = nettoye;
		nomNormalise = Joueur.cleDePseudo(nettoye);
		return true;
	}

}
