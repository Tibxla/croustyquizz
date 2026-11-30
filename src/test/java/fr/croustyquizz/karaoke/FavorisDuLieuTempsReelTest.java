package fr.croustyquizz.karaoke;

import static fr.croustyquizz.Attentes.PLAFOND_SECONDES;
import static org.assertj.core.api.Assertions.assertThat;

import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.tempsreel.Canaux;
import fr.croustyquizz.tempsreel.ClientDeSoiree;
import fr.croustyquizz.tempsreel.ClientDeSoiree.SoireeOuverte;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, KaraokeSurSoireeEnregistreeHttpTest.SourceLocale.class})
class FavorisDuLieuTempsReelTest {
    private static final String PREMIERE = IdentifiantsChanson.encoder(1);
    private static final String SECONDE = IdentifiantsChanson.encoder(2);

    @LocalServerPort int port;
    @Autowired JsonMapper json;

    @Test void lesFavorisSuiventLeLieuDansLesRecherchesEtLesCaptures() throws Exception {
        try (var lieu = new ClientDeSoiree(port, json); var autreLieu = new ClientDeSoiree(port, json)) {
            var premiere = lieu.ouvrirSoiree();
            String salleId = lieu.verifier("declarerSalle", lieu.envoyer(HttpMethod.POST, "/api/salles",
                    null, Map.of("nom", "Box 1"), null), 201).path("id").asString();
            var suivante = lieu.ouvrirSoiree(salleId);
            var ailleurs = autreLieu.ouvrirSoiree();
            String joueurSuivant = lieu.rejoindre(suivante, "Léa").jeton();
            String joueurAilleurs = autreLieu.rejoindre(ailleurs, "Nora").jeton();
            String catalogueInitial = lancer(lieu, premiere);
            String catalogueSuivant = lancer(lieu, suivante);
            String catalogueAilleurs = lancer(autreLieu, ailleurs);
            var fluxInitial = lieu.abonner(premiere, "console", null, Canaux.console(premiere.id()));
            var fluxSuivant = lieu.abonner(suivante, "console", null, Canaux.console(suivante.id()));
            var fluxAilleurs = autreLieu.abonner(ailleurs, "console", null, Canaux.console(ailleurs.id()));
            var captureSansFavori = capturer(lieu, suivante);
            assertThat(identifiants(captureSansFavori.at("/vue/karaoke/chansonsFavorites"))).isEmpty();
            verifierRecherche(lieu, catalogueSuivant, joueurSuivant, PREMIERE, SECONDE);

            modifierFavori(lieu, catalogueInitial, true);
            assertThat(lireFavorisPublies(fluxInitial)).containsExactly(SECONDE);
            verifierRecherche(lieu, catalogueSuivant, null, SECONDE, PREMIERE);
            verifierRecherche(lieu, catalogueSuivant, joueurSuivant, SECONDE, PREMIERE);
            verifierRecherche(autreLieu, catalogueAilleurs, null, PREMIERE, SECONDE);
            verifierRecherche(autreLieu, catalogueAilleurs, joueurAilleurs, PREMIERE, SECONDE);
            assertThat(lireFavorisPublies(fluxSuivant)).containsExactly(SECONDE);
            var captureAvecFavori = capturer(lieu, suivante);
            assertThat(identifiants(captureAvecFavori.at("/vue/karaoke/chansonsFavorites"))).containsExactly(SECONDE);
            assertThat(captureAvecFavori.path("revision").asLong()).isEqualTo(captureSansFavori.path("revision").asLong() + 1);
            assertThat(identifiants(capturer(autreLieu, ailleurs).at("/vue/karaoke/chansonsFavorites"))).isEmpty();
            assertThat(fluxSuivant).isEmpty();
            assertThat(fluxAilleurs).isEmpty();

            modifierFavori(lieu, catalogueSuivant, true);
            modifierFavori(lieu, catalogueSuivant, false);
            assertThat(lireFavorisPublies(fluxSuivant)).isEmpty();
            assertThat(lireFavorisPublies(fluxInitial)).isEmpty();
            verifierRecherche(lieu, catalogueInitial, null, PREMIERE, SECONDE);
            verifierRecherche(lieu, catalogueSuivant, joueurSuivant, PREMIERE, SECONDE);
            assertThat(identifiants(capturer(lieu, premiere).at("/vue/karaoke/chansonsFavorites"))).isEmpty();
            assertThat(fluxInitial).isEmpty();
        }
    }

    private static String lancer(ClientDeSoiree client, SoireeOuverte soiree) throws Exception {
        var manche = client.verifier("ajouterManche", client.envoyer(HttpMethod.POST, soiree.route() + "/manches",
                null, Map.of("mode", "KARAOKE", "reglages", Map.of()), null), 201);
        client.verifier("piloterSoiree", client.envoyer(HttpMethod.POST, soiree.route() + "/commandes",
                null, Map.of("action", "LANCER"), UUID.randomUUID()), 200);
        return soiree.route() + "/manches/" + manche.path("id").asString() + "/chansons";
    }

    private static void modifierFavori(ClientDeSoiree client, String catalogue, boolean favorite) throws Exception {
        client.verifier("definirFavoriChanson", client.envoyer(HttpMethod.PUT, catalogue + "/" + SECONDE + "/favori",
                null, Map.of("favorite", favorite), UUID.randomUUID()), 200);
    }

    private static JsonNode capturer(ClientDeSoiree client, SoireeOuverte soiree) throws Exception {
        return client.verifier("retrouverEtatConsole",
                client.envoyer(HttpMethod.GET, soiree.route() + "/etat/console", null, null, null), 200);
    }

    private static void verifierRecherche(ClientDeSoiree client, String catalogue, String jeton, String... ordre) throws Exception {
        var recherche = client.verifier("rechercherChansons", client.envoyer(HttpMethod.GET,
                catalogue + "?recherche=Chanson&rechercheId=" + UUID.randomUUID(), jeton, null, null), 200);
        assertThat(recherche.path("chansons").valueStream().map(c -> c.path("chansonId").asString()).toList())
                .containsExactly(ordre);
        assertThat(identifiants(recherche.path("ordrePertinence"))).containsExactly(PREMIERE, SECONDE);
    }

    private static List<String> lireFavorisPublies(BlockingQueue<JsonNode> flux) throws InterruptedException {
        var evenement = flux.poll(PLAFOND_SECONDES, TimeUnit.SECONDS);
        assertThat(evenement).isNotNull();
        assertThat(evenement.path("type").asString()).isEqualTo("favoris-chansons-modifies");
        return identifiants(evenement.at("/donnees/karaoke/chansonsFavorites"));
    }

    private static List<String> identifiants(JsonNode liste) {
        assertThat(liste.isArray()).isTrue();
        return liste.valueStream().map(JsonNode::asString).toList();
    }
}
