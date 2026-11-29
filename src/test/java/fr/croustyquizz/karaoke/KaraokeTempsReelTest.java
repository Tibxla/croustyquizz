package fr.croustyquizz.karaoke;

import static fr.croustyquizz.karaoke.ConfigurationTroisJoueurs.joueursDe;
import static fr.croustyquizz.Attentes.PLAFOND;
import static fr.croustyquizz.Attentes.PLAFOND_SECONDES;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.*;
import fr.croustyquizz.passage.CorpsPassage;
import fr.croustyquizz.tempsreel.*;
import java.lang.reflect.Type;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.apache.tomcat.websocket.WsWebSocketContainer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.*;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HTTP → PostgreSQL → commit → STOMP et capture de reconnexion, à trois Joueurs. Exige Docker. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("recette")
@Import({TestcontainersConfiguration.class, ConfigurationTroisJoueurs.class})
class KaraokeTempsReelTest {
    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired RegistreAbonnements abonnements;
    @Autowired ServiceKaraoke service;
    @Autowired Horloge horloge;
    @Autowired SocleDeManche socle;
    @Autowired RegistreServicesDeManche modes;
    @Autowired PilotageDeSoireeDemonstration pilotage;
    @Autowired MemoireDeCalageJpa calages;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @MockitoSpyBean PersistanceKaraokeJpa persistance;
    @MockitoSpyBean RegistreDesEnvois recus;
    final WsWebSocketContainer conteneur = new WsWebSocketContainer();
    final SimpleAsyncTaskExecutor executeur = new SimpleAsyncTaskExecutor("karaoke-stomp-");
    final List<WebSocketStompClient> clients = new ArrayList<>();
    final List<StompSession> sessions = new ArrayList<>();
    final UUID soiree = UUID.randomUUID();
    final Acteur animateur = new Acteur(Acteur.Type.ANIMATEUR, UUID.randomUUID(), soiree);
    final Acteur joueur = new Acteur(Acteur.Type.JOUEUR, joueursDe(soiree).getFirst(), soiree);

    @AfterEach void fermer() {
        sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
        clients.forEach(WebSocketStompClient::stop); executeur.close(); conteneur.destroy();
    }

    @Test void seulesLesMutationsValideesPublientLesVuesCompletesEtLaReconnexionLesRetrouve() throws Exception {
        var creation = envoyer(HttpMethod.POST, "/api/test/soirees/" + soiree + "/manches", animateur,
                Map.of("mode", "KARAOKE", "reglages", Map.of()), null);
        KaraokeHttpTest.verifierPrototype("creerMancheDeTest", creation, 201);
        UUID manche = UUID.fromString(json.readTree(creation.getBody()).path("mancheId").asString());
        var demarrage = envoyer(HttpMethod.POST, "/api/test/soirees/" + soiree + "/manches/" + manche + "/demarrer", animateur, null, UUID.randomUUID());
        KaraokeHttpTest.verifierPrototype("demarrerMancheDeTest", demarrage, 200);
        List<Abonnement> flux = new ArrayList<>();
        flux.add(abonner(animateur, Canaux.console(soiree), "console"));
        flux.add(abonner(new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree), Canaux.salle(soiree), "salle"));
        for (UUID id : joueursDe(soiree)) { flux.add(abonner(new Acteur(Acteur.Type.JOUEUR, id, soiree), Canaux.joueur(id), "manette")); }
        Map<Abonnement, Long> revisionsInitiales = new HashMap<>();
        for (var f : flux) {
            long revision = capturer(f).path("revision").asLong();
            assertThat(revision).isPositive();
            revisionsInitiales.put(f, revision);
        }
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var inscription = Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1));
        var reponse = envoyer(HttpMethod.POST, racine + "/passages", joueur, inscription, null);
        KaraokeHttpTest.verifier("inscrirePassage", reponse, 201);
        UUID passage = UUID.fromString(json.readTree(reponse.getBody()).path("passageId").asString());
        for (var f : flux) {
            JsonNode evenement = f.messages().poll(PLAFOND_SECONDES, TimeUnit.SECONDS);
            assertThat(evenement).isNotNull();
            assertThat(evenement.path("type").asString()).isEqualTo("file-attente-modifiee");
            assertThat(evenement.path("revision").asLong()).isEqualTo(revisionsInitiales.get(f) + 1);
            assertThat(evenement.at("/donnees/karaoke/nombreEnAttente").asLong()).isEqualTo(1);
            assertThat(evenement.toString()).doesNotContain("idLrclib", "lignesParoles", "Une ligne");
            assertThat(capturer(f).path("vue").toString()).isEqualTo(evenement.path("donnees").toString());
        }
        // Le 201 rejoué, un refus et une limite inchangée n'envoient aucun événement.
        KaraokeHttpTest.verifier("inscrirePassage", envoyer(HttpMethod.POST, racine + "/passages", joueur, inscription, null), 201);
        KaraokeHttpTest.verifier("inscrirePassage", envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(2)), null), 409);
        KaraokeHttpTest.verifier("reglerLimitePassages", envoyer(HttpMethod.PUT, racine + "/file-attente/limite", animateur,
                Map.of("limitePassagesEnAttente", 1), UUID.randomUUID()), 200);
        Object avant = service.instantane(soiree, manche);
        doThrow(new DataAccessResourceFailureException("Panne factice")).when(persistance).enregistrer(eq(manche), any());
        try {
            KaraokeHttpTest.verifier("retirerPassage", envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/retrait", animateur,
                    Map.of("numeroModification", 0), UUID.randomUUID()), 503);
        } finally { doCallRealMethod().when(persistance).enregistrer(eq(manche), any()); }
        assertThat(service.instantane(soiree, manche)).isEqualTo(avant);
        // Cette mutation sert aussi de barrière : elle doit être le seul événement suivant.
        KaraokeHttpTest.verifier("reglerLimitePassages", envoyer(HttpMethod.PUT, racine + "/file-attente/limite", animateur,
                Map.of("limitePassagesEnAttente", 2), UUID.randomUUID()), 200);
        for (var f : flux) {
            var evenement = f.messages().poll(PLAFOND_SECONDES, TimeUnit.SECONDS);
            assertThat(evenement).isNotNull(); assertThat(evenement.path("type").asString()).isEqualTo("limite-passages-modifiee");
            assertThat(evenement.path("revision").asLong()).isEqualTo(revisionsInitiales.get(f) + 2); assertThat(f.messages()).isEmpty();
            assertThat(capturer(f).path("vue").toString()).isEqualTo(evenement.path("donnees").toString());
        }
        flux.getFirst().session().disconnect();
        var reconnecte = abonner(animateur, Canaux.console(soiree), "console");
        var capture = capturer(reconnecte);
        assertThat(capture.path("revision").asLong()).isEqualTo(revisionsInitiales.get(flux.getFirst()) + 2);
        assertThat(capture.at("/vue/karaoke/limitePassagesEnAttente").asLong()).isEqualTo(2);
        assertThat(reconnecte.messages()).isEmpty();
    }

    @Test void lAccordRestePersonnelEtLInterdictionVautPourTouteLaSoiree() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1)), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String passage = json.readTree(inscription.getBody()).path("passageId").asString();
        String route = racine + "/passages/" + passage;
        String accord = route + "/accord-enregistrement";
        String autorisation = racine + "/autorisation-enregistrement";
        var autre = new Acteur(Acteur.Type.JOUEUR, joueursDe(soiree).get(1), soiree);
        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var manette = abonner(joueur, Canaux.joueur(joueur.identifiant()), "manette");
        var autreManette = abonner(autre, Canaux.joueur(autre.identifiant()), "manette");
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var flux = List.of(manette, autreManette, console, salle);
        var revisionSalle = capturer(salle).path("revision");
        assertThat(capturer(manette).at("/vue/karaoke/enregistrementAutorise").asBoolean()).isTrue();
        assertThat(capturer(manette).at("/vue/karaoke/mesAccordsEnregistrement").size()).isZero();

        var choix = Map.of("accord", true, "numeroModification", 0);
        UUID cle = UUID.randomUUID();
        var recu = envoyer(HttpMethod.PUT, accord, joueur, choix, cle);
        KaraokeHttpTest.verifier("definirAccordEnregistrement", recu, 200);
        assertThat(lireEvenement(manette, "accord-enregistrement-modifie")
                .at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        socle.registre().retirer(manche);
        assertThat(capturer(manette).at("/vue/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        assertThat(capturer(autreManette).at("/vue/karaoke/mesAccordsEnregistrement").size()).isZero();
        assertThat(capturer(console).at("/vue/karaoke").has("mesAccordsEnregistrement")).isFalse();
        assertThat(capturer(salle).at("/vue/karaoke").has("enregistrementAutorise")).isFalse();
        verifierRefusAccord(accord, autre, choix, 403, "ACCES_REFUSE");
        verifierRefusAccord(accord, joueur,
                Map.of("accord", true, "numeroModification", 0, "audio", "data:audio/webm;base64,AAAA"),
                400, "REQUETE_INVALIDE");
        // Un champ manquant ou un compteur négatif est refusé en 400, jamais en 500, même pour l'Interprète.
        verifierRefusAccord(accord, joueur, Map.of("accord", true), 400, "REQUETE_INVALIDE");
        verifierRefusAccord(accord, joueur, Map.of("accord", true, "numeroModification", -3), 400, "REQUETE_INVALIDE");

        KaraokeHttpTest.verifier("reglerAutorisationEnregistrement",
                envoyer(HttpMethod.PUT, autorisation, animateur, Map.of("autorise", false), UUID.randomUUID()), 200);
        for (var abonne : List.of(manette, autreManette, console)) {
            var vue = lireEvenement(abonne, "autorisation-enregistrement-modifiee");
            assertThat(vue.at("/karaoke/enregistrementAutorise").asBoolean()).isFalse();
        }
        // L'accord suspendu reste visible de son seul Interprète, pour qu'il puisse encore le retirer.
        assertThat(capturer(manette).at("/vue/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        assertThat(capturer(autreManette).at("/vue/karaoke/mesAccordsEnregistrement").size()).isZero();
        assertThat(capturer(salle).path("revision")).isEqualTo(revisionSalle);
        verifierRefusAccord(accord, joueur, choix, 409, "ENREGISTREMENT_INTERDIT");
        var rejeu = envoyer(HttpMethod.PUT, accord, joueur, choix, cle);
        KaraokeHttpTest.verifier("definirAccordEnregistrement", rejeu, 200);
        assertThat(json.readTree(rejeu.getBody())).isEqualTo(json.readTree(recu.getBody()));

        KaraokeHttpTest.verifier("reglerAutorisationEnregistrement",
                envoyer(HttpMethod.PUT, autorisation, animateur, Map.of("autorise", true), UUID.randomUUID()), 200);
        // L'interdiction suspend l'accord sans l'effacer : il revient avec l'autorisation.
        assertThat(lireEvenement(manette, "autorisation-enregistrement-modifiee")
                .at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        lireEvenement(autreManette, "autorisation-enregistrement-modifiee");
        lireEvenement(console, "autorisation-enregistrement-modifiee");
        // Hors interdiction, un retrait publie une vue sans accord, puis l'accord se redonne.
        KaraokeHttpTest.verifier("definirAccordEnregistrement", envoyer(HttpMethod.PUT, accord, joueur,
                Map.of("accord", false, "numeroModification", 0), UUID.randomUUID()), 200);
        assertThat(lireEvenement(manette, "accord-enregistrement-modifie")
                .at("/karaoke/mesAccordsEnregistrement").size()).isZero();
        KaraokeHttpTest.verifier("definirAccordEnregistrement", envoyer(HttpMethod.PUT, accord, joueur, choix, UUID.randomUUID()), 200);
        assertThat(lireEvenement(manette, "accord-enregistrement-modifie")
                .at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        // Pendant l'interdiction, le retrait est accepté et publié à sa seule Manette : l'accord suspendu ne revient plus.
        KaraokeHttpTest.verifier("reglerAutorisationEnregistrement",
                envoyer(HttpMethod.PUT, autorisation, animateur, Map.of("autorise", false), UUID.randomUUID()), 200);
        for (var abonne : List.of(manette, autreManette, console)) { lireEvenement(abonne, "autorisation-enregistrement-modifiee"); }
        var retrait = envoyer(HttpMethod.PUT, accord, joueur, Map.of("accord", false, "numeroModification", 0), UUID.randomUUID());
        KaraokeHttpTest.verifier("definirAccordEnregistrement", retrait, 200);
        assertThat(json.readTree(retrait.getBody()).path("accord").asBoolean()).isFalse();
        var sansAccord = lireEvenement(manette, "accord-enregistrement-modifie");
        assertThat(sansAccord.at("/karaoke/enregistrementAutorise").asBoolean()).isFalse();
        assertThat(sansAccord.at("/karaoke/mesAccordsEnregistrement").size()).isZero();
        KaraokeHttpTest.verifier("reglerAutorisationEnregistrement",
                envoyer(HttpMethod.PUT, autorisation, animateur, Map.of("autorise", true), UUID.randomUUID()), 200);
        assertThat(lireEvenement(manette, "autorisation-enregistrement-modifiee")
                .at("/karaoke/mesAccordsEnregistrement").size()).isZero();
        lireEvenement(autreManette, "autorisation-enregistrement-modifiee");
        lireEvenement(console, "autorisation-enregistrement-modifiee");
        var appel = envoyer(HttpMethod.POST, route + "/appel", animateur, Map.of("numeroModification", 0), UUID.randomUUID());
        KaraokeHttpTest.verifier("appelerPassage", appel, 200);
        for (var abonne : flux) { lireEvenement(abonne, "passage-appele"); }
        // Pendant l'appel, l'accord reste possible avec le numéro de modification du Passage appelé.
        KaraokeHttpTest.verifier("definirAccordEnregistrement", envoyer(HttpMethod.PUT, accord, joueur,
                Map.of("accord", true, "numeroModification", 1), UUID.randomUUID()), 200);
        assertThat(lireEvenement(manette, "accord-enregistrement-modifie")
                .at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        KaraokeHttpTest.verifier("confirmerPresencePassage", envoyer(HttpMethod.POST, route + "/presence", joueur,
                Map.of("envoiId", UUID.randomUUID(), "etapeId", json.readTree(appel.getBody()).path("etapeId").asString(),
                        "numeroModification", 1), null), 200);
        // Le départ garde l'accord : c'est lui qui déclenche la prise sur la Manette.
        var depart = lireEvenement(manette, "passage-demarre");
        assertThat(depart.at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        assertThat(depart.at("/karaoke/courant/etat").asString()).isEqualTo("EN_COURS");
        assertThat(lireEvenement(autreManette, "passage-demarre").at("/karaoke/mesAccordsEnregistrement").size()).isZero();
        lireEvenement(console, "passage-demarre");
        lireEvenement(salle, "passage-demarre");
        verifierRefusAccord(accord, joueur, Map.of("accord", false, "numeroModification", 2), 409, "COMMANDE_PERIMEE");

        KaraokeHttpTest.verifier("reglerAutorisationEnregistrement",
                envoyer(HttpMethod.PUT, autorisation, animateur, Map.of("autorise", false), UUID.randomUUID()), 200);
        // Une interdiction en plein Passage suspend l'accord : la Manette arrête sa prise sur enregistrementAutorise.
        var interdiction = lireEvenement(manette, "autorisation-enregistrement-modifiee");
        assertThat(interdiction.at("/karaoke/enregistrementAutorise").asBoolean()).isFalse();
        assertThat(interdiction.at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        lireEvenement(autreManette, "autorisation-enregistrement-modifiee");
        lireEvenement(console, "autorisation-enregistrement-modifiee");
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(180));
        for (var abonne : flux) { lireEvenement(abonne, "passage-termine"); }
        KaraokeHttpTest.verifier("piloterManche", envoyer(HttpMethod.POST, racine + "/commandes", animateur,
                Map.of("action", "TERMINER"), UUID.randomUUID()), 200);
        for (var abonne : flux) { lireEvenement(abonne, "manche-terminee"); }
        UUID suivante = service.creer(soiree, Map.of());
        service.demarrer(suivante, new EnvoiDeCommande(animateur, "/demarrer-suivante", UUID.randomUUID(), Map.of()));
        assertThat(lireEvenement(manette, "manche-demarree").at("/karaoke/enregistrementAutorise").asBoolean()).isFalse();
    }

    private void verifierRefusAccord(String route, Acteur acteur, Map<String, ?> choix, int statut, String code) throws Exception {
        var refus = envoyer(HttpMethod.PUT, route, acteur, choix, UUID.randomUUID());
        KaraokeHttpTest.verifier("definirAccordEnregistrement", refus, statut);
        assertThat(json.readTree(refus.getBody()).path("code").asString()).isEqualTo(code);
    }

    @Test void demarrerUneMancheDansUneAutreSoireeNeChangePasLaRevisionDeLaManette() throws Exception {
        var manette = abonner(joueur, Canaux.joueur(joueur.identifiant()), "manette");
        var revision = capturer(manette).path("revision");

        UUID autreSoiree = UUID.randomUUID();
        var autreAnimateur = new Acteur(Acteur.Type.ANIMATEUR, UUID.randomUUID(), autreSoiree);
        UUID manche = service.creer(autreSoiree, Map.of());
        assertThat(service.demarrer(manche, new EnvoiDeCommande(autreAnimateur, "/demarrer", UUID.randomUUID(), Map.of())))
                .isInstanceOf(Accepte.class);

        assertThat(capturer(manette).path("revision")).isEqualTo(revision);
    }

    @Test
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void leCyclePublieUneSeuleFinApresRestaurationEtReserveLaLectureEtLeCalageASesDestinations() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var manette = abonner(joueur, Canaux.joueur(joueur.identifiant()), "manette");
        var flux = List.of(console, salle, manette);

        var inscription = envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1)), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        UUID passage = UUID.fromString(json.readTree(inscription.getBody()).path("passageId").asString());
        for (var abonne : flux) { lireEvenement(abonne, "file-attente-modifiee"); }
        String route = racine + "/passages/" + passage;
        var appel = envoyer(HttpMethod.POST, route + "/appel", animateur, Map.of("numeroModification", 0), UUID.randomUUID());
        KaraokeHttpTest.verifier("appelerPassage", appel, 200);
        String etape = json.readTree(appel.getBody()).path("etapeId").asString();
        for (var abonne : flux) { lireEvenement(abonne, "passage-appele"); }
        assertThat(capturer(manette).at("/vue/karaoke/peutConfirmerPresence").asBoolean()).isTrue();
        var captureAppel = capturer(salle);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(31));
        var apresEcheance = capturer(salle);
        assertThat(apresEcheance.path("revision")).isEqualTo(captureAppel.path("revision"));
        assertThat(apresEcheance.path("vue")).isEqualTo(captureAppel.path("vue"));

        UUID lecteur = UUID.randomUUID();
        var designation = Map.of("lecteurId", lecteur);
        KaraokeHttpTest.verifier("designerLecteurChanson",
                envoyer(HttpMethod.PUT, racine + "/lecteur", ecran, designation, UUID.randomUUID()), 200);
        lireEvenement(salle, "lecture-chanson-modifiee");
        lireEvenement(console, "lecture-chanson-modifiee");
        KaraokeHttpTest.verifier("designerLecteurChanson",
                envoyer(HttpMethod.PUT, racine + "/lecteur", ecran, designation, UUID.randomUUID()), 200);

        String corps = """
                {"lecteurId":"%s","etapeId":"%s","numeroModification":1,"source":"FICHIER_LOCAL",
                 "fichier":{"nom":"Chanson-temps-reel.mp3","tailleOctets":120,"dureeMs":180000},"motifParolesSeules":null}
                """.formatted(lecteur, etape);
        var declaration = envoyer(HttpMethod.POST, route + "/lecture", ecran, corps, UUID.randomUUID());
        KaraokeHttpTest.verifier("declarerLectureChanson", declaration, 200);
        String lecture = json.readTree(declaration.getBody()).path("lectureId").asString();
        assertThat(lireEvenement(salle, "lecture-chanson-modifiee").at("/karaoke/paroles").isNull()).isTrue();
        assertThat(lireEvenement(console, "lecture-chanson-modifiee").at("/karaoke/fichierLocal/nom").asString()).isEqualTo("Chanson-temps-reel.mp3");

        var presence = Map.of("envoiId", UUID.randomUUID(), "etapeId", etape, "numeroModification", 1);
        KaraokeHttpTest.verifier("confirmerPresencePassage", envoyer(HttpMethod.POST, route + "/presence", joueur, presence, null), 200);
        var vueSalle = lireEvenement(salle, "passage-demarre");
        assertThat(vueSalle.at("/karaoke/paroles/lignes").size()).isPositive();
        assertThat(vueSalle.toString()).doesNotContain("Chanson-temps-reel.mp3", "versionSourceId");
        var vueConsole = lireEvenement(console, "passage-demarre");
        assertThat(vueConsole.at("/karaoke/peutCaler").asBoolean()).isTrue();
        assertThat(vueConsole.toString()).doesNotContain("Une ligne", "versionSourceId");
        var vueManette = lireEvenement(manette, "passage-demarre");
        assertThat(vueManette.toString()).doesNotContain("lectureId", "Une ligne", "Chanson-temps-reel.mp3");

        var position = Map.of("etapeId", etape, "lectureId", lecture);
        KaraokeHttpTest.verifier("marquerDebutParoles",
                envoyer(HttpMethod.POST, route + "/calage/debut", animateur, position, UUID.randomUUID()), 200);
        lireEvenement(salle, "calage-chanson-modifie");
        lireEvenement(console, "calage-chanson-modifie");

        var correction = Map.of("etapeId", etape, "lectureId", lecture, "numeroModificationCalage", 0, "sens", "RETARDER");
        UUID idCorrection = UUID.randomUUID();
        var transaction = new org.springframework.transaction.support.TransactionTemplate(socle.transactions());
        String chansonId = IdentifiantsChanson.encoder(1);
        String nomFichier = "Chanson-temps-reel.mp3";
        doThrow(new DataAccessResourceFailureException("Panne factice")).when(persistance).enregistrer(eq(manche), any());
        try {
            var echec = envoyer(HttpMethod.POST, route + "/calage/correction", animateur, correction, idCorrection);
            KaraokeHttpTest.verifier("corrigerCalage", echec, 503);
            assertThat(json.readTree(echec.getBody()).path("code").asString()).isEqualTo("SERVICE_INDISPONIBLE");
        } finally { doCallRealMethod().when(persistance).enregistrer(eq(manche), any()); }
        transaction.executeWithoutResult(s -> assertThat(calages.lire(chansonId, 1, nomFichier, 120)).isZero());
        KaraokeHttpTest.verifier("corrigerCalage",
                envoyer(HttpMethod.POST, route + "/calage/correction", animateur, correction, idCorrection), 200);
        assertThat(lireEvenement(salle, "calage-chanson-modifie").at("/karaoke/lecture/decalageMs").asLong()).isEqualTo(100);
        lireEvenement(console, "calage-chanson-modifie");
        transaction.executeWithoutResult(s -> assertThat(calages.lire(chansonId, 1, nomFichier, 120)).isEqualTo(100));

        var erreur = Map.of("lecteurId", lecteur, "etapeId", etape, "lectureId", lecture);
        UUID idErreur = UUID.randomUUID();
        var avant = service.instantane(soiree, manche);
        doThrow(new DataAccessResourceFailureException("Panne factice")).when(persistance).enregistrer(eq(manche), any());
        try {
            KaraokeHttpTest.verifier("signalerErreurLectureChanson",
                    envoyer(HttpMethod.POST, route + "/erreur-lecture", ecran, erreur, idErreur), 503);
        } finally { doCallRealMethod().when(persistance).enregistrer(eq(manche), any()); }
        assertThat(socle.depot().charger(manche).getEtat()).isEqualTo(EtatManche.EN_COURS);
        assertThat(service.instantane(soiree, manche)).isEqualTo(avant);
        KaraokeHttpTest.verifier("signalerErreurLectureChanson",
                envoyer(HttpMethod.POST, route + "/erreur-lecture", ecran, erreur, idErreur), 200);
        assertThat(lireEvenement(salle, "lecture-chanson-modifiee").at("/karaoke/courant/etat").asString()).isEqualTo("EN_PAUSE");
        var consoleEnErreur = lireEvenement(console, "lecture-chanson-modifiee");
        assertThat(consoleEnErreur.at("/karaoke/peutReprendreEnParolesSeules").asBoolean()).isTrue();
        assertThat(consoleEnErreur.at("/karaoke/peutReprendre").asBoolean()).isFalse();
        lireEvenement(manette, "lecture-chanson-modifiee");

        KaraokeHttpTest.verifier("reprendreEnParolesSeules",
                envoyer(HttpMethod.POST, route + "/paroles-seules", animateur, position, UUID.randomUUID()), 200);
        for (var abonne : flux) { lireEvenement(abonne, "lecture-chanson-modifiee"); }
        socle.registre().retirer(manche);
        var restaure = (InstantaneKaraoke) service.instantane(soiree, manche);
        assertThat(restaure.lectures().get(passage).motifParolesSeules()).isEqualTo(MotifParolesSeules.ERREUR_LECTURE);
        Map<Abonnement, Long> revisionsAvantFin = new HashMap<>();
        for (var abonne : flux) {
            revisionsAvantFin.put(abonne, capturer(abonne).path("revision").asLong());
        }
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(180));
        for (var abonne : flux) {
            var terminee = lireEvenement(abonne, "passage-termine");
            assertThat(terminee.at("/karaoke/courant/etat").asString()).isEqualTo("TERMINE");
        }
        var signalTardif = envoyer(HttpMethod.POST, route + "/fin-lecture", ecran,
                Map.of("lecteurId", lecteur, "etapeId", etape, "lectureId", lecture, "positionMs", 180_000), UUID.randomUUID());
        KaraokeHttpTest.verifier("signalerFinLectureChanson", signalTardif, 409);
        assertThat(json.readTree(signalTardif.getBody()).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
        assertThat(capturer(salle).at("/vue/karaoke/lecture").isNull()).isTrue();
        for (var abonne : flux) {
            assertThat(capturer(abonne).path("revision").asLong()).isEqualTo(revisionsAvantFin.get(abonne) + 1);
        }
    }

    @Test void leNombreVaALaSalleEtALaConsoleEtLaMoyenneAtoutesLesDestinationsALaCloture() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1)), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String route = racine + "/passages/" + json.readTree(inscription.getBody()).path("passageId").asString();
        var appel = envoyer(HttpMethod.POST, route + "/appel", animateur, Map.of("numeroModification", 0), UUID.randomUUID());
        KaraokeHttpTest.verifier("appelerPassage", appel, 200);
        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var votant = new Acteur(Acteur.Type.JOUEUR, ConfigurationTroisJoueurs.joueursDe(soiree).get(1), soiree);
        var autre = new Acteur(Acteur.Type.JOUEUR, ConfigurationTroisJoueurs.joueursDe(soiree).get(2), soiree);
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var interprete = abonner(joueur, Canaux.joueur(joueur.identifiant()), "manette");
        var manette = abonner(votant, Canaux.joueur(votant.identifiant()), "manette");
        var autreManette = abonner(autre, Canaux.joueur(autre.identifiant()), "manette");
        var flux = List.of(salle, console, interprete, manette, autreManette);
        KaraokeHttpTest.verifier("confirmerPresencePassage", envoyer(HttpMethod.POST, route + "/presence", joueur,
                Map.of("envoiId", UUID.randomUUID(), "etapeId", json.readTree(appel.getBody()).path("etapeId").asString(),
                        "numeroModification", 1), null), 200);
        for (var abonne : flux) { lireEvenement(abonne, "passage-demarre"); }
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(180));
        for (var abonne : flux) { lireEvenement(abonne, "passage-termine"); }

        var corps = Map.of("envoiId", UUID.randomUUID(), "numeroModification", 3, "note", 4);
        KaraokeHttpTest.verifier("voterPassage", envoyer(HttpMethod.POST, route + "/vote", votant, corps, null), 200);
        for (var abonne : List.of(salle, console)) {
            var vote = lireEvenement(abonne, "vote-enregistre").at("/karaoke/votes/0");
            assertThat(vote.path("nombreVotes").asInt()).isEqualTo(1);
            assertThat(vote.path("moyenneDixiemes").isNull()).isTrue();
        }
        var voteManette = lireEvenement(manette, "vote-enregistre").at("/karaoke/votes/0");
        assertThat(voteManette.path("maNote").asInt()).isEqualTo(4);
        assertThat(voteManette.path("nombreVotes").isNull()).isTrue();
        assertThat(voteManette.path("moyenneDixiemes").isNull()).isTrue();
        socle.registre().retirer(manche);
        assertThat(service.instantane(soiree, manche)).isInstanceOf(InstantaneKaraoke.class);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(30));
        for (var abonne : flux) {
            var vote = lireEvenement(abonne, "vote-clos").at("/karaoke/votes/0");
            assertThat(vote.path("moyenneDixiemes").asInt()).isEqualTo(40);
            assertThat(vote.path("nombreVotes").asInt()).isEqualTo(1);
        }
        assertThat(capturer(autreManette).at("/vue/karaoke/votes/0/maNote").isNull()).isTrue();
    }

    @Test void publieLePalmaresApresLaFinEtLeRetireAuDemarrageSuivant() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        UUID suivante = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var votant = new Acteur(Acteur.Type.JOUEUR, joueursDe(soiree).get(1), soiree);
        jouerEtNoter(racine, votant, 1, 3);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(30));
        jouerEtNoter(racine, votant, 2, 5);
        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var manette = abonner(votant, Canaux.joueur(votant.identifiant()), "manette");
        assertThat(capturer(salle).at("/vue/palmaresKaraoke").isNull()).isTrue();
        assertThat(capturer(console).at("/vue/palmaresKaraoke").isNull()).isTrue();
        assertThat(capturer(salle).at("/vue/karaoke/votes/0/etat").asString()).isEqualTo("OUVERT");

        KaraokeHttpTest.verifier("piloterManche", envoyer(HttpMethod.POST, racine + "/commandes", animateur,
                Map.of("action", "TERMINER"), UUID.randomUUID()), 200);
        var vueSalle = lireEvenement(salle, "manche-terminee");
        assertThat(vueSalle.path("karaoke").isNull()).isTrue();
        assertThat(vueSalle.path("classement").isEmpty()).isTrue();
        var palmares = vueSalle.path("palmaresKaraoke");
        assertThat(palmares.size()).isEqualTo(2);
        assertThat(palmares.get(0).path("moyenneDixiemes").asInt()).isEqualTo(50);
        assertThat(palmares.get(0).path("numero").asInt()).isEqualTo(2);
        assertThat(palmares.get(0).path("rang").asInt()).isEqualTo(1);
        assertThat(palmares.get(1).path("moyenneDixiemes").asInt()).isEqualTo(30);
        assertThat(palmares.get(1).path("numero").asInt()).isEqualTo(1);
        assertThat(palmares.get(1).path("rang").asInt()).isEqualTo(2);
        assertThat(lireEvenement(console, "manche-terminee").path("palmaresKaraoke")).isEqualTo(palmares);
        assertThat(lireEvenement(manette, "manche-terminee").has("palmaresKaraoke")).isFalse();

        assertThat(service.demarrer(suivante, new EnvoiDeCommande(animateur, "/demarrer-suivante", UUID.randomUUID(), Map.of())))
                .isInstanceOf(Accepte.class);
        assertThat(lireEvenement(salle, "manche-demarree").path("palmaresKaraoke").isNull()).isTrue();
        assertThat(lireEvenement(console, "manche-demarree").path("palmaresKaraoke").isNull()).isTrue();
        assertThat(lireEvenement(manette, "manche-demarree").has("palmaresKaraoke")).isFalse();
    }

    private void jouerEtNoter(String racine, Acteur votant, long chanson, int note) throws Exception {
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(chanson)), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String route = racine + "/passages/" + json.readTree(inscription.getBody()).path("passageId").asString();
        var appel = envoyer(HttpMethod.POST, route + "/appel", animateur, Map.of("numeroModification", 0), UUID.randomUUID());
        KaraokeHttpTest.verifier("appelerPassage", appel, 200);
        KaraokeHttpTest.verifier("confirmerPresencePassage", envoyer(HttpMethod.POST, route + "/presence", joueur,
                Map.of("envoiId", UUID.randomUUID(), "etapeId", json.readTree(appel.getBody()).path("etapeId").asString(),
                        "numeroModification", 1), null), 200);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(180));
        KaraokeHttpTest.verifier("voterPassage", envoyer(HttpMethod.POST, route + "/vote", votant,
                Map.of("envoiId", UUID.randomUUID(), "numeroModification", 3, "note", note), null), 200);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void leMinuteurRestaureEnAutomatiquePublieUnSeulAppelAToutesLesDestinations(boolean presenceConfirmee) throws Exception {
        pilotage.choisir(soiree, true);
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var autre = new Acteur(Acteur.Type.JOUEUR, ConfigurationTroisJoueurs.joueursDe(soiree).get(1), soiree);
        var premiere = envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1)), null);
        var seconde = envoyer(HttpMethod.POST, racine + "/passages", autre,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(2)), null);
        KaraokeHttpTest.verifier("inscrirePassage", premiere, 201);
        KaraokeHttpTest.verifier("inscrirePassage", seconde, 201);
        String premier = json.readTree(premiere.getBody()).path("passageId").asString();
        String suivant = json.readTree(seconde.getBody()).path("passageId").asString();
        if (presenceConfirmee) {
            var instantane = (InstantaneKaraoke) service.instantane(soiree, manche);
            KaraokeHttpTest.verifier("confirmerPresencePassage",
                    envoyer(HttpMethod.POST, racine + "/passages/" + premier + "/presence", joueur,
                            Map.of("envoiId", UUID.randomUUID(), "etapeId", instantane.cycle().etapeId(), "numeroModification", 1), null), 200);
        }

        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var flux = new ArrayList<>(List.of(salle, console));
        for (UUID joueurId : ConfigurationTroisJoueurs.joueursDe(soiree)) {
            var manette = new Acteur(Acteur.Type.JOUEUR, joueurId, soiree);
            flux.add(abonner(manette, Canaux.joueur(joueurId), "manette"));
        }
        var revisions = new ArrayList<Long>();
        for (var abonne : flux) { revisions.add(capturer(abonne).path("revision").asLong()); }
        var avantEviction = service.instantane(soiree, manche);
        socle.registre().retirer(manche);
        assertThat(service.instantane(soiree, manche)).isEqualTo(avantEviction);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(presenceConfirmee ? 180 : 30));

        for (int i = 0; i < flux.size(); i++) {
            var abonne = flux.get(i);
            var vue = lireEvenement(abonne, "passage-appele");
            assertThat(vue.at("/karaoke/courant/passageId").asString()).isEqualTo(suivant);
            assertThat(vue.at("/karaoke/courant/etat").asString()).isEqualTo("APPELE");
            assertThat(capturer(abonne).path("revision").asLong()).isEqualTo(revisions.get(i) + 1);
            assertThat(abonne.messages()).isEmpty();
            if (!presenceConfirmee) {
                assertThat(vue.at("/karaoke/votes").isEmpty()).isTrue();
            } else if (abonne == console) {
                assertThat(vue.at("/karaoke/votes/0/passageId").asString()).isEqualTo(premier);
                assertThat(vue.at("/karaoke/votes/0/etat").asString()).isEqualTo("OUVERT");
            }
        }
        // Les essais partagent l’Horloge et les identifiants de Joueurs de démonstration.
        var etape = ((InstantaneKaraoke) service.instantane(soiree, manche)).cycle().etapeId();
        KaraokeHttpTest.verifier("piloterManche", envoyer(HttpMethod.POST, racine + "/commandes", animateur,
                Map.of("action", "TERMINER", "etapeId", etape), UUID.randomUUID()), 200);
    }

    @Test void lesSuggestionsRegroupeesRestentDansLaConsoleJusquAuRetrait() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String suggestions = "/api/soirees/" + soiree + "/manches/" + manche + "/suggestions";
        var autre = new Acteur(Acteur.Type.JOUEUR, joueursDe(soiree).get(1), soiree);
        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var manette = abonner(joueur, Canaux.joueur(joueur.identifiant()), "manette");
        long revisionSalle = capturer(salle).path("revision").asLong();
        long revisionManette = capturer(manette).path("revision").asLong();

        var corps = Map.of("titre", "  Éclat\u00a0   du soir ", "artiste", " Les Accords  ");
        var invalide = Map.of("titre", "É".repeat(121), "artiste", "Les Accords");
        KaraokeHttpTest.verifier("suggererChanson",
                envoyer(HttpMethod.POST, suggestions, joueur, invalide, UUID.randomUUID()), 400);
        KaraokeHttpTest.verifier("suggererChanson",
                envoyer(HttpMethod.POST, suggestions, animateur, corps, UUID.randomUUID()), 403);

        UUID envoi = UUID.randomUUID();
        doThrow(new DataAccessResourceFailureException("Panne factice du reçu")).when(recus)
                .enregistrer(argThat(commande -> envoi.equals(commande.envoiId())), any(), any());
        try {
            KaraokeHttpTest.verifier("suggererChanson",
                    envoyer(HttpMethod.POST, suggestions, joueur, corps, envoi), 503);
            assertThat(capturer(console).at("/vue/karaoke/suggestions").size()).isZero();
        } finally {
            doCallRealMethod().when(recus)
                    .enregistrer(argThat(commande -> envoi.equals(commande.envoiId())), any(), any());
        }

        var recue = envoyer(HttpMethod.POST, suggestions, joueur, corps, envoi);
        assertThat(recue.getStatusCode().value()).isEqualTo(200);
        KaraokeHttpTest.verifier("suggererChanson", recue, 200);
        JsonNode premiere = lireEvenement(console, "suggestions-chansons-modifiees").at("/karaoke/suggestions/0");
        assertThat(premiere.path("titre").asString()).isEqualTo("Éclat du soir");
        assertThat(premiere.path("artiste").asString()).isEqualTo("Les Accords");
        assertThat(premiere.path("nombreJoueurs").asLong()).isEqualTo(1);
        assertThat(premiere.propertyNames()).containsExactlyInAnyOrder("suggestionId", "titre", "artiste", "nombreJoueurs");
        var rejeu = envoyer(HttpMethod.POST, suggestions, joueur, corps, envoi);
        KaraokeHttpTest.verifier("suggererChanson", rejeu, 200);
        assertThat(json.readTree(rejeu.getBody())).isEqualTo(json.readTree(recue.getBody()));

        var doubleNormalise = Map.of("titre", "ECLAT du soir", "artiste", "les accords");
        KaraokeHttpTest.verifier("suggererChanson",
                envoyer(HttpMethod.POST, suggestions, joueur, doubleNormalise, UUID.randomUUID()), 200);
        KaraokeHttpTest.verifier("suggererChanson",
                envoyer(HttpMethod.POST, suggestions, autre, doubleNormalise, UUID.randomUUID()), 200);
        JsonNode groupe = lireEvenement(console, "suggestions-chansons-modifiees").at("/karaoke/suggestions");
        assertThat(groupe.size()).isEqualTo(1);
        assertThat(groupe.get(0).path("suggestionId")).isEqualTo(premiere.path("suggestionId"));
        assertThat(groupe.get(0).path("nombreJoueurs").asLong()).isEqualTo(2);
        assertThat(groupe.get(0).path("titre").asString()).isEqualTo("Éclat du soir");

        String retrait = suggestions + "/" + premiere.path("suggestionId").asString() + "/retrait";
        KaraokeHttpTest.verifier("retirerSuggestionChanson",
                envoyer(HttpMethod.POST, retrait, joueur, Map.of("nombreJoueurs", 2), UUID.randomUUID()), 403);
        var perime = envoyer(HttpMethod.POST, retrait, animateur, Map.of("nombreJoueurs", 1), UUID.randomUUID());
        KaraokeHttpTest.verifier("retirerSuggestionChanson", perime, 409);
        assertThat(json.readTree(perime.getBody()).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
        KaraokeHttpTest.verifier("retirerSuggestionChanson",
                envoyer(HttpMethod.POST, retrait, animateur, Map.of("nombreJoueurs", 2), UUID.randomUUID()), 200);
        assertThat(lireEvenement(console, "suggestions-chansons-modifiees").at("/karaoke/suggestions").size()).isZero();

        for (var abonne : List.of(salle, manette)) {
            var capture = capturer(abonne);
            assertThat(capture.at("/vue/karaoke/suggestions").isMissingNode()).isTrue();
            assertThat(capture.path("revision").asLong()).isEqualTo(abonne == salle ? revisionSalle : revisionManette);
            assertThat(abonne.messages()).isEmpty();
        }
    }

    @Test void lesFavorisDeLaSoireeRemontentDansLesDeuxRecherches() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String programme = "/api/soirees/" + soiree + "/manches/";
        String catalogue = programme + manche + "/chansons";
        var console = abonner(animateur, Canaux.console(soiree), "console");
        String premiere = IdentifiantsChanson.encoder(1);
        String seconde = IdentifiantsChanson.encoder(2);
        String favori = catalogue + "/" + seconde + "/favori";
        var ajout = Map.of("favorite", true);

        assertThat(rechercher(catalogue, joueur)).containsExactly(premiere, seconde);
        KaraokeHttpTest.verifier("definirFavoriChanson",
                envoyer(HttpMethod.PUT, favori, joueur, ajout, UUID.randomUUID()), 403);
        KaraokeHttpTest.verifier("definirFavoriChanson",
                envoyer(HttpMethod.PUT, catalogue + "/" + IdentifiantsChanson.encoder(404) + "/favori",
                        animateur, ajout, UUID.randomUUID()), 404);
        KaraokeHttpTest.verifier("definirFavoriChanson",
                envoyer(HttpMethod.PUT, favori, animateur, ajout, UUID.randomUUID()), 200);
        assertThat(lireEvenement(console, "favoris-chansons-modifies").at("/karaoke/chansonsFavorites/0").asString())
                .isEqualTo(seconde);
        assertThat(rechercher(catalogue, animateur)).containsExactly(seconde, premiere);
        assertThat(rechercher(catalogue, joueur)).containsExactly(seconde, premiere);
        var rechercheAvecFavori = envoyer(HttpMethod.GET, catalogue + "?recherche=Chanson&rechercheId=" + UUID.randomUUID(),
                animateur, null, null);
        KaraokeHttpTest.verifier("rechercherChansons", rechercheAvecFavori, 200);
        assertThat(json.readTree(rechercheAvecFavori.getBody()).path("ordrePertinence").valueStream()
                .map(JsonNode::asString).toList()).containsExactly(premiere, seconde);

        UUID autreSoiree = UUID.randomUUID();
        var autreAnimateur = new Acteur(Acteur.Type.ANIMATEUR, animateur.identifiant(), autreSoiree);
        UUID autreManche = service.creer(autreSoiree, Map.of());
        service.demarrer(autreManche, new EnvoiDeCommande(autreAnimateur, "/demarrer", UUID.randomUUID(), Map.of()));
        assertThat(rechercher("/api/soirees/" + autreSoiree + "/manches/" + autreManche + "/chansons", autreAnimateur))
                .containsExactly(premiere, seconde);

        KaraokeHttpTest.verifier("definirFavoriChanson",
                envoyer(HttpMethod.PUT, favori, animateur, ajout, UUID.randomUUID()), 200);
        KaraokeHttpTest.verifier("definirFavoriChanson",
                envoyer(HttpMethod.PUT, favori, animateur, Map.of("favorite", false), UUID.randomUUID()), 200);
        assertThat(lireEvenement(console, "favoris-chansons-modifies").at("/karaoke/chansonsFavorites").size()).isZero();
        assertThat(rechercher(catalogue, joueur)).containsExactly(premiere, seconde);

        KaraokeHttpTest.verifier("definirFavoriChanson",
                envoyer(HttpMethod.PUT, favori, animateur, ajout, UUID.randomUUID()), 200);
        lireEvenement(console, "favoris-chansons-modifies");
        KaraokeHttpTest.verifier("piloterManche", envoyer(HttpMethod.POST, programme + manche + "/commandes",
                animateur, Map.of("action", "TERMINER"), UUID.randomUUID()), 200);
        UUID suivante = service.creer(soiree, Map.of());
        service.demarrer(suivante, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        assertThat(rechercher(programme + suivante + "/chansons", joueur)).containsExactly(seconde, premiere);
    }

    @Test void unJoueurParticipeACinqGroupesOuvertsEtLaSoireeEnCompteCinquante() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String suggestions = "/api/soirees/" + soiree + "/manches/" + manche + "/suggestions";
        var autre = new Acteur(Acteur.Type.JOUEUR, joueursDe(soiree).get(1), soiree);
        var console = abonner(animateur, Canaux.console(soiree), "console");
        for (int i = 1; i <= 5; i++) {
            KaraokeHttpTest.verifier("suggererChanson", suggerer(suggestions, joueur, "Envie " + i), 200);
            lireEvenement(console, "suggestions-chansons-modifiees");
        }
        refuserLimite(console, suggerer(suggestions, joueur, "Envie 6"), 5, 5);

        KaraokeHttpTest.verifier("suggererChanson", suggerer(suggestions, autre, "Envie 6"), 200);
        lireEvenement(console, "suggestions-chansons-modifiees");
        refuserLimite(console, suggerer(suggestions, joueur, "ENVIE 6"), 6, 6);
        KaraokeHttpTest.verifier("suggererChanson", suggerer(suggestions, joueur, "envie 1"), 200);
        assertThat(console.messages().poll(300, TimeUnit.MILLISECONDS)).isNull();

        for (int i = 7; i <= 50; i++) {
            UUID groupe = UUID.randomUUID();
            jdbc.update("INSERT INTO karaoke_suggestion_chanson VALUES (?, ?, ?, 'Les Accords', ?, 'les accords')",
                    groupe, soiree, "Semée " + i, "semee " + i);
            jdbc.update("INSERT INTO karaoke_demande_chanson VALUES (?, ?)", groupe, UUID.randomUUID());
        }
        refuserLimite(console, suggerer(suggestions, autre, "Envie 51"), 50, 50);
        KaraokeHttpTest.verifier("suggererChanson", suggerer(suggestions, autre, "Envie 1"), 200);
        JsonNode groupes = lireEvenement(console, "suggestions-chansons-modifiees").at("/karaoke/suggestions");
        assertThat(groupes.size()).isEqualTo(50);
        assertThat(groupes.get(0).path("titre").asString()).isEqualTo("Envie 1");
        assertThat(groupes.get(0).path("nombreJoueurs").asLong()).isEqualTo(2);
        assertThat(console.messages().poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test void lApostropheDroiteEtLApostropheCourbeFormentUnSeulGroupe() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String suggestions = "/api/soirees/" + soiree + "/manches/" + manche + "/suggestions";
        var autre = new Acteur(Acteur.Type.JOUEUR, joueursDe(soiree).get(1), soiree);
        var console = abonner(animateur, Canaux.console(soiree), "console");
        KaraokeHttpTest.verifier("suggererChanson", envoyer(HttpMethod.POST, suggestions, joueur,
                Map.of("titre", "J'ai demandé à la lune", "artiste", "Indochine"), UUID.randomUUID()), 200);
        lireEvenement(console, "suggestions-chansons-modifiees");
        KaraokeHttpTest.verifier("suggererChanson", envoyer(HttpMethod.POST, suggestions, autre,
                Map.of("titre", "J\u2019ai demandé à la lune", "artiste", "Indochine"), UUID.randomUUID()), 200);
        JsonNode groupes = lireEvenement(console, "suggestions-chansons-modifiees").at("/karaoke/suggestions");
        assertThat(groupes.size()).isEqualTo(1);
        assertThat(groupes.get(0).path("titre").asString()).isEqualTo("J'ai demandé à la lune");
        assertThat(groupes.get(0).path("nombreJoueurs").asLong()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM karaoke_suggestion_chanson WHERE soiree_id = ?",
                Long.class, soiree)).isEqualTo(1);
    }

    private ResponseEntity<String> suggerer(String route, Acteur acteur, String titre) {
        return envoyer(HttpMethod.POST, route, acteur, Map.of("titre", titre, "artiste", "Les Accords"), UUID.randomUUID());
    }

    private void refuserLimite(Abonnement console, ResponseEntity<String> reponse, long groupes, long demandes) throws Exception {
        KaraokeHttpTest.verifier("suggererChanson", reponse, 409);
        assertThat(json.readTree(reponse.getBody()).path("code").asString()).isEqualTo("LIMITE_ATTEINTE");
        assertThat(console.messages().poll(300, TimeUnit.MILLISECONDS)).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM karaoke_suggestion_chanson WHERE soiree_id = ?",
                Long.class, soiree)).isEqualTo(groupes);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM karaoke_demande_chanson d JOIN karaoke_suggestion_chanson s ON s.id = d.suggestion_id
                WHERE s.soiree_id = ?""", Long.class, soiree)).isEqualTo(demandes);
    }

    private List<String> rechercher(String catalogue, Acteur acteur) throws Exception {
        var reponse = envoyer(HttpMethod.GET, catalogue + "?recherche=Chanson&rechercheId=" + UUID.randomUUID(), acteur, null, null);
        KaraokeHttpTest.verifier("rechercherChansons", reponse, 200);
        return json.readTree(reponse.getBody()).path("chansons").valueStream()
                .map(chanson -> chanson.path("chansonId").asString()).toList();
    }

    @Test void unJoueurSansInvitationRecoitUn404AvantToutRecu() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var joueurs = joueursDe(soiree);
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", joueur, Map.of("envoiId", UUID.randomUUID(),
                "chansonId", IdentifiantsChanson.encoder(1), "invitesIds", List.of(joueurs.get(1))), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String route = racine + "/passages/" + json.readTree(inscription.getBody()).path("passageId").asString() + "/invitation";
        var tiers = new Acteur(Acteur.Type.JOUEUR, joueurs.get(2), soiree);
        UUID envoiId = UUID.randomUUID();
        var corps = Map.of("envoiId", envoiId, "numeroModification", 0, "reponse", "ACCEPTER");
        var premierRefus = envoyer(HttpMethod.POST, route, tiers, corps, null);
        var rejeu = envoyer(HttpMethod.POST, route, tiers,
                Map.of("envoiId", envoiId, "numeroModification", 0, "reponse", "REFUSER"), null);

        org.junit.jupiter.api.Assertions.assertAll(
                () -> verifierInvitationIntrouvable(premierRefus),
                () -> verifierInvitationIntrouvable(rejeu),
                () -> assertThat(socle.envois().retrouver(new EnvoiDeCommande(tiers, route, envoiId,
                        new CorpsKaraoke.EmpreinteHttp("POST", new CorpsPassage.ReponseInvitation(envoiId, 0L, "ACCEPTER")))))
                        .as("reçu du Joueur non invité").isNull());
    }

    private void verifierInvitationIntrouvable(ResponseEntity<String> reponse) throws Exception {
        KaraokeHttpTest.verifier("repondreInvitation", reponse, 404);
        assertThat(json.readTree(reponse.getBody()).path("code").asString()).isEqualTo("RESSOURCE_INTROUVABLE");
    }

    /**
     * Passages à plusieurs (#135) : Invitation à l'inscription, refus, limite de l'invité, acceptation, départ d'un
     * invité, expiration à l'appel et Vote refusé aux Interprètes, sur PostgreSQL, en HTTP et en STOMP.
     */
    @Test
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void lesInvitationsSuiventLeurInviteEtExpirentALAppel() throws Exception {
        UUID manche = service.creer(soiree, Map.of("limitePassagesEnAttente", 1));
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        List<UUID> joueurs = joueursDe(soiree);
        var inscrivant = new Acteur(Acteur.Type.JOUEUR, joueurs.get(0), soiree);
        var invite = new Acteur(Acteur.Type.JOUEUR, joueurs.get(1), soiree);
        var silencieux = new Acteur(Acteur.Type.JOUEUR, joueurs.get(2), soiree);
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var salle = abonner(new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree), Canaux.salle(soiree), "salle");
        var manetteInscrivant = abonner(inscrivant, Canaux.joueur(inscrivant.identifiant()), "manette");
        var manetteInvite = abonner(invite, Canaux.joueur(invite.identifiant()), "manette");
        var manetteSilencieux = abonner(silencieux, Canaux.joueur(silencieux.identifiant()), "manette");
        var flux = List.of(console, salle, manetteInscrivant, manetteInvite, manetteSilencieux);

        for (var invites : List.of(List.of(invite.identifiant(), invite.identifiant()),
                List.of(invite.identifiant(), silencieux.identifiant(), UUID.randomUUID(), UUID.randomUUID()))) {
            KaraokeHttpTest.verifier("inscrirePassage", envoyer(HttpMethod.POST, racine + "/passages", inscrivant,
                    Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1), "invitesIds", invites), null), 400);
        }
        var sonde = envoyer(HttpMethod.POST, racine + "/passages", inscrivant,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1),
                        "invitesIds", List.of(invite.identifiant(), inscrivant.identifiant())), null);
        KaraokeHttpTest.verifier("inscrirePassage", sonde, 422);
        KaraokeHttpTest.verifier("inscrirePassage", envoyer(HttpMethod.POST, racine + "/passages", inscrivant,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1),
                        "invitesIds", List.of(UUID.randomUUID())), null), 404);
        UUID envoiInscription = UUID.randomUUID();
        String chansonId = IdentifiantsChanson.encoder(1);
        var corpsInscription = Map.of("envoiId", envoiInscription, "chansonId", chansonId,
                "invitesIds", List.of(invite.identifiant(), silencieux.identifiant()));
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", inscrivant, corpsInscription, null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String passage = json.readTree(inscription.getBody()).path("passageId").asString();
        String route = racine + "/passages/" + passage + "/invitation";
        var vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(salle).path("karaoke").toString()).doesNotContain("invitation");
        assertThat(vues.get(salle).at("/karaoke/prochainsPassages/0/interpretes").size()).isEqualTo(1);
        assertThat(vues.get(console).at("/karaoke/invitationsEnAttente").size()).isEqualTo(2);
        assertThat(vues.get(manetteInscrivant).at("/karaoke/invitationsEmises/1/etat").asString()).isEqualTo("EN_ATTENTE");
        assertThat(vues.get(manetteInvite).at("/karaoke/invitationsRecues/0/passage/passageId").asString()).isEqualTo(passage);
        assertThat(vues.get(manetteInvite).at("/karaoke/invitationsRecues/0/inscrivant/joueurId").asString())
                .isEqualTo(inscrivant.identifiant().toString());
        var rejeu = envoyer(HttpMethod.POST, racine + "/passages", inscrivant, corpsInscription, null);
        KaraokeHttpTest.verifier("inscrirePassage", rejeu, 201);
        assertThat(json.readTree(rejeu.getBody())).isEqualTo(json.readTree(inscription.getBody()));
        var autresInvites = envoyer(HttpMethod.POST, racine + "/passages", inscrivant,
                Map.of("envoiId", envoiInscription, "chansonId", chansonId, "invitesIds", List.of(invite.identifiant())), null);
        KaraokeHttpTest.verifier("inscrirePassage", autresInvites, 409);
        assertThat(json.readTree(autresInvites.getBody()).path("code").asString()).isEqualTo("ENVOI_REUTILISE");

        // L'invité qui a atteint sa limite garde son Invitation ouverte.
        var solo = envoyer(HttpMethod.POST, racine + "/passages", invite,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(2)), null);
        KaraokeHttpTest.verifier("inscrirePassage", solo, 201);
        lireTous(flux, "file-attente-modifiee");
        var limite = envoyer(HttpMethod.POST, route, invite, reponse("ACCEPTER", 0), null);
        KaraokeHttpTest.verifier("repondreInvitation", limite, 409);
        assertThat(json.readTree(limite.getBody()).path("code").asString()).isEqualTo("LIMITE_ATTEINTE");
        KaraokeHttpTest.verifier("repondreInvitation", envoyer(HttpMethod.POST, route, invite,
                Map.of("envoiId", UUID.randomUUID(), "numeroModification", 0, "reponse", "PEUT-ETRE"), null), 400);
        KaraokeHttpTest.verifier("repondreInvitation", envoyer(HttpMethod.POST, racine + "/passages/"
                + json.readTree(solo.getBody()).path("passageId").asString() + "/invitation", inscrivant, reponse("ACCEPTER", 0), null), 404);
        String soloId = json.readTree(solo.getBody()).path("passageId").asString();
        KaraokeHttpTest.verifier("desinscrirePassage", envoyer(HttpMethod.POST, racine + "/passages/" + soloId + "/desinscription",
                invite, Map.of("envoiId", UUID.randomUUID(), "numeroModification", 0), null), 200);
        lireTous(flux, "file-attente-modifiee");

        var acceptation = reponse("ACCEPTER", 0);
        var accepte = envoyer(HttpMethod.POST, route, invite, acceptation, null);
        KaraokeHttpTest.verifier("repondreInvitation", accepte, 200);
        assertThat(json.readTree(accepte.getBody()).path("numeroModification").asLong()).isEqualTo(1);
        vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(salle).at("/karaoke/prochainsPassages/0/interpretes").size()).isEqualTo(2);
        assertThat(vues.get(manetteInvite).at("/karaoke/mesPassagesEnAttente/0/passageId").asString()).isEqualTo(passage);
        assertThat(vues.get(manetteInscrivant).at("/karaoke/invitationsEmises/0/etat").asString()).isEqualTo("ACCEPTEE");
        assertThat(json.readTree(envoyer(HttpMethod.POST, route, invite, acceptation, null).getBody()))
                .isEqualTo(json.readTree(accepte.getBody()));
        var close = envoyer(HttpMethod.POST, route, invite, reponse("REFUSER", 1), null);
        KaraokeHttpTest.verifier("repondreInvitation", close, 409);
        assertThat(json.readTree(close.getBody()).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");

        // L'invité quitte le Passage, qui reste dans la File ; son Invitation close ne se rouvre pas.
        var depart = envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/desinscription", invite,
                Map.of("envoiId", UUID.randomUUID(), "numeroModification", 1), null);
        KaraokeHttpTest.verifier("desinscrirePassage", depart, 200);
        assertThat(json.readTree(depart.getBody()).path("etatApres").asString()).isEqualTo("EN_ATTENTE");
        vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(salle).at("/karaoke/prochainsPassages/0/interpretes").size()).isEqualTo(1);
        assertThat(vues.get(manetteInscrivant).at("/karaoke/invitationsEmises/0/etat").asString()).isEqualTo("REFUSEE");
        var retour = envoyer(HttpMethod.POST, route, invite, reponse("ACCEPTER", 2), null);
        KaraokeHttpTest.verifier("repondreInvitation", retour, 409);

        var appel = envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/appel", animateur,
                Map.of("numeroModification", 2), UUID.randomUUID());
        KaraokeHttpTest.verifier("appelerPassage", appel, 200);
        vues = lireTous(flux, "passage-appele");
        assertThat(vues.get(manetteSilencieux).at("/karaoke/invitationsRecues").isEmpty()).isTrue();
        assertThat(vues.get(console).at("/karaoke/invitationsEnAttente").isEmpty()).isTrue();
        var expiree = vues.get(manetteInscrivant).at("/karaoke/invitationsEmises");
        assertThat(expiree.size()).isEqualTo(1);
        assertThat(expiree.get(0).path("passageId").asString()).isEqualTo(passage);
        assertThat(expiree.get(0).path("numero").asLong()).isEqualTo(1);
        assertThat(expiree.get(0).path("etat").asString()).isEqualTo("EXPIREE");
        assertThat(vues.get(manetteInvite).at("/karaoke/invitationsEmises").isEmpty()).isTrue();
        var tardive = envoyer(HttpMethod.POST, route, silencieux, reponse("ACCEPTER", 2), null);
        KaraokeHttpTest.verifier("repondreInvitation", tardive, 409);
        assertThat(json.readTree(tardive.getBody()).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");
        assertThat(capturer(salle).at("/vue/karaoke/courant/interpretes").size()).isEqualTo(1);
        var apresAppel = envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/desinscription", inscrivant,
                Map.of("envoiId", UUID.randomUUID(), "numeroModification", 3), null);
        KaraokeHttpTest.verifier("desinscrirePassage", apresAppel, 409);
        assertThat(json.readTree(apresAppel.getBody()).path("code").asString()).isEqualTo("COMMANDE_PERIMEE");

        // L'inscripteur qui se désinscrit retire tout le Passage, et l'Invitation ouverte expire (#139).
        var autre = envoyer(HttpMethod.POST, racine + "/passages", inscrivant, Map.of("envoiId", UUID.randomUUID(),
                "chansonId", IdentifiantsChanson.encoder(3), "invitesIds", List.of(silencieux.identifiant())), null);
        KaraokeHttpTest.verifier("inscrirePassage", autre, 201);
        String autreId = json.readTree(autre.getBody()).path("passageId").asString();
        vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(manetteSilencieux).at("/karaoke/invitationsRecues/0/passage/passageId").asString()).isEqualTo(autreId);
        var retrait = envoyer(HttpMethod.POST, racine + "/passages/" + autreId + "/desinscription", inscrivant,
                Map.of("envoiId", UUID.randomUUID(), "numeroModification", 0), null);
        KaraokeHttpTest.verifier("desinscrirePassage", retrait, 200);
        assertThat(json.readTree(retrait.getBody()).path("etatApres").asString()).isEqualTo("RETIRE");
        vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(manetteSilencieux).at("/karaoke/invitationsRecues").isEmpty()).isTrue();
        assertThat(vues.get(console).at("/karaoke/invitationsEnAttente").isEmpty()).isTrue();
        assertThat(vues.get(salle).at("/karaoke/nombreEnAttente").asLong()).isZero();
        var apresRetrait = vues.get(manetteInscrivant).at("/karaoke/invitationsEmises");
        assertThat(apresRetrait.size()).isEqualTo(2);
        assertThat(apresRetrait.get(1).path("passageId").asString()).isEqualTo(autreId);
        assertThat(apresRetrait.get(1).path("etat").asString()).isEqualTo("EXPIREE");
        assertThat(capturer(manetteInscrivant).at("/vue/karaoke/invitationsEmises")).isEqualTo(apresRetrait);
        KaraokeHttpTest.verifier("repondreInvitation", envoyer(HttpMethod.POST, racine + "/passages/" + autreId + "/invitation",
                silencieux, reponse("ACCEPTER", 1), null), 409);
    }

    /**
     * Départ d'un Interprète en attente (#205), par le point d'entrée que l'Exclusion appellera : verrou, transaction
     * PostgreSQL, puis file-attente-modifiee sur les trois destinations et restauration identique après éviction.
     */
    @Test
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void leDepartDUnInterpreteLeRetireDuPassageQuiContinueAvecLesAutres() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        List<UUID> joueurs = joueursDe(soiree);
        var inscrivant = new Acteur(Acteur.Type.JOUEUR, joueurs.get(0), soiree);
        var invite = new Acteur(Acteur.Type.JOUEUR, joueurs.get(1), soiree);
        var silencieux = new Acteur(Acteur.Type.JOUEUR, joueurs.get(2), soiree);
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var salle = abonner(new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree), Canaux.salle(soiree), "salle");
        var manetteInscrivant = abonner(inscrivant, Canaux.joueur(inscrivant.identifiant()), "manette");
        var manetteInvite = abonner(invite, Canaux.joueur(invite.identifiant()), "manette");
        var manetteSilencieux = abonner(silencieux, Canaux.joueur(silencieux.identifiant()), "manette");
        var flux = List.of(console, salle, manetteInscrivant, manetteInvite, manetteSilencieux);

        var inscription = envoyer(HttpMethod.POST, racine + "/passages", inscrivant, Map.of("envoiId", UUID.randomUUID(),
                "chansonId", IdentifiantsChanson.encoder(1), "invitesIds", List.of(invite.identifiant(), silencieux.identifiant())), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String passage = json.readTree(inscription.getBody()).path("passageId").asString();
        lireTous(flux, "file-attente-modifiee");
        KaraokeHttpTest.verifier("repondreInvitation", envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/invitation",
                invite, reponse("ACCEPTER", 0), null), 200);
        lireTous(flux, "file-attente-modifiee");
        KaraokeHttpTest.verifier("inscrirePassage", envoyer(HttpMethod.POST, racine + "/passages", silencieux,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(2)), null), 201);
        lireTous(flux, "file-attente-modifiee");

        String accord = racine + "/passages/" + passage + "/accord-enregistrement";
        var choix = Map.of("accord", true, "numeroModification", 1);
        KaraokeHttpTest.verifier("definirAccordEnregistrement", envoyer(HttpMethod.PUT, accord, inscrivant, choix, UUID.randomUUID()), 200);
        KaraokeHttpTest.verifier("definirAccordEnregistrement", envoyer(HttpMethod.PUT, accord, invite, choix, UUID.randomUUID()), 200);
        lireEvenement(manetteInscrivant, "accord-enregistrement-modifie");
        lireEvenement(manetteInvite, "accord-enregistrement-modifie");

        // L'inscripteur exclu transmet le Passage au premier accepté ; l'Invitation qu'il avait émise expire.
        modes.retirerJoueurParti(soiree, inscrivant.identifiant());
        var vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(salle).at("/karaoke/nombreEnAttente").asLong()).isEqualTo(2);
        assertThat(vues.get(salle).at("/karaoke/prochainsPassages/0/passageId").asString()).isEqualTo(passage);
        assertThat(vues.get(salle).at("/karaoke/prochainsPassages/0/interpretes").size()).isEqualTo(1);
        assertThat(vues.get(salle).at("/karaoke/prochainsPassages/0/interpretes/0/joueurId").asString())
                .isEqualTo(invite.identifiant().toString());
        assertThat(vues.get(console).at("/karaoke/invitationsEnAttente").isEmpty()).isTrue();
        assertThat(vues.get(manetteSilencieux).at("/karaoke/invitationsRecues").isEmpty()).isTrue();
        assertThat(vues.get(manetteInvite).at("/karaoke/mesPassagesEnAttente/0/passageId").asString()).isEqualTo(passage);
        // Le nouvel inscripteur suit les Invitations du Passage, sauf la sienne : celle du troisième Joueur a expiré.
        assertThat(vues.get(manetteInvite).at("/karaoke/invitationsEmises").size()).isEqualTo(1);
        assertThat(vues.get(manetteInvite).at("/karaoke/invitationsEmises/0/invite/joueurId").asString())
                .isEqualTo(silencieux.identifiant().toString());
        assertThat(vues.get(manetteInvite).at("/karaoke/invitationsEmises/0/etat").asString()).isEqualTo("EXPIREE");
        assertThat(vues.get(manetteInscrivant).at("/karaoke/mesAccordsEnregistrement").size()).isZero();
        assertThat(vues.get(manetteInvite).at("/karaoke/mesAccordsEnregistrement/0").asString()).isEqualTo(passage);
        var transmis = service.instantane(soiree, manche);
        socle.registre().retirer(manche);
        assertThat(service.instantane(soiree, manche)).isEqualTo(transmis);

        // Seul Interprète de son Passage, le Joueur exclu le perd ; un départ sans effet ne publie rien.
        modes.retirerJoueurParti(soiree, silencieux.identifiant());
        vues = lireTous(flux, "file-attente-modifiee");
        assertThat(vues.get(salle).at("/karaoke/nombreEnAttente").asLong()).isEqualTo(1);
        assertThat(vues.get(console).at("/karaoke/passagesEnAttente/0/passageId").asString()).isEqualTo(passage);
        // Un départ sans effet ne réécrit pas la Manche et ne publie rien.
        var revisions = revisions(flux);
        clearInvocations(persistance);
        modes.retirerJoueurParti(soiree, silencieux.identifiant());
        modes.retirerJoueurParti(soiree, UUID.randomUUID());
        verify(persistance, never()).enregistrer(eq(manche), any());
        aucunePublicationDepuis(revisions);

        // Sans Manche active, le départ ne touche plus la File.
        service.terminerPourSoiree(manche, new EnvoiDeCommande(animateur, "/terminer", UUID.randomUUID(), Map.of()));
        lireTous(flux, "manche-terminee");
        var terminee = service.instantane(soiree, manche);
        revisions = revisions(flux);
        modes.retirerJoueurParti(soiree, invite.identifiant());
        assertThat(service.instantane(soiree, manche)).isEqualTo(terminee);
        aucunePublicationDepuis(revisions);
    }

    /** Le Vote du public reste fermé à chacun des Interprètes d'un Passage à deux (#115, #138). */
    @Test
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void leVoteEstRefuseAChacunDesDeuxInterpretes() throws Exception {
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        List<UUID> joueurs = joueursDe(soiree);
        var inscrivant = new Acteur(Acteur.Type.JOUEUR, joueurs.get(0), soiree);
        var invite = new Acteur(Acteur.Type.JOUEUR, joueurs.get(1), soiree);
        var public_ = new Acteur(Acteur.Type.JOUEUR, joueurs.get(2), soiree);
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", inscrivant, Map.of("envoiId", UUID.randomUUID(),
                "chansonId", IdentifiantsChanson.encoder(1), "invitesIds", List.of(invite.identifiant())), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String passage = json.readTree(inscription.getBody()).path("passageId").asString();
        KaraokeHttpTest.verifier("repondreInvitation", envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/invitation",
                invite, reponse("ACCEPTER", 0), null), 200);
        var appel = envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/appel", animateur,
                Map.of("numeroModification", 1), UUID.randomUUID());
        KaraokeHttpTest.verifier("appelerPassage", appel, 200);
        String etape = json.readTree(appel.getBody()).path("etapeId").asString();
        var presence = Map.of("envoiId", UUID.randomUUID(), "etapeId", etape, "numeroModification", 2);
        KaraokeHttpTest.verifier("confirmerPresencePassage", envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/presence",
                invite, presence, null), 200);
        var seconde = envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/presence", inscrivant,
                Map.of("envoiId", UUID.randomUUID(), "etapeId", etape, "numeroModification", 2), null);
        KaraokeHttpTest.verifier("confirmerPresencePassage", seconde, 409);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(180));
        String vote = racine + "/passages/" + passage + "/vote";
        for (var interprete : List.of(inscrivant, invite)) {
            var refus = envoyer(HttpMethod.POST, vote, interprete,
                    Map.of("envoiId", UUID.randomUUID(), "numeroModification", 4, "note", 5), null);
            KaraokeHttpTest.verifier("voterPassage", refus, 409);
            assertThat(json.readTree(refus.getBody()).path("code").asString()).isEqualTo("VOTE_INTERDIT");
        }
        KaraokeHttpTest.verifier("voterPassage", envoyer(HttpMethod.POST, vote, public_,
                Map.of("envoiId", UUID.randomUUID(), "numeroModification", 4, "note", 4), null), 200);
    }

    private static Map<String, Object> reponse(String reponse, long numeroModification) {
        return Map.of("envoiId", UUID.randomUUID(), "numeroModification", numeroModification, "reponse", reponse);
    }

    private Map<Abonnement, Long> revisions(List<Abonnement> flux) throws Exception {
        Map<Abonnement, Long> revisions = new HashMap<>();
        for (var abonne : flux) { revisions.put(abonne, capturer(abonne).path("revision").asLong()); }
        return revisions;
    }

    /**
     * Le service publie sous le verrou, avant de rendre la main : une Révision inchangée et une file de messages vide
     * prouvent, sans attendre, que rien n'est parti depuis le relevé.
     */
    private void aucunePublicationDepuis(Map<Abonnement, Long> revisions) throws Exception {
        for (var releve : revisions.entrySet()) {
            assertThat(capturer(releve.getKey()).path("revision").asLong()).isEqualTo(releve.getValue());
            assertThat(releve.getKey().messages()).isEmpty();
        }
    }

    private Map<Abonnement, JsonNode> lireTous(List<Abonnement> flux, String cause) throws Exception {
        Map<Abonnement, JsonNode> vues = new HashMap<>();
        for (var abonne : flux) { vues.put(abonne, lireEvenement(abonne, cause)); }
        return vues;
    }

    @Test void laClotureDuDernierVotePublieUneSeuleFinSurChaqueDestination() throws Exception {
        pilotage.choisir(soiree, true);
        UUID manche = service.creer(soiree, Map.of());
        service.demarrer(manche, new EnvoiDeCommande(animateur, "/demarrer", UUID.randomUUID(), Map.of()));
        String racine = "/api/soirees/" + soiree + "/manches/" + manche;
        var inscription = envoyer(HttpMethod.POST, racine + "/passages", joueur,
                Map.of("envoiId", UUID.randomUUID(), "chansonId", IdentifiantsChanson.encoder(1)), null);
        KaraokeHttpTest.verifier("inscrirePassage", inscription, 201);
        String passage = json.readTree(inscription.getBody()).path("passageId").asString();
        var etape = ((InstantaneKaraoke) service.instantane(soiree, manche)).cycle().etapeId();
        KaraokeHttpTest.verifier("confirmerPresencePassage",
                envoyer(HttpMethod.POST, racine + "/passages/" + passage + "/presence", joueur,
                        Map.of("envoiId", UUID.randomUUID(), "etapeId", etape, "numeroModification", 1), null), 200);
        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(180));

        var ecran = new Acteur(Acteur.Type.ECRAN, UUID.randomUUID(), soiree);
        var salle = abonner(ecran, Canaux.salle(soiree), "salle");
        var console = abonner(animateur, Canaux.console(soiree), "console");
        var flux = new ArrayList<>(List.of(salle, console));
        for (UUID id : ConfigurationTroisJoueurs.joueursDe(soiree)) {
            flux.add(abonner(new Acteur(Acteur.Type.JOUEUR, id, soiree), Canaux.joueur(id), "manette"));
        }
        var revisions = new ArrayList<Long>();
        for (var abonne : flux) {
            var capture = capturer(abonne);
            assertThat(capture.at("/vue/karaoke/votes/0/etat").asString()).isEqualTo("OUVERT");
            revisions.add(capture.path("revision").asLong());
        }
        socle.registre().retirer(manche);
        assertThat(service.instantane(soiree, manche)).isInstanceOf(InstantaneKaraoke.class);

        ((HorlogeFactice) horloge).avancer(Duration.ofSeconds(30));

        for (int i = 0; i < flux.size(); i++) {
            var abonne = flux.get(i);
            var vue = lireEvenement(abonne, "manche-terminee");
            assertThat(vue.path("karaoke").isNull()).isTrue();
            assertThat(capturer(abonne).path("revision").asLong()).isEqualTo(revisions.get(i) + 1);
            assertThat(abonne.messages()).isEmpty();
        }
        assertThat(socle.depot().charger(manche).getEtat()).isEqualTo(EtatManche.TERMINEE);
    }

    private JsonNode lireEvenement(Abonnement abonne, String cause) throws Exception {
        var evenement = abonne.messages().poll(PLAFOND_SECONDES, TimeUnit.SECONDS);
        assertThat(evenement).isNotNull();
        assertThat(evenement.path("soireeId").asString()).isEqualTo(soiree.toString());
        assertThat(evenement.path("type").asString()).isEqualTo(cause);
        var capture = capturer(abonne);
        assertThat(capture.path("revision")).isEqualTo(evenement.path("revision"));
        assertThat(capture.path("vue").toString()).isEqualTo(evenement.path("donnees").toString());
        return evenement.path("donnees");
    }

    record Abonnement(Acteur acteur, String destination, String ecran, UUID id, StompSession session, BlockingQueue<JsonNode> messages) { }
    Abonnement abonner(Acteur acteur, String destination, String ecran) throws Exception {
        var websocket = new StandardWebSocketClient(conteneur); websocket.setTaskExecutor(executeur);
        var client = new WebSocketStompClient(websocket); clients.add(client);
        client.setMessageConverter(new JacksonJsonMessageConverter());
        var connexion = new StompHeaders(); connexion.set("Authorization", jeton(acteur));
        var session = client.connectAsync("ws://localhost:" + port + "/ws",
                new WebSocketHttpHeaders(), connexion, new StompSessionHandlerAdapter() { }).get(PLAFOND_SECONDES, TimeUnit.SECONDS);
        sessions.add(session);
        UUID id = UUID.randomUUID(); var entetes = new StompHeaders(); entetes.setId(id.toString()); entetes.setDestination(destination);
        BlockingQueue<JsonNode> messages = new ArrayBlockingQueue<>(32);
        session.subscribe(entetes, new StompFrameHandler() {
            public Type getPayloadType(StompHeaders h) { return Map.class; }
            public void handleFrame(StompHeaders h, Object corps) { messages.add(json.valueToTree(corps)); }
        });
        await().atMost(PLAFOND).until(() -> abonnements.estInstalle(id, destination));
        return new Abonnement(acteur, destination, ecran, id, session, messages);
    }
    JsonNode capturer(Abonnement f) throws Exception {
        var reponse = envoyer(HttpMethod.GET, "/api/soirees/" + soiree + "/etat/" + f.ecran() + "?abonnementId=" + f.id(), f.acteur(), null, null);
        KaraokeHttpTest.verifier("retrouverEtat" + Character.toUpperCase(f.ecran().charAt(0)) + f.ecran().substring(1), reponse, 200);
        return json.readTree(reponse.getBody());
    }
    ResponseEntity<String> envoyer(HttpMethod methode, String route, Acteur acteur, Object corps, UUID id) {
        var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route).header("Authorization", jeton(acteur));
        if (id != null) { requete.header("Idempotency-Key", id.toString()); }
        if (corps != null) { requete.contentType(MediaType.APPLICATION_JSON).body(corps); }
        return requete.retrieve().onStatus(s -> s.isError(), (q, r) -> { }).toEntity(String.class);
    }
    static String jeton(Acteur acteur) { return "Bearer demo:" + acteur.type() + ":" + acteur.soireeId() + ":" + acteur.identifiant(); }
}
