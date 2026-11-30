package fr.croustyquizz.soiree;

import java.text.Normalizer;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/**
 * Personne connectée à une Soirée depuis sa Manette, identifiée par un pseudo et
 * par son jeton de reconnexion, sans compte.
 */
@Entity
public class Joueur {

	static final int LONGUEUR_MAX_PSEUDO = 30;

	/**
	 * Marques retirées de la clé : diacritiques combinants et sélecteurs de variante
	 * (« ☀️ » et « ☀ » se confondent). Liste explicite plutôt que {@code \p{M}}, que
	 * PostgreSQL ne connaît pas : la migration V202611241645 applique exactement
	 * les mêmes plages aux Joueurs déjà présents.
	 */
	private static final Pattern MARQUES = Pattern.compile(
			"[\\u0300-\\u036F\\u1AB0-\\u1AFF\\u1DC0-\\u1DFF\\u20D0-\\u20FF\\uFE00-\\uFE0F\\uFE20-\\uFE2F]+");
	/** Tous les blancs Unicode, espaces insécables compris, que {@code \s} seul et {@code strip()} ignorent. */
	private static final Pattern BLANCS = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
	private static final Pattern BLANCS_AUTOUR = Pattern.compile("^\\s+|\\s+$", Pattern.UNICODE_CHARACTER_CLASS);

	@Id
	private UUID id;

	private UUID soireeId;

	private String pseudo;

	/** Clé d'unicité du pseudo dans la Soirée, voir {@link #cleDePseudo(String)}. */
	private String pseudoNormalise;

	private byte[] empreinteJeton;

	private Instant arriveLe;

	private boolean exclu;

	private boolean averti;

	/** Équipe du Joueur en Format Équipe (ADR 0015), nulle tant qu'il n'en a pas choisi. */
	private UUID equipeId;

	protected Joueur() {
		// Pour JPA.
	}

	/**
	 * Le Joueur qui arrive dans une Soirée. Le refus des pseudos déjà pris ou
	 * injurieux vient avec #10.
	 *
	 * @throws PseudoInvalide si le pseudo est vide ou trop long
	 */
	public Joueur(UUID soireeId, String pseudo, JetonDeReconnexion jeton, Instant arriveLe) {
		this.id = UUID.randomUUID();
		this.soireeId = Objects.requireNonNull(soireeId, "soireeId");
		this.pseudo = nettoyerPseudo(pseudo);
		this.pseudoNormalise = cleDePseudo(this.pseudo);
		this.empreinteJeton = Objects.requireNonNull(jeton, "jeton").empreinte();
		this.arriveLe = Objects.requireNonNull(arriveLe, "arriveLe");
	}

	/**
	 * Blancs de début et de fin retirés, insécables compris, de 1 à
	 * {@value #LONGUEUR_MAX_PSEUDO} caractères. On compte les caractères Unicode,
	 * pas les unités UTF-16 : un emoji compte pour un.
	 */
	static String nettoyerPseudo(String pseudo) {
		if (pseudo == null) {
			throw new PseudoInvalide();
		}
		String nettoye = BLANCS_AUTOUR.matcher(pseudo).replaceAll("");
		int longueur = nettoye.codePointCount(0, nettoye.length());
		if (longueur == 0 || longueur > LONGUEUR_MAX_PSEUDO) {
			throw new PseudoInvalide();
		}
		return nettoye;
	}

	/**
	 * Deux pseudos de même clé désignent le même nom à l'écran : « Léa »,
	 * « lea » et « LÉA » se confondent, tout comme « Jean  Luc » et « Jean Luc »,
	 * avec une espace ordinaire ou insécable.
	 */
	static String cleDePseudo(String pseudo) {
		String sansAccent = MARQUES.matcher(Normalizer.normalize(pseudo, Normalizer.Form.NFD)).replaceAll("");
		String recompose = Normalizer.normalize(sansAccent, Normalizer.Form.NFC);
		return BLANCS.matcher(recompose).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
	}

	public UUID getId() {
		return id;
	}

	public UUID getSoireeId() {
		return soireeId;
	}

	public String getPseudo() {
		return pseudo;
	}

	String getPseudoNormalise() {
		return pseudoNormalise;
	}

	public Instant getArriveLe() {
		return arriveLe;
	}

	public boolean isExclu() {
		return exclu;
	}

	public boolean isAverti() {
		return averti;
	}

	/** Vrai si le Joueur n'est ni exclu ni averti : il peut agir dans la Soirée (#11, #31). */
	public boolean peutJouer() {
		return !exclu && !averti;
	}

	/**
	 * Avertissement décidé par l'Animateur (#31) : le Joueur doit changer de pseudo avant de reprendre la partie.
	 *
	 * @return {@code true} si le Joueur vient d'être averti, {@code false} s'il l'était déjà
	 */
	boolean avertir() {
		if (averti) {
			return false;
		}
		averti = true;
		return true;
	}

	/**
	 * Change le pseudo du Joueur après un Avertissement (#31) et lève l'Avertissement.
	 *
	 * @throws PseudoInvalide si le pseudo est absent, vide ou trop long
	 */
	void changerPseudo(String nouveauPseudo) {
		this.pseudo = nettoyerPseudo(nouveauPseudo);
		this.pseudoNormalise = cleDePseudo(this.pseudo);
		this.averti = false;
	}

	/**
	 * Exclusion décidée par l'Animateur (#11) : définitive pour la Soirée. Le pseudo reste pris, pour que personne
	 * ne se fasse passer pour le Joueur exclu. Il disparaît des listes, donc de son Équipe, mais garde son equipeId :
	 * l'Équipe garde ainsi ses Points au Classement (ADR 0015, #344).
	 *
	 * @return {@code true} si le Joueur vient d'être exclu, {@code false} s'il l'était déjà
	 */
	boolean exclure() {
		if (exclu) {
			return false;
		}
		exclu = true;
		return true;
	}

	public UUID getEquipeId() {
		return equipeId;
	}

	/**
	 * Rejoint une Équipe et quitte la précédente (ADR 0015). Les règles de changement, figé une fois la Soirée
	 * lancée, sont celles de {@link ServiceDesEquipes}.
	 *
	 * @return {@code true} si le Joueur change d'Équipe, {@code false} s'il en était déjà membre
	 */
	boolean rejoindre(UUID nouvelleEquipe) {
		if (Objects.equals(equipeId, nouvelleEquipe)) {
			return false;
		}
		equipeId = Objects.requireNonNull(nouvelleEquipe, "nouvelleEquipe");
		return true;
	}

}
