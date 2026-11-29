package fr.croustyquizz.karaoke;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

class MigrationFavorisDuLieuTest {
    @Test void migrerFusionneLesDoublonsParLieuEtConserveLesFavorisSansLieu() {
        try (var postgres = new PostgreSQLContainer("postgres:18")) {
            postgres.start();
            var source = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
            Flyway.configure().dataSource(source).target("202611242226").load().migrate();
            var sql = JdbcClient.create(source);
            UUID lieu = ajouterLieu(sql, "Le Balcon");
            UUID autreLieu = ajouterLieu(sql, "La Verrière");
            UUID ancienne = ajouterSoiree(sql, lieu, "2026-11-25T20:00:00Z");
            UUID recente = ajouterSoiree(sql, lieu, "2026-11-26T20:00:00Z");
            UUID ailleurs = ajouterSoiree(sql, autreLieu, "2026-11-27T20:00:00Z");
            UUID sansLieu = ajouterSoiree(sql, null, "2026-11-28T20:00:00Z");
            UUID demonstration = UUID.randomUUID();
            ajouterFavori(sql, recente, "commune");
            ajouterFavori(sql, ancienne, "commune");
            ajouterFavori(sql, recente, "distincte");
            ajouterFavori(sql, ailleurs, "commune");
            ajouterFavori(sql, sansLieu, "historique");
            ajouterFavori(sql, demonstration, "démonstration");

            Flyway.configure().dataSource(source).load().migrate();

            assertThat(sql.sql("SELECT lieu_id, chanson_id FROM karaoke_favori_chanson").query().listOfRows())
                    .containsExactlyInAnyOrder(
                            Map.of("lieu_id", lieu, "chanson_id", "commune"),
                            Map.of("lieu_id", lieu, "chanson_id", "distincte"),
                            Map.of("lieu_id", autreLieu, "chanson_id", "commune"));
            assertThat(sql.sql("SELECT count(*) FROM karaoke_favori_chanson WHERE soiree_id IS NOT NULL")
                    .query(Long.class).single()).isZero();
            assertThat(sql.sql("SELECT soiree_id, chanson_id FROM karaoke_favori_chanson_sans_lieu").query().listOfRows())
                    .containsExactlyInAnyOrder(
                            Map.of("soiree_id", sansLieu, "chanson_id", "historique"),
                            Map.of("soiree_id", demonstration, "chanson_id", "démonstration"));
        }
    }

    private static UUID ajouterLieu(JdbcClient sql, String nom) {
        UUID id = UUID.randomUUID();
        sql.sql("INSERT INTO lieu (id, nom, ville) VALUES (?, ?, 'Nanterre')").params(id, nom).update();
        return id;
    }

    private static UUID ajouterSoiree(JdbcClient sql, UUID lieu, String creeeLe) {
        UUID id = UUID.randomUUID();
        sql.sql("""
                INSERT INTO soiree (id, titre, format, pilotage, etat, creee_le, lieu_id)
                VALUES (?, 'Karaoké', 'SOLO', 'MANUEL', 'PREPARATION', ?::timestamptz, ?)
                """).params(id, creeeLe, lieu).update();
        return id;
    }

    private static void ajouterFavori(JdbcClient sql, UUID soiree, String chanson) {
        sql.sql("INSERT INTO karaoke_favori_chanson (soiree_id, chanson_id) VALUES (?, ?)")
                .params(soiree, chanson).update();
    }
}
