package fr.croustyquizz.quiz;

import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.PersistanceDuMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

public class PersistanceQuizJdbc implements PersistanceDuMode<EtatQuizPersiste> {

	private final JdbcClient jdbc;
	private final JsonMapper json;
	private final Horloge horloge;

	public PersistanceQuizJdbc(JdbcClient jdbc, JsonMapper json, Horloge horloge) {
		this.jdbc = jdbc;
		this.json = json;
		this.horloge = horloge;
	}

	@Override
	public EtatQuizPersiste charger(UUID mancheId) {
		return jdbc.sql("SELECT etat FROM quiz_etat_manche WHERE manche_id = :mancheId")
				.param("mancheId", mancheId)
				.query((rs, rowNum) -> json.readValue(rs.getString("etat"), EtatQuizPersiste.class))
				.optional()
				.orElse(null);
	}

	@Override
	public void enregistrer(UUID mancheId, Object instantane) {
		EtatQuizPersiste etatPersiste = null;
		if (instantane instanceof InstantaneQuiz iq) {
			etatPersiste = iq.etatPersiste();
		} else if (instantane instanceof EtatQuizPersiste eqp) {
			etatPersiste = eqp;
		}
		if (etatPersiste == null) {
			return;
		}
		String contenuJson = json.writeValueAsString(etatPersiste);
		OffsetDateTime modifieLe = horloge.maintenant().atOffset(ZoneOffset.UTC);
		jdbc.sql("""
				INSERT INTO quiz_etat_manche (manche_id, etat, modifie_le)
				VALUES (:mancheId, CAST(:etat AS jsonb), :modifieLe)
				ON CONFLICT (manche_id) DO UPDATE SET
					etat = EXCLUDED.etat,
					modifie_le = EXCLUDED.modifie_le
				""")
				.param("mancheId", mancheId)
				.param("etat", contenuJson)
				.param("modifieLe", modifieLe)
				.update();
	}
}
