package fr.croustyquizz.assistant;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.soiree.Secrets;

/**
 * Clés d'Assistant d'un Lieu : plusieurs par Lieu, nommées, sans expiration, révocables par tout Animateur du Lieu
 * (ADR 0016). Le secret n'est rendu qu'à la génération ; seule son empreinte est conservée.
 */
@Service
public class ClesDAssistant {

	static final int PLAFOND_PAR_LIEU = 20;
	static final int LONGUEUR_NOM = 60;
	private static final int LONGUEUR_PREFIXE = 6;
	private static final String LIEU = "lieuId";
	private static final String EMPREINTE = "empreinte";
	private static final String SELECTION = """
			select c.id, c.lieu_id, c.nom, c.prefixe, a.nom as cree_par, c.creee_le, c.derniere_utilisation
			from cle_assistant c join animateur a on a.id = c.cree_par
			""";

	private final SecureRandom hasard = new SecureRandom();
	private final JdbcClient jdbc;
	private final Horloge horloge;

	ClesDAssistant(JdbcClient jdbc, Horloge horloge) {
		this.jdbc = jdbc;
		this.horloge = horloge;
	}

	@Transactional
	CleGeneree generer(UUID lieuId, UUID animateurId, String nomSaisi) {
		String nom = nomValide(nomSaisi);
		// Le verrou du Lieu sérialise ses générations : le plafond ne se franchit pas en parallèle.
		jdbc.sql("select id from lieu where id = :lieuId for no key update").param(LIEU, lieuId).query(UUID.class).single();
		int existantes = jdbc.sql("select count(*) from cle_assistant where lieu_id = :lieuId")
				.param(LIEU, lieuId).query(Integer.class).single();
		if (existantes >= PLAFOND_PAR_LIEU) {
			throw new Refuse(409, "LIMITE_ATTEINTE", "Ce Lieu a déjà " + PLAFOND_PAR_LIEU
					+ " Clés d’Assistant. Révoque celles qui ne servent plus avant d’en générer une autre.").exception();
		}
		String cle = Secrets.tirer(hasard);
		UUID id = UUID.randomUUID();
		Instant maintenant = horloge.maintenant().truncatedTo(ChronoUnit.MICROS);
		jdbc.sql("""
				insert into cle_assistant (id, lieu_id, nom, prefixe, empreinte, cree_par, creee_le)
				values (:id, :lieuId, :nom, :prefixe, :empreinte, :creePar, :creeeLe)
				""")
				.param("id", id).param(LIEU, lieuId).param("nom", nom).param("prefixe", cle.substring(0, LONGUEUR_PREFIXE))
				.param(EMPREINTE, Secrets.empreinte(cle)).param("creePar", animateurId)
				.param("creeeLe", maintenant.atOffset(ZoneOffset.UTC)).update();
		var fiche = jdbc.sql(SELECTION + " where c.id = :id").param("id", id).query((ligne, numero) -> lire(ligne)).single();
		return new CleGeneree(cle, fiche);
	}

	@Transactional(readOnly = true)
	List<FicheCle> lister(UUID lieuId) {
		return jdbc.sql(SELECTION + " where c.lieu_id = :lieuId order by c.creee_le desc, c.id desc")
				.param(LIEU, lieuId).query((ligne, numero) -> lire(ligne)).list();
	}

	@Transactional
	void revoquer(UUID lieuId, UUID cleId) {
		int revoquees = jdbc.sql("delete from cle_assistant where id = :id and lieu_id = :lieuId")
				.param("id", cleId).param(LIEU, lieuId).update();
		if (revoquees == 0) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE",
					"Cette Clé d’Assistant n’existe pas ou a déjà été révoquée.").exception();
		}
	}

	/** Le Lieu d'une Clé non révoquée ; sa dernière utilisation est notée à la minute près. */
	@Transactional
	public Optional<PorteeAssistant> authentifier(String secret) {
		if (!Secrets.aLaForme(secret)) {
			return Optional.empty();
		}
		var portee = jdbc.sql("select id, lieu_id from cle_assistant where empreinte = :empreinte")
				.param(EMPREINTE, Secrets.empreinte(secret))
				.query((ligne, numero) -> new PorteeAssistant(ligne.getObject("id", UUID.class),
						ligne.getObject("lieu_id", UUID.class)))
				.optional();
		portee.ifPresent(trouvee -> jdbc.sql("""
				update cle_assistant set derniere_utilisation = :minute
				where id = :id and (derniere_utilisation is null or derniere_utilisation < :minute)
				""")
				.param("minute", horloge.maintenant().truncatedTo(ChronoUnit.MINUTES).atOffset(ZoneOffset.UTC))
				.param("id", trouvee.cleId()).update());
		return portee;
	}

	private static String nomValide(String saisi) {
		String nom = saisi.strip();
		int longueur = nom.codePointCount(0, nom.length());
		if (longueur == 0 || longueur > LONGUEUR_NOM) {
			throw new Refuse(422, "DONNEES_INVALIDES", "Donne un nom de Clé de 1 à " + LONGUEUR_NOM + " caractères.")
					.exception();
		}
		return nom;
	}

	private static FicheCle lire(ResultSet ligne) throws SQLException {
		var utilisation = ligne.getObject("derniere_utilisation", OffsetDateTime.class);
		return new FicheCle(ligne.getObject("id", UUID.class), ligne.getString("nom"), ligne.getString("prefixe"),
				ligne.getString("cree_par"), ligne.getObject("creee_le", OffsetDateTime.class).toInstant(),
				utilisation == null ? null : utilisation.toInstant());
	}

	/** Fiche d'une Clé, sans son secret. */
	record FicheCle(UUID id, String nom, String prefixe, String creePar, Instant creeeLe, Instant derniereUtilisation) { }

	record CleGeneree(String cle, FicheCle fiche) {
		@Override
		public String toString() {
			return "CleGeneree[fiche=" + fiche + "]";
		}
	}
}
