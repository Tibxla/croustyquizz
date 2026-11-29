package fr.croustyquizz.freestyle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import fr.croustyquizz.ContratApi;
import fr.croustyquizz.SessionAnimateurHttp;
import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.HorlogeFactice;
import fr.croustyquizz.manche.RegistreServicesDeManche;
import fr.croustyquizz.manche.SocleDeManche;
import fr.croustyquizz.tempsreel.Canaux;
import fr.croustyquizz.tempsreel.RegistreAbonnements;
import java.lang.reflect.Type;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("recette")
@Import({TestcontainersConfiguration.class, FreestyleTempsReelTest.Temps.class})
class FreestyleTempsReelTest {
    @LocalServerPort int port;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired HorlogeFactice horloge;
    @Autowired RegistreServicesDeManche modes;
    @Autowired SocleDeManche socle;
    @Autowired ServiceFreestyle service;
    @Autowired RegistreAbonnements abonnements;
    private SessionAnimateurHttp animateur;

    @Test void uneSoireeEnregistreeJoueDeuxPassagesEtPublieLeurPalmaresSansPoints() throws Exception {
        animateur = SessionAnimateurHttp.ouvrir(port, json);
        var soiree = appeler(POST, "/api/soirees", null,
                Map.of("titre", "Freestyle du vendredi", "format", "SOLO", "pilotage", "MANUEL"), "creerSoiree", 201);
        String id = soiree.path("id").asString();
        String racine = "/api/soirees/" + id;
        String lecteur = appeler(POST, racine + "/acces-ecran", null, null, "creerAccesEcran", 200).path("cleEcran").asString();
        String code = appeler(POST, racine + "/ouverture", null, null, "ouvrirSoiree", 200).path("codeAcces").asString();
        var accesLea = rejoindre(code, "Léa");
        String lea = accesLea.path("jetonReconnexion").asString();
        String tom = rejoindre(code, "Tom").path("jetonReconnexion").asString();
        String catalogue = racine + "/freestyle/instrumentales";
        UUID fiche = UUID.fromString("70000000-0000-4000-8000-000000000004");
        UUID trop = UUID.fromString("70000000-0000-4000-8000-000000000009");
        var instrumentale = Map.of("instrumentaleId", fiche, "titre", "À la lueur", "tempoBpm", 120, "departBeatMs", 250,
                "dureeMs", 95_000);
        var courte = Map.of("instrumentaleId", trop, "titre", "Trop courte", "tempoBpm", 120, "departBeatMs", 250,
                "dureeMs", 16_249);
        UUID premierEcran = UUID.randomUUID();
        UUID secondEcran = UUID.randomUUID();
        var doublon = Map.of("lecteurId", premierEcran, "instrumentales", List.of(instrumentale, instrumentale));
        assertThat(appeler(PUT, catalogue, lecteur, doublon, "declarerInstrumentales", 422).path("code").asString())
                .isEqualTo("DONNEES_INVALIDES");
        var declaration = Map.of("lecteurId", premierEcran, "instrumentales", List.of(courte, instrumentale));
        UUID cle = UUID.randomUUID();
        var recu = appeler(PUT, catalogue, lecteur, declaration, "declarerInstrumentales", 200, cle);
        assertThat(appeler(PUT, catalogue, lecteur, declaration, "declarerInstrumentales", 200, cle)).isEqualTo(recu);
        assertThat(appeler(PUT, catalogue, lecteur, Map.of("lecteurId", premierEcran, "instrumentales", List.of()),
                "declarerInstrumentales", 409, cle).path("code").asString()).isEqualTo("ENVOI_REUTILISE");
        var consultees = appeler(GET, catalogue, null, null, "consulterInstrumentales", 200);
        assertThat(consultees.at("/instrumentales/0/titre").asString()).isEqualTo("À la lueur");
        assertThat(consultees.at("/instrumentales/0/dureeMs").asLong()).isEqualTo(95_000);
        var tropCourte = Map.of("theme", "VILLE", "schemaDeRimes", "ABAB", "difficulte", "PREMIER",
                "nombreMesures", 8, "instrumentaleIds", List.of(fiche, trop));
        assertThat(appeler(POST, racine + "/manches", null, Map.of("mode", "FREESTYLE", "reglages", tropCourte),
                "ajouterManche", 422).path("code").asString()).isEqualTo("INSTRUMENTALE_TROP_COURTE");
        var reglages = Map.of("theme", "VILLE", "schemaDeRimes", "ABAB", "difficulte", "PREMIER",
                "nombreMesures", 8, "instrumentaleIds", List.of(fiche));
        String manche = appeler(POST, racine + "/manches", null, Map.of("mode", "FREESTYLE", "reglages", reglages),
                "ajouterManche", 201).path("id").asString();
        assertThat(manche).isNotBlank();

        // Le lancement de la Soirée relève de #12. La Manche démarre par la route du profil recette.
        jdbc.update("update soiree set etat = 'EN_COURS', debutee_le = now() where id = ?::uuid", id);
        appeler(POST, "/api/test/soirees/" + id + "/manches/" + manche + "/demarrer", null, null, "demarrerMancheDeTest", 200);
        String routeManche = racine + "/manches/" + manche;
        var websocket = new StandardWebSocketClient();
        var executeur = new SimpleAsyncTaskExecutor("freestyle-stomp-");
        websocket.setTaskExecutor(executeur);
        var stomp = new WebSocketStompClient(websocket);
        stomp.setMessageConverter(new JacksonJsonMessageConverter());
        StompSession session = null;
        try {
            var connexion = new StompHeaders();
            connexion.set("Authorization", "Bearer " + lecteur);
            session = stomp.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connexion,
                    new StompSessionHandlerAdapter() { }).get(5, TimeUnit.SECONDS);
            var messages = new LinkedBlockingQueue<JsonNode>();
            String destination = Canaux.salle(UUID.fromString(id));
            var abonnement = new StompHeaders();
            UUID abonnementId = UUID.randomUUID();
            abonnement.setId(abonnementId.toString());
            abonnement.setDestination(destination);
            session.subscribe(abonnement, new StompFrameHandler() {
                public Type getPayloadType(StompHeaders entetes) { return Map.class; }
                public void handleFrame(StompHeaders entetes, Object corps) { messages.add(json.valueToTree(corps)); }
            });
            await().atMost(Duration.ofSeconds(3)).until(() -> abonnements.estInstalle(abonnementId, destination));
            String capture = racine + "/etat/salle?abonnementId=" + abonnementId;
            var avant = appeler(GET, capture, lecteur, null, "retrouverEtatSalle", 200);
            assertThat(avant.at("/vue/freestyle/lecteurDesigneId").asString()).isEqualTo(premierEcran.toString());
            // Le second Écran choisit le même dossier : il devient le lecteur, et seule la salle l’apprend.
            appeler(PUT, catalogue, lecteur, Map.of("lecteurId", secondEcran, "instrumentales", List.of(courte, instrumentale)),
                    "declarerInstrumentales", 200);
            assertThat(evenement(messages, "instrumentales-modifiees").at("/donnees/freestyle/lecteurDesigneId").asString())
                    .isEqualTo(secondEcran.toString());
            // Le premier Écran rejoue sa déclaration : le reçu revient sans reprendre la désignation.
            assertThat(appeler(PUT, catalogue, lecteur, declaration, "declarerInstrumentales", 200, cle)).isEqualTo(recu);
            assertThat(messages.poll(300, TimeUnit.MILLISECONDS)).isNull();
            assertThat(appeler(GET, capture, lecteur, null, "retrouverEtatSalle", 200).at("/vue/freestyle/lecteurDesigneId")
                    .asString()).isEqualTo(secondEcran.toString());
            UUID leaId = UUID.fromString(accesLea.at("/joueur/id").asString());
            verifierDepartDUnInterprete(id, leaId, lea, lecteur, fiche, routeManche, capture, messages);
            jouer(routeManche, manche, lea, tom, fiche, 2, messages);
            jouer(routeManche, manche, tom, lea, null, 5, messages);
            appeler(POST, routeManche + "/commandes", null, Map.of("action", "TERMINER"), "piloterManche", 200);
            var fin = evenement(messages, "manche-terminee");
            var palmares = fin.at("/donnees/palmaresFreestyle");
            assertThat(palmares.size()).isEqualTo(2);
            assertThat(palmares.at("/0/interprete/pseudo").asString()).isEqualTo("Tom");
            assertThat(palmares.at("/0/moyenneDixiemes").asInt()).isEqualTo(50);
            assertThat(palmares.at("/1/interprete/pseudo").asString()).isEqualTo("Léa");
            assertThat(fin.at("/donnees/classement")).isEqualTo(avant.at("/vue/classement"));
            var retrouvee = appeler(GET, capture, lecteur, null, "retrouverEtatSalle", 200);
            assertThat(retrouvee.path("revision")).isEqualTo(fin.path("revision"));
            assertThat(retrouvee.path("vue")).isEqualTo(fin.path("donnees"));
            var console = appeler(GET, racine + "/etat/console", null, null, "retrouverEtatConsole", 200);
            assertThat(console.at("/vue/palmaresFreestyle")).isEqualTo(palmares);
        } finally {
            if (session != null && session.isConnected()) { session.disconnect(); }
            stomp.stop();
            executeur.close();
        }
    }

    @Test void unTrioRappeSesCoupletsDansLOrdreTireEtLePublicDesigneLeMeilleurInterprete() throws Exception {
        animateur = SessionAnimateurHttp.ouvrir(port, json);
        var soiree = appeler(POST, "/api/soirees", null,
                Map.of("titre", "Freestyle à plusieurs", "format", "SOLO", "pilotage", "MANUEL"), "creerSoiree", 201);
        String id = soiree.path("id").asString();
        String racine = "/api/soirees/" + id;
        String lecteur = appeler(POST, racine + "/acces-ecran", null, null, "creerAccesEcran", 200).path("cleEcran").asString();
        String code = appeler(POST, racine + "/ouverture", null, null, "ouvrirSoiree", 200).path("codeAcces").asString();
        var ines = acces(code, "Inès");
        var mael = acces(code, "Maël");
        var zoe = acces(code, "Zoé");
        var noe = acces(code, "Noé");
        UUID fiche = UUID.randomUUID();
        UUID ecran = UUID.randomUUID();
        appeler(PUT, racine + "/freestyle/instrumentales", lecteur, Map.of("lecteurId", ecran, "instrumentales", List.of(Map.of(
                "instrumentaleId", fiche, "titre", "Pavés mouillés", "tempoBpm", 120, "departBeatMs", 250, "dureeMs", 95_000))),
                "declarerInstrumentales", 200);
        var reglages = new HashMap<String, Object>(Map.of("theme", "VILLE", "schemaDeRimes", "ABAB", "difficulte", "TOUS",
                "nombreMesures", 8, "mesuresParCouplet", 3, "instrumentaleIds", List.of(fiche)));
        appeler(POST, racine + "/manches", null, Map.of("mode", "FREESTYLE", "reglages", reglages), "ajouterManche", 400);
        reglages.put("mesuresParCouplet", 2);
        var creee = appeler(POST, racine + "/manches", null, Map.of("mode", "FREESTYLE", "reglages", reglages),
                "ajouterManche", 201);
        assertThat(creee.at("/reglages/mesuresParCouplet").asInt()).isEqualTo(2);
        String manche = creee.path("id").asString();
        jdbc.update("update soiree set etat = 'EN_COURS', debutee_le = now() where id = ?::uuid", id);
        appeler(POST, "/api/test/soirees/" + id + "/manches/" + manche + "/demarrer", null, null, "demarrerMancheDeTest", 200);
        String routeManche = racine + "/manches/" + manche;
        var websocket = new StandardWebSocketClient();
        var executeur = new SimpleAsyncTaskExecutor("freestyle-trio-");
        websocket.setTaskExecutor(executeur);
        var stomp = new WebSocketStompClient(websocket);
        stomp.setMessageConverter(new JacksonJsonMessageConverter());
        StompSession session = null;
        try {
            var connexion = new StompHeaders();
            connexion.set("Authorization", "Bearer " + lecteur);
            session = stomp.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connexion,
                    new StompSessionHandlerAdapter() { }).get(5, TimeUnit.SECONDS);
            var messages = new LinkedBlockingQueue<JsonNode>();
            String destination = Canaux.salle(UUID.fromString(id));
            var abonnement = new StompHeaders();
            UUID abonnementId = UUID.randomUUID();
            abonnement.setId(abonnementId.toString());
            abonnement.setDestination(destination);
            session.subscribe(abonnement, new StompFrameHandler() {
                public Type getPayloadType(StompHeaders entetes) { return Map.class; }
                public void handleFrame(StompHeaders entetes, Object corps) { messages.add(json.valueToTree(corps)); }
            });
            await().atMost(Duration.ofSeconds(3)).until(() -> abonnements.estInstalle(abonnementId, destination));

            var soi = new HashMap<String, Object>(Map.of("envoiId", UUID.randomUUID(), "invitesIds", List.of(ines.id())));
            soi.put("instrumentaleId", null);
            assertThat(appeler(POST, routeManche + "/passages", ines.jeton(), soi, "inscrirePassage", 422).path("code").asString())
                    .isEqualTo("DONNEES_INVALIDES");
            var inscription = new HashMap<String, Object>(Map.of("envoiId", UUID.randomUUID(), "instrumentaleId", fiche,
                    "invitesIds", List.of(mael.id(), zoe.id())));
            String passage = routeManche + "/passages/"
                    + appeler(POST, routeManche + "/passages", ines.jeton(), inscription, "inscrirePassage", 201).path("passageId").asString();
            evenement(messages, "file-attente-modifiee");
            var invitee = appeler(GET, racine + "/etat/manette", zoe.jeton(), null, "retrouverEtatManette", 200);
            assertThat(invitee.at("/vue/freestyle/invitationsRecues/0/instrumentale/titre").asString()).isEqualTo("Pavés mouillés");
            var inscrivante = appeler(GET, racine + "/etat/manette", ines.jeton(), null, "retrouverEtatManette", 200);
            var invitations = inscrivante.at("/vue/freestyle/invitationsEmises");
            assertThat(invitations.size()).isEqualTo(2);
            assertThat(invitations.at("/0/numero")).isEqualTo(invitee.at("/vue/freestyle/invitationsRecues/0/numero"));
            for (var reponse : List.of(Map.entry(mael, 0), Map.entry(zoe, 1))) {
                appeler(POST, passage + "/invitation", reponse.getKey().jeton(), Map.of("envoiId", UUID.randomUUID(),
                        "numeroModification", reponse.getValue(), "reponse", "ACCEPTER"), "repondreInvitation", 200);
                evenement(messages, "file-attente-modifiee");
            }
            var console = appeler(GET, racine + "/etat/console", null, null, "retrouverEtatConsole", 200);
            assertThat(console.at("/vue/freestyle/passagesEnAttente/0/interpretes").size()).isEqualTo(3);
            var appel = appeler(POST, passage + "/appel", null, Map.of("numeroModification", 2), "appelerPassage", 200);
            evenement(messages, "passage-appele");
            appeler(POST, passage + "/presence", zoe.jeton(), Map.of("envoiId", UUID.randomUUID(), "numeroModification", 3,
                    "etapeId", appel.path("etapeId").asString()), "confirmerPresencePassage", 200);
            var ordre = evenement(messages, "passage-demarre").at("/donnees/freestyle/courant/couplets/ordre");
            assertThat(ordre.size()).isEqualTo(3);
            var suivant = Map.of(ines.id(), ines, mael.id(), mael, zoe.id(), zoe).get(UUID.fromString(ordre.at("/1/joueurId").asString()));

            horloge.avancer(Duration.ofMillis(2_250));
            var annonce = evenement(messages, "couplet-annonce");
            assertThat(annonce.at("/donnees/freestyle/courant/couplets/suivantAnnonce").asBoolean()).isTrue();
            assertThat(annonce.at("/donnees/freestyle/courant/couplets/ordre")).isEqualTo(ordre);
            var salle = appeler(GET, racine + "/etat/salle", lecteur, null, "retrouverEtatSalle", 200);
            assertThat(salle.at("/vue/freestyle/courant/couplets")).isEqualTo(annonce.at("/donnees/freestyle/courant/couplets"));
            // Pendant un Passage à plusieurs aussi, seul l’Écran désigné joue l’Instrumentale.
            assertThat(salle.at("/vue/freestyle/lecteurDesigneId").asString()).isEqualTo(ecran.toString());
            assertThat(appeler(GET, racine + "/etat/manette", suivant.jeton(), null, "retrouverEtatManette", 200)
                    .at("/vue/freestyle/monCoupletAnnonce").asBoolean()).isTrue();
            assertThat(appeler(GET, racine + "/etat/manette", noe.jeton(), null, "retrouverEtatManette", 200)
                    .at("/vue/freestyle/monCoupletAnnonce").asBoolean()).isFalse();
            horloge.avancer(Duration.ofMillis(2_000));
            assertThat(evenement(messages, "couplet-commence").at("/donnees/freestyle/courant/couplets/courant/numero").asInt())
                    .isEqualTo(2);
            horloge.avancer(Duration.ofMillis(12_000));
            for (var type : List.of("couplet-annonce", "couplet-commence", "couplet-annonce", "couplet-commence", "passage-termine")) {
                evenement(messages, type);
            }

            assertThat(appeler(POST, passage + "/vote", noe.jeton(), Map.of("envoiId", UUID.randomUUID(), "numeroModification", 5,
                    "note", 4), "voterPassage", 422).path("code").asString()).isEqualTo("DONNEES_INVALIDES");
            String designation = passage + "/meilleur-interprete";
            assertThat(appeler(POST, designation, mael.jeton(), Map.of("envoiId", UUID.randomUUID(), "numeroModification", 5,
                    "interpreteId", zoe.id()), "designerMeilleurInterprete", 409).path("code").asString()).isEqualTo("VOTE_INTERDIT");
            assertThat(appeler(POST, designation, noe.jeton(), Map.of("envoiId", UUID.randomUUID(), "numeroModification", 5,
                    "interpreteId", noe.id()), "designerMeilleurInterprete", 422).path("code").asString()).isEqualTo("DONNEES_INVALIDES");
            var choix = Map.of("envoiId", UUID.randomUUID(), "numeroModification", 5, "interpreteId", zoe.id());
            var recu = appeler(POST, designation, noe.jeton(), choix, "designerMeilleurInterprete", 200);
            assertThat(appeler(POST, designation, noe.jeton(), choix, "designerMeilleurInterprete", 200)).isEqualTo(recu);
            evenement(messages, "vote-enregistre");
            assertThat(appeler(GET, racine + "/etat/manette", noe.jeton(), null, "retrouverEtatManette", 200)
                    .at("/vue/freestyle/votes/0/monChoix").asString()).isEqualTo(zoe.id().toString());
            horloge.avancer(Duration.ofSeconds(30));
            var voteClos = evenement(messages, "vote-clos").at("/donnees/freestyle/votes/0");
            assertThat(voteClos.path("moyenneDixiemes").isNull()).isTrue();
            var voix = voteClos.path("voix");
            assertThat(voix.findValuesAsString("pseudo")).containsExactly("Inès", "Maël", "Zoé");
            assertThat(voix.at("/2/nombreVoix").asInt()).isEqualTo(1);

            appeler(POST, routeManche + "/commandes", null, Map.of("action", "TERMINER"), "piloterManche", 200);
            var palmares = evenement(messages, "manche-terminee").at("/donnees/palmaresFreestyle");
            assertThat(palmares.size()).isEqualTo(1);
            assertThat(palmares.at("/0/interprete/pseudo").asString()).isEqualTo("Zoé");
            assertThat(palmares.at("/0/nombreVictoires").asInt()).isEqualTo(1);
            var lignes = appeler(GET, racine + "/etat/console", null, null, "retrouverEtatConsole", 200).at("/vue/palmaresFreestyle");
            assertThat(lignes.findValuesAsString("pseudo")).containsExactly("Zoé", "Inès", "Maël");
            assertThat(lignes.at("/1/rang").isNull()).isTrue();
        } finally {
            if (session != null && session.isConnected()) { session.disconnect(); }
            stomp.stop();
            executeur.close();
        }
    }

    @Test void leDepartTransmetLePassageEtPublieLaFileMiseAJour() throws Exception {
        animateur = SessionAnimateurHttp.ouvrir(port, json);
        var soiree = appeler(POST, "/api/soirees", null,
                Map.of("titre", "Freestyle après un Départ", "format", "SOLO", "pilotage", "MANUEL"), "creerSoiree", 201);
        UUID soireeId = UUID.fromString(soiree.path("id").asString());
        String racine = "/api/soirees/" + soireeId;
        String lecteur = appeler(POST, racine + "/acces-ecran", null, null, "creerAccesEcran", 200).path("cleEcran").asString();
        String code = appeler(POST, racine + "/ouverture", null, null, "ouvrirSoiree", 200).path("codeAcces").asString();
        var inscrivant = acces(code, "Inès");
        var invite = acces(code, "Maël");
        var silencieuse = acces(code, "Zoé");
        UUID fiche = UUID.randomUUID();
        appeler(PUT, racine + "/freestyle/instrumentales", lecteur, Map.of("lecteurId", UUID.randomUUID(), "instrumentales",
                List.of(Map.of("instrumentaleId", fiche, "titre", "Pavés mouillés", "tempoBpm", 120, "departBeatMs", 250,
                        "dureeMs", 95_000))), "declarerInstrumentales", 200);
        var reglages = Map.of("theme", "VILLE", "schemaDeRimes", "ABAB", "difficulte", "TOUS", "nombreMesures", 8,
                "instrumentaleIds", List.of(fiche));
        var manche = appeler(POST, racine + "/manches", null, Map.of("mode", "FREESTYLE", "reglages", reglages), "ajouterManche", 201);
        UUID mancheId = UUID.fromString(manche.path("id").asString());
        appeler(POST, racine + "/commandes", null, Map.of("action", "LANCER"), "piloterSoiree", 200);
        String passages = racine + "/manches/" + mancheId + "/passages";
        String passageId = appeler(POST, passages, inscrivant.jeton(), Map.of("envoiId", UUID.randomUUID(), "instrumentaleId", fiche,
                "invitesIds", List.of(invite.id(), silencieuse.id())), "inscrirePassage", 201).path("passageId").asString();
        appeler(POST, passages + "/" + passageId + "/invitation", invite.jeton(), Map.of("envoiId", UUID.randomUUID(),
                "numeroModification", 0, "reponse", "ACCEPTER"), "repondreInvitation", 200);
        var avant = appeler(GET, racine + "/etat/manette", silencieuse.jeton(), null, "retrouverEtatManette", 200);
        assertThat(avant.at("/vue/freestyle/invitationsRecues/0/passage/passageId").asString()).isEqualTo(passageId);

        var websocket = new StandardWebSocketClient();
        var executeur = new SimpleAsyncTaskExecutor("freestyle-depart-");
        websocket.setTaskExecutor(executeur);
        var stomp = new WebSocketStompClient(websocket);
        stomp.setMessageConverter(new JacksonJsonMessageConverter());
        StompSession session = null;
        try {
            var connexion = new StompHeaders();
            connexion.set("Authorization", "Bearer " + lecteur);
            session = stomp.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connexion,
                    new StompSessionHandlerAdapter() { }).get(5, TimeUnit.SECONDS);
            var messages = new LinkedBlockingQueue<JsonNode>();
            String destination = Canaux.salle(soireeId);
            UUID abonnementId = UUID.randomUUID();
            var abonnement = new StompHeaders();
            abonnement.setId(abonnementId.toString());
            abonnement.setDestination(destination);
            session.subscribe(abonnement, new StompFrameHandler() {
                @Override public Type getPayloadType(StompHeaders entetes) { return Map.class; }
                @Override public void handleFrame(StompHeaders entetes, Object corps) { messages.add(json.valueToTree(corps)); }
            });
            await().atMost(Duration.ofSeconds(3)).until(() -> abonnements.estInstalle(abonnementId, destination));

            modes.retirerJoueurParti(soireeId, inscrivant.id());

            var publication = evenement(messages, "file-attente-modifiee");
            var passage = publication.at("/donnees/freestyle/passagesEnAttente/0");
            assertThat(passage.path("passageId").asString()).isEqualTo(passageId);
            assertThat(passage.path("interpretes").findValuesAsString("joueurId")).containsExactly(invite.id().toString());
            var salle = appeler(GET, racine + "/etat/salle", lecteur, null, "retrouverEtatSalle", 200);
            assertThat(salle.path("vue")).isEqualTo(publication.path("donnees"));
            assertThat(salle.path("revision")).isEqualTo(publication.path("revision"));
            var console = appeler(GET, racine + "/etat/console", null, null, "retrouverEtatConsole", 200);
            assertThat(console.at("/vue/freestyle/invitationsEnAttente").isEmpty()).isTrue();
            var invitationsRecues = appeler(GET, racine + "/etat/manette", silencieuse.jeton(), null, "retrouverEtatManette", 200);
            assertThat(invitationsRecues.at("/vue/freestyle/invitationsRecues").isEmpty()).isTrue();
            var nouvelInscripteur = appeler(GET, racine + "/etat/manette", invite.jeton(), null, "retrouverEtatManette", 200);
            var invitationsEmises = nouvelInscripteur.at("/vue/freestyle/invitationsEmises");
            assertThat(invitationsEmises.findValuesAsString("passageId")).containsExactly(passageId);
            assertThat(invitationsEmises.at("/0/numero")).isEqualTo(passage.path("numero"));
            assertThat(invitationsEmises.findValuesAsString("etat")).containsExactly("EXPIREE");
            assertThat(invitationsEmises.findValuesAsString("joueurId")).containsExactly(silencieuse.id().toString());

            var transmis = service.instantane(soireeId, mancheId);
            socle.registre().retirer(mancheId);
            assertThat(service.instantane(soireeId, mancheId)).isEqualTo(transmis);
        } finally {
            if (session != null && session.isConnected()) { session.disconnect(); }
            stomp.stop();
            executeur.close();
        }
    }

    private record Joueur(UUID id, String jeton) { }

    private Joueur acces(String code, String pseudo) throws Exception {
        var acces = rejoindre(code, pseudo);
        return new Joueur(UUID.fromString(acces.at("/joueur/id").asString()), acces.path("jetonReconnexion").asString());
    }

    private void verifierDepartDUnInterprete(String soiree, UUID joueur, String jeton, String lecteur, UUID fiche,
            String routeManche, String capture, LinkedBlockingQueue<JsonNode> messages) throws Exception {
        appeler(POST, routeManche + "/passages", jeton, Map.of("envoiId", UUID.randomUUID(), "instrumentaleId", fiche),
                "inscrirePassage", 201);
        assertThat(evenement(messages, "file-attente-modifiee").at("/donnees/freestyle/nombreEnAttente").asInt()).isEqualTo(1);

        modes.retirerJoueurParti(UUID.fromString(soiree), joueur);

        var depart = evenement(messages, "file-attente-modifiee");
        assertThat(depart.at("/donnees/freestyle/nombreEnAttente").asInt()).isZero();
        assertThat(appeler(GET, capture, lecteur, null, "retrouverEtatSalle", 200).path("vue")).isEqualTo(depart.path("donnees"));
    }

    private void jouer(String racine, String manche, String interprete, String votant,
            UUID instrumentale, int note, LinkedBlockingQueue<JsonNode> messages) throws Exception {
        var inscription = new HashMap<String, Object>();
        inscription.put("envoiId", UUID.randomUUID());
        inscription.put("instrumentaleId", instrumentale);
        var recu = appeler(POST, racine + "/passages", interprete, inscription, "inscrirePassage", 201);
        String passage = racine + "/passages/" + recu.path("passageId").asString();
        evenement(messages, "file-attente-modifiee");
        var appel = appeler(POST, passage + "/appel", null, Map.of("numeroModification", 0), "appelerPassage", 200);
        evenement(messages, "passage-appele");
        appeler(POST, passage + "/presence", interprete, Map.of("envoiId", UUID.randomUUID(), "numeroModification", 1,
                "etapeId", appel.path("etapeId").asString()), "confirmerPresencePassage", 200);
        var depart = evenement(messages, "passage-demarre");
        assertThat(depart.at("/donnees/freestyle/grille/mots/0/positionMs").asLong()).isEqualTo(1250);
        assertThat(depart.at("/donnees/freestyle/grille/mots").size()).isEqualTo(8);
        socle.registre().retirer(UUID.fromString(manche));
        String soiree = depart.path("soireeId").asString();
        var restaure = (InstantaneFreestyle) service.instantane(UUID.fromString(soiree), UUID.fromString(manche));
        assertThat(restaure.etat().cycle().etapeId().toString()).isEqualTo(appel.path("etapeId").asString());
        var capture = appeler(GET, "/api/soirees/" + soiree + "/etat/manette", votant, null, "retrouverEtatManette", 200);
        assertThat(capture.at("/vue/freestyle/grille/mots").size()).isEqualTo(8);
        if (instrumentale != null) {
            String etape = appel.path("etapeId").asString();
            appeler(POST, racine + "/commandes", null, Map.of("action", "METTRE_EN_PAUSE", "etapeId", etape),
                    "piloterManche", 200);
            var pause = evenement(messages, "manche-en-pause");
            assertThat(pause.at("/donnees/freestyle/courant/etat").asString()).isEqualTo("EN_PAUSE");
            assertThat(pause.at("/donnees/freestyle/grille/mots")).isEqualTo(depart.at("/donnees/freestyle/grille/mots"));
            horloge.avancer(Duration.ofSeconds(20));
            assertThat(messages).isEmpty();
            appeler(POST, racine + "/commandes", null, Map.of("action", "REPRENDRE", "etapeId", etape), "piloterManche", 200);
            evenement(messages, "manche-reprise");
        }
        horloge.avancer(Duration.ofMillis(16_250));
        assertThat(evenement(messages, "passage-termine").at("/donnees/freestyle/grille").isNull()).isTrue();
        appeler(POST, passage + "/vote", votant, Map.of("envoiId", UUID.randomUUID(), "numeroModification", 3, "note", note),
                "voterPassage", 200);
        evenement(messages, "vote-enregistre");
        horloge.avancer(Duration.ofSeconds(30));
        evenement(messages, "vote-clos");
    }

    private JsonNode rejoindre(String code, String pseudo) throws Exception {
        return appeler(POST, "/api/soirees/rejoindre", null, Map.of("codeAcces", code, "pseudo", pseudo), "rejoindreSoiree", 201);
    }

    private JsonNode appeler(HttpMethod methode, String route, String secret, Object corps, String operation, int statut) throws Exception {
        return appeler(methode, route, secret, corps, operation, statut, UUID.randomUUID());
    }

    private JsonNode appeler(HttpMethod methode, String route, String secret, Object corps, String operation, int statut, UUID cle)
            throws Exception {
        var requete = RestClient.create("http://localhost:" + port).method(methode).uri(route);
        if (secret != null) { requete.header("Authorization", "Bearer " + secret); }
        else if (!route.equals("/api/soirees/rejoindre")) { requete.headers(entetes -> entetes.addAll(animateur.entetes())); }
        if (methode != GET) { requete.header("Idempotency-Key", cle.toString()); }
        if (corps != null) { requete.contentType(MediaType.APPLICATION_JSON).body(corps); }
        var reponse = requete.retrieve().onStatus(s -> s.isError(), (q, r) -> { }).toEntity(String.class);
        assertThat(reponse.getStatusCode().value()).as("%s %s", operation, reponse.getBody()).isEqualTo(statut);
        ContratApi.verifier(route.startsWith("/api/test/") ? "docs/api/prototype/openapi.yaml" : "docs/api/openapi.yaml", operation, reponse);
        return json.readTree(reponse.getBody());
    }

    private static JsonNode evenement(LinkedBlockingQueue<JsonNode> messages, String type) throws InterruptedException {
        var message = messages.poll(3, TimeUnit.SECONDS);
        assertThat(message).as(type).isNotNull();
        assertThat(message.path("type").asString()).isEqualTo(type);
        return message;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Temps {
        @Bean @Primary HorlogeFactice horlogeFreestyle() { return new HorlogeFactice(); }
    }
}
