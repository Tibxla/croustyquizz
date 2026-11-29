package fr.croustyquizz.soiree;

import java.util.UUID;

import fr.croustyquizz.manche.Refuse;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Salle d’un Lieu, conservée après son retrait pour l’historique des Soirées. */
@Entity
public class Salle {

	static final String NOM_PAR_DEFAUT = "Salle commune";
	static final Refuse REFUS_SOIREE_ACTIVE =
			new Refuse(409, "SALLE_OCCUPEE", "Cette Salle a une Soirée ouverte ou en cours.");
	private static final int LONGUEUR_MAX_NOM = 120;

	@Id
	private UUID id;

	@Column(updatable = false)
	private UUID lieuId;

	private String nom;

	@Column(insertable = false, updatable = false)
	private long ordre;

	private boolean retiree;

	protected Salle() {
		// Pour JPA.
	}

	Salle(UUID lieuId, String nom) {
		this.id = UUID.randomUUID();
		this.lieuId = lieuId;
		this.nom = nomValide(nom);
	}

	void renommer(String saisie) {
		nom = nomValide(saisie);
	}

	private static String nomValide(String saisie) {
		String nomNettoye = saisie == null ? "" : saisie.strip();
		if (nomNettoye.isEmpty() || nomNettoye.indexOf('\0') >= 0
				|| nomNettoye.codePointCount(0, nomNettoye.length()) > LONGUEUR_MAX_NOM) {
			throw new Refuse(422, "DONNEES_INVALIDES", "Donne un nom de Salle de 1 à 120 caractères.").exception();
		}
		return nomNettoye;
	}

	void retirer(boolean occupee, long enPreparation, boolean derniere) {
		if (enPreparation > 0) {
			String detail = enPreparation == 1 ? "Une Soirée est en préparation dans cette Salle."
					: enPreparation + " Soirées sont en préparation dans cette Salle.";
			throw new Refuse(409, "SALLE_OCCUPEE", detail).exception();
		}
		if (occupee) {
			throw REFUS_SOIREE_ACTIVE.exception();
		}
		if (derniere) {
			throw new Refuse(409, "DERNIERE_SALLE", "Le Lieu doit garder au moins une Salle.").exception();
		}
		retiree = true;
	}

	public UUID getId() {
		return id;
	}

	public String getNom() {
		return nom;
	}

	boolean estRetiree() {
		return retiree;
	}
}
