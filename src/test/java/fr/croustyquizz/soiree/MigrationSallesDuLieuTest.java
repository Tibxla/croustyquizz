package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.TestcontainersConfiguration;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MigrationSallesDuLieuTest {

	private static final String SCHEMA = "migration_salles";

	@Autowired
	private DataSource source;

	@Autowired
	private JdbcTemplate jdbc;

	@AfterEach
	void effacerLeSchema() {
		jdbc.execute("drop schema if exists " + SCHEMA + " cascade");
	}

	@Test
	void chaqueLieuRecoitSaSalleEtSeulesLesSoireesAvecLieuYSontRattachees() {
		flyway().target("202611252000").load().migrate();
		UUID lieu = creerLieu("Le Balcon");
		UUID autreLieu = creerLieu("La Terrasse");
		UUID soiree = creerSoiree(lieu);
		UUID seconde = creerSoiree(lieu);
		UUID sansLieu = creerSoiree(null);

		flyway().load().migrate();

		UUID salle = salleCommune(lieu);
		UUID autreSalle = salleCommune(autreLieu);
		assertThat(salle).isNotEqualTo(autreSalle);
		assertThat(salleDe(soiree)).isEqualTo(salle);
		assertThat(salleDe(seconde)).isEqualTo(salle);
		assertThat(salleDe(sansLieu)).isNull();
		assertThatThrownBy(() -> jdbc.update("update " + SCHEMA + ".soiree set salle_id = ? where id = ?", autreSalle, soiree))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	private FluentConfiguration flyway() {
		return Flyway.configure().dataSource(source).schemas(SCHEMA).locations("classpath:db/migration");
	}

	private UUID creerLieu(String nom) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into " + SCHEMA + ".lieu (id, nom, ville) values (?, ?, 'Nanterre')", id, nom);
		return id;
	}

	private UUID creerSoiree(UUID lieu) {
		UUID id = UUID.randomUUID();
		jdbc.update("insert into " + SCHEMA + ".soiree (id, lieu_id, titre, format, pilotage, etat, creee_le) "
				+ "values (?, ?, 'Quiz', 'SOLO', 'MANUEL', 'PREPARATION', now())", id, lieu);
		return id;
	}

	private UUID salleCommune(UUID lieu) {
		return jdbc.queryForObject("select id from " + SCHEMA + ".salle where lieu_id = ? and nom = 'Salle commune'",
				UUID.class, lieu);
	}

	private UUID salleDe(UUID soiree) {
		return jdbc.queryForObject("select salle_id from " + SCHEMA + ".soiree where id = ?", UUID.class, soiree);
	}
}
