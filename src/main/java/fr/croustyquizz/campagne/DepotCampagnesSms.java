package fr.croustyquizz.campagne;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class DepotCampagnesSms {
	private static final String LIEU = "lieu";
	private static final String CAMPAGNE = "campagne";
	private static final String CONTACT = "contact";
	private static final String ETAT = "etat";
	private static final String ENVOI_PREVU = "envoi_prevu_le";
	private static final String A_TRAITER = "where etat in ('PROGRAMMEE', 'EN_COURS')";

	private static final String COMPTEURS = """
			select c.*, count(*) filter (where e.statut = 'ENVOYE') as envoyes,
				count(*) filter (where e.statut = 'ECHOUE') as echoues,
				count(*) filter (where e.statut = 'CONFIRMATION_INCONNUE') as confirmations_inconnues
			from campagne_sms c left join campagne_sms_envoi e on e.campagne_id = c.id
			where c.lieu_id = :lieu
			""";

	record Plan(UUID lieuId, String texte, Instant envoiPrevuLe, CampagneSms.Etat etat, int erreursExecution) {
		boolean aTraiter(Instant maintenant) {
			return (etat == CampagneSms.Etat.PROGRAMMEE || etat == CampagneSms.Etat.EN_COURS)
					&& !envoiPrevuLe.isAfter(maintenant);
		}
	}

	private record Issue(String statut, String motif, String identifiant) { }

	private record VerrouExecution(Connection connexion, UUID id, boolean acquis) implements AutoCloseable {
		@Override
		public void close() throws SQLException {
			if (acquis && !verrouDeSession(connexion, "select pg_advisory_unlock(hashtextextended(?, 0))", id)) {
				throw new SQLException("La session ne détenait plus le verrou de la Campagne SMS.");
			}
		}
	}

	private final JdbcClient jdbc;
	private final JdbcTemplate connexions;

	DepotCampagnesSms(JdbcClient jdbc, JdbcTemplate connexions) {
		this.jdbc = jdbc;
		this.connexions = connexions;
	}

	void verrouillerLieu(UUID lieuId) {
		jdbc.sql("select id from lieu where id = :lieu for no key update").param(LIEU, lieuId).query(UUID.class).single();
	}

	Optional<CampagneSms> parCle(UUID lieuId, UUID cle) {
		return jdbc.sql(COMPTEURS + "and c.cle_idempotence = :cle group by c.id")
				.param(LIEU, lieuId).param("cle", cle).query((ligne, numero) -> lireCampagne(ligne)).optional();
	}

	void creer(UUID lieuId, UUID cle, CampagneSms campagne, List<UUID> contacts) {
		jdbc.sql("""
				insert into campagne_sms (id, lieu_id, cle_idempotence, texte, demandee_le, envoi_prevu_le, etat)
				values (:campagne, :lieu, :cle, :texte, :demande, :prevision, :etat)
				""").param(CAMPAGNE, campagne.id()).param(LIEU, lieuId).param("cle", cle).param("texte", campagne.texte())
				.param("demande", avecFuseau(campagne.demandeeLe())).param("prevision", avecFuseau(campagne.envoiPrevuLe()))
				.param(ETAT, campagne.etat().name()).update();
		jdbc.sql("""
				insert into campagne_sms_envoi (campagne_id, contact_id)
				select :campagne, unnest(cast(string_to_array(:contacts, ',') as uuid[]))
				""").param(CAMPAGNE, campagne.id()).param("contacts", String.join(",", contacts.stream().map(UUID::toString).toList()))
				.update();
	}

	List<CampagneSms> lister(UUID lieuId) {
		return jdbc.sql(COMPTEURS + "group by c.id order by c.demandee_le desc, c.id desc")
				.param(LIEU, lieuId).query((ligne, numero) -> lireCampagne(ligne)).list();
	}

	Optional<CampagneSms> consulter(UUID lieuId, UUID id) {
		return jdbc.sql(COMPTEURS + "and c.id = :campagne group by c.id")
				.param(LIEU, lieuId).param(CAMPAGNE, id).query((ligne, numero) -> lireCampagne(ligne)).optional();
	}

	List<CampagneSms.Envoi> envois(UUID id) {
		return jdbc.sql("""
				select contact_id, statut, envoye_le, motif, identifiant_prestataire
				from campagne_sms_envoi where campagne_id = :campagne and statut <> 'EN_COURS'
				order by envoye_le, contact_id
				""").param(CAMPAGNE, id).query((ligne, numero) -> new CampagneSms.Envoi(
				ligne.getObject("contact_id", UUID.class), ligne.getString("statut"), instant(ligne, "envoye_le"),
				ligne.getString("motif"), ligne.getString("identifiant_prestataire"))).list();
	}

	List<UUID> echues(Instant limite) {
		return jdbc.sql("select id from campagne_sms " + A_TRAITER
				+ " and envoi_prevu_le <= :limite order by envoi_prevu_le, id")
				.param("limite", avecFuseau(limite)).query(UUID.class).list();
	}

	Optional<Instant> prochaineApres(Instant limite) {
		return jdbc.sql("select envoi_prevu_le from campagne_sms " + A_TRAITER
				+ " and envoi_prevu_le > :limite order by envoi_prevu_le, id limit 1")
				.param("limite", avecFuseau(limite)).query((ligne, numero) -> instant(ligne, ENVOI_PREVU)).optional();
	}

	boolean sousVerrouExecution(UUID id, Runnable action) {
		// Empruntée hors transaction, cette session garde le verrou pendant toute la Campagne.
		return Boolean.TRUE.equals(connexions.execute((ConnectionCallback<Boolean>) connexion -> {
			boolean acquis = verrouDeSession(connexion, "select pg_try_advisory_lock(hashtextextended(?, 0))", id);
			try (var verrou = new VerrouExecution(connexion, id, acquis)) {
				if (!verrou.acquis()) {
					return false;
				}
				action.run();
				return true;
			}
		}));
	}

	private static boolean verrouDeSession(Connection connexion, String requete, UUID id) throws SQLException {
		try (var commande = connexion.prepareStatement(requete)) {
			commande.setString(1, "campagne-sms/" + id);
			try (var resultat = commande.executeQuery()) {
				if (!resultat.next()) {
					throw new SQLException("PostgreSQL n’a renvoyé aucun état pour le verrou de la Campagne SMS.");
				}
				return resultat.getBoolean(1);
			}
		} catch (SQLException panne) {
			// Écarter la connexion du pool si l’état du verrou n’a pas pu être confirmé.
			try {
				connexion.abort(Runnable::run);
			} catch (SQLException interruption) {
				panne.addSuppressed(interruption);
			}
			throw panne;
		}
	}

	Plan verrouiller(UUID id) {
		return jdbc.sql("select * from campagne_sms where id = :campagne for no key update")
				.param(CAMPAGNE, id).query((ligne, numero) -> new Plan(
						ligne.getObject("lieu_id", UUID.class), ligne.getString("texte"), instant(ligne, ENVOI_PREVU),
						CampagneSms.Etat.valueOf(ligne.getString(ETAT)), ligne.getInt("erreurs_execution"))).single();
	}

	void reporter(UUID id, Instant prevision) {
		jdbc.sql("update campagne_sms set envoi_prevu_le = :prevision where id = :campagne")
				.param(CAMPAGNE, id).param("prevision", avecFuseau(prevision)).update();
	}

	void enregistrerErreurExecution(UUID id, CampagneSms.Etat etat, Instant prevision) {
		jdbc.sql("""
				update campagne_sms set erreurs_execution = erreurs_execution + 1, etat = :etat,
					envoi_prevu_le = :prevision where id = :campagne
				""").param(CAMPAGNE, id).param(ETAT, etat.name()).param("prevision", avecFuseau(prevision)).update();
	}

	void reinitialiserErreursExecution(UUID id) {
		jdbc.sql("update campagne_sms set erreurs_execution = 0 where id = :campagne and erreurs_execution > 0")
				.param(CAMPAGNE, id).update();
	}

	void changerEtat(UUID id, CampagneSms.Etat etat) {
		jdbc.sql("update campagne_sms set etat = :etat where id = :campagne")
				.param(CAMPAGNE, id).param(ETAT, etat.name()).update();
	}

	Optional<UUID> prochainContact(UUID id) {
		return jdbc.sql("""
				select contact_id from campagne_sms_envoi where campagne_id = :campagne and statut is null
				order by contact_id limit 1
				""").param(CAMPAGNE, id).query(UUID.class).optional();
	}

	void ecarter(UUID id, UUID contactId) {
		jdbc.sql("delete from campagne_sms_envoi where campagne_id = :campagne and contact_id = :contact")
				.param(CAMPAGNE, id).param(CONTACT, contactId).update();
	}

	void commencerTentative(UUID id, UUID contactId, Instant date) {
		jdbc.sql("""
				update campagne_sms_envoi set statut = 'EN_COURS', envoye_le = :date
				where campagne_id = :campagne and contact_id = :contact and statut is null
				""").param(CAMPAGNE, id).param(CONTACT, contactId).param("date", avecFuseau(date)).update();
	}

	void classerTentativesInterrompues(UUID id) {
		jdbc.sql("""
				update campagne_sms_envoi set statut = 'CONFIRMATION_INCONNUE', motif = :motif
				where campagne_id = :campagne and statut = 'EN_COURS'
				""").param(CAMPAGNE, id).param("motif", "La tentative a été interrompue avant l’enregistrement du résultat.")
				.update();
	}

	void enregistrer(UUID id, UUID contactId, EnvoiDeSms.Resultat resultat) {
		var issue = switch (resultat) {
			case EnvoiDeSms.Envoye envoye -> new Issue("ENVOYE", null, envoye.identifiantPrestataire());
			case EnvoiDeSms.Echec echec -> new Issue("ECHOUE", echec.motif(), null);
			case EnvoiDeSms.ConfirmationInconnue inconnue -> new Issue("CONFIRMATION_INCONNUE", inconnue.motif(), null);
		};
		jdbc.sql("""
				update campagne_sms_envoi set statut = :statut, motif = :motif, identifiant_prestataire = :identifiant
				where campagne_id = :campagne and contact_id = :contact and statut = 'EN_COURS'
				""").param(CAMPAGNE, id).param(CONTACT, contactId).param("statut", issue.statut())
				.param("motif", issue.motif()).param("identifiant", issue.identifiant()).update();
	}

	private static CampagneSms lireCampagne(ResultSet ligne) throws SQLException {
		return new CampagneSms(ligne.getObject("id", UUID.class), ligne.getString("texte"),
				instant(ligne, "demandee_le"), instant(ligne, ENVOI_PREVU), CampagneSms.Etat.valueOf(ligne.getString(ETAT)),
				ligne.getLong("envoyes"), ligne.getLong("echoues"), ligne.getLong("confirmations_inconnues"));
	}

	private static OffsetDateTime avecFuseau(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

	private static Instant instant(ResultSet ligne, String colonne) throws SQLException {
		return ligne.getObject(colonne, OffsetDateTime.class).toInstant();
	}
}
