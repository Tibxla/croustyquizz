package fr.croustyquizz.karaoke;

import static fr.croustyquizz.Attentes.PLAFOND_SECONDES;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.HorlogeFactice;
import fr.croustyquizz.tempsreel.Canaux;
import fr.croustyquizz.tempsreel.ClientDeSoiree;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, KaraokeSurSoireeEnregistreeHttpTest.SourceLocale.class,
        PalmaresFinDeSoireeTest.ConfigurationHorloge.class})
class PalmaresFinDeSoireeTest {
    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired HorlogeFactice horloge;

    @TestConfiguration(proxyBeanMethods = false)
    static class ConfigurationHorloge {
        @Bean @Primary HorlogeFactice horlogeDuPalmares() { return new HorlogeFactice(); }
        @Bean @Primary Clock heureDesVues(HorlogeFactice horloge) { return horloge.commeClock(); }
    }

    @Test void terminerLaSoireeCompteLeVoteEncoreOuvertDansLesResultatsFinaux() throws Exception {
        try (var client = new ClientDeSoiree(port, json)) {
            var soiree = client.ouvrirSoiree();
            var interprete = client.rejoindre(soiree, "Léa");
            var votants = List.of(client.rejoindre(soiree, "Noé").jeton(), client.rejoindre(soiree, "Zoé").jeton());
            var manche = client.verifier("ajouterManche", client.envoyer(POST, soiree.route() + "/manches", null,
                    Map.of("mode", "KARAOKE", "reglages", Map.of()), null), 201);
            String racine = soiree.route() + "/manches/" + manche.path("id").asString();
            piloter(client, soiree.route(), "LANCER");

            String premier = chanterEtNoter(client, racine, interprete.jeton(), votants, 3);
            horloge.avancer(Duration.ofSeconds(30));
            String deuxieme = chanterEtNoter(client, racine, interprete.jeton(), votants, 2);
            horloge.avancer(Duration.ofSeconds(30));
            String troisieme = chanterEtNoter(client, racine, interprete.jeton(), votants, 1);
            horloge.avancer(Duration.ofSeconds(30));
            String dernier = chanterEtNoter(client, racine, interprete.jeton(), votants, 5);

            String consultation = soiree.route() + "/palmares-karaoke";
            var avant = client.verifier("consulterPalmaresKaraoke", client.envoyer(GET, consultation, null, null, null), 200);
            assertThat(avant.path("lignes").findValuesAsString("passageId")).containsExactly(premier, deuxieme, troisieme);
            var capture = client.verifier("retrouverEtatSalle", client.envoyer(GET, soiree.route() + "/etat/salle",
                    soiree.cleEcran(), null, null), 200);
            assertThat(capture.at("/vue/karaoke/votes/0/etat").asString()).isEqualTo("OUVERT");

            var salle = client.abonner(soiree, "salle", soiree.cleEcran(), Canaux.salle(soiree.id()));
            var console = client.abonner(soiree, "console", null, Canaux.console(soiree.id()));
            piloter(client, soiree.route(), "TERMINER");

            var vueSalle = vueFinale(salle);
            var vueConsole = vueFinale(console);
            assertThat(vueSalle.path("classement")).isEmpty();
            var palmaresSalle = vueSalle.path("palmaresKaraoke");
            assertThat(palmaresSalle.findValuesAsString("passageId")).containsExactly(dernier, premier, deuxieme);
            assertThat(palmaresSalle.get(0).path("nombreVotes").asInt()).isEqualTo(2);
            assertThat(palmaresSalle.get(0).path("moyenneDixiemes").asInt()).isEqualTo(50);
            var palmaresConsole = vueConsole.path("palmaresKaraoke");
            assertThat(palmaresConsole.findValuesAsString("passageId")).containsExactly(dernier, premier, deuxieme, troisieme);
            var apres = client.verifier("consulterPalmaresKaraoke", client.envoyer(GET, consultation, null, null, null), 200);
            assertThat(apres.path("lignes")).isEqualTo(palmaresConsole);
        }
    }

    private static void piloter(ClientDeSoiree client, String racine, String action) throws Exception {
        client.verifier("piloterSoiree", client.envoyer(POST, racine + "/commandes", null,
                Map.of("action", action), UUID.randomUUID()), 200);
    }

    private String chanterEtNoter(ClientDeSoiree client, String racine, String interprete, List<String> votants, int note)
            throws Exception {
        var inscription = client.verifier("inscrirePassage", client.envoyer(POST, racine + "/passages", interprete,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(note)), null), 201);
        String passage = inscription.path("passageId").asString();
        String route = racine + "/passages/" + passage;
        var appel = client.verifier("appelerPassage", client.envoyer(POST, route + "/appel", null,
                Map.of("numeroModification", 0), UUID.randomUUID()), 200);
        client.verifier("confirmerPresencePassage", client.envoyer(POST, route + "/presence", interprete,
                Map.of("envoiId", UUID.randomUUID(), "etapeId", appel.path("etapeId").asString(), "numeroModification", 1), null), 200);
        horloge.avancer(Duration.ofSeconds(180));
        for (String votant : votants) {
            client.verifier("voterPassage", client.envoyer(POST, route + "/vote", votant,
                    Map.of("envoiId", UUID.randomUUID(), "numeroModification", 3, "note", note), null), 200);
        }
        return passage;
    }

    private static JsonNode vueFinale(BlockingQueue<JsonNode> flux) throws InterruptedException {
        var finDeManche = flux.poll(PLAFOND_SECONDES, SECONDS);
        assertThat(finDeManche).isNotNull();
        assertThat(finDeManche.path("type").asString()).isEqualTo("manche-terminee");
        var evenement = flux.poll(PLAFOND_SECONDES, SECONDS);
        assertThat(evenement).isNotNull();
        assertThat(evenement.path("type").asString()).isEqualTo("soiree-terminee");
        var vue = evenement.path("donnees");
        assertThat(vue.at("/soiree/etat").asString()).isEqualTo("TERMINEE");
        assertThat(vue.path("modeEnCours").isNull()).isTrue();
        return vue;
    }
}
