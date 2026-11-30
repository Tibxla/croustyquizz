package fr.croustyquizz.karaoke;

import static fr.croustyquizz.karaoke.KaraokeJpaTest.enregistrerPourPalmares;
import static fr.croustyquizz.karaoke.KaraokeJpaTest.passagePourPalmares;
import static fr.croustyquizz.karaoke.KaraokeJpaTest.votePourPalmares;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import fr.croustyquizz.TestcontainersConfiguration;
import fr.croustyquizz.manche.*;
import fr.croustyquizz.passage.*;
import fr.croustyquizz.tempsreel.AssembleurDeVues;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "croustyquizz.quiz.actif=false")
@ActiveProfiles("recette")
@Import({TestcontainersConfiguration.class, ConfigurationTroisJoueurs.class})
class FournisseurPalmaresKaraokeTest {
    private static final Instant FIN = Instant.parse("2026-11-18T21:30:00Z");
    private final UUID soiree = UUID.randomUUID();
    @Autowired SocleDeManche socle;
    @Autowired AssembleurDeVues assembleur;
    @Autowired PersistanceKaraokeJpa persistance;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean(name = "etatDeSoireeEnregistree") EtatDeSoiree etatDeSoiree;

    @Test void attendUneFinDeKaraokeEtMasqueLePalmaresPendantUneMancheOuApresUnQuiz() {
        assertThat(palmares(Destination.SALLE).isNull()).isTrue();
        var premiere = new UUID(117, 1);
        manche(premiere, ModeDeJeu.KARAOKE, EtatManche.TERMINEE, FIN);
        assertThat(palmares(Destination.SALLE).isArray()).isTrue();
        assertThat(palmares(Destination.SALLE).size()).isZero();
        assertThat(palmares(Destination.CONSOLE).isArray()).isTrue();
        var seconde = new UUID(117, 2);
        manche(seconde, ModeDeJeu.QUIZ, EtatManche.EN_COURS, FIN.plusSeconds(1));
        assertThat(palmares(Destination.SALLE).isNull()).isTrue();
        manche(seconde, ModeDeJeu.QUIZ, EtatManche.EN_PAUSE, FIN.plusSeconds(2));
        assertThat(palmares(Destination.CONSOLE).isNull()).isTrue();
        // À heure égale, le plus grand identifiant désigne la dernière Manche terminée.
        manche(seconde, ModeDeJeu.QUIZ, EtatManche.TERMINEE, FIN);
        assertThat(palmares(Destination.SALLE).isNull()).isTrue();
        manche(premiere, ModeDeJeu.KARAOKE, EtatManche.TERMINEE, FIN.plusSeconds(3));
        assertThat(palmares(Destination.SALLE).isArray()).isTrue();
    }

    @Test void reunitLesPassagesDesDeuxManchesEtEnvoieLaListeCompleteALaSalle() {
        var premiere = UUID.randomUUID();
        var seconde = UUID.randomUUID();
        manche(premiere, ModeDeJeu.KARAOKE, EtatManche.TERMINEE, FIN.minusSeconds(60));
        manche(seconde, ModeDeJeu.KARAOKE, EtatManche.TERMINEE, FIN);
        UUID parti = UUID.randomUUID(), present = ConfigurationTroisJoueurs.joueursDe(soiree).getFirst();
        var transaction = new TransactionTemplate(socle.transactions());
        transaction.executeWithoutResult(statut -> {
            enregistrer(premiere, 1, List.of(parti, present), 4, 5);
            enregistrer(seconde, 3, List.of(present), 3, 0);
        });

        var console = palmares(Destination.CONSOLE);
        assertThat(console.findValuesAsString("numero")).containsExactly("2", "1", "3", "4");
        assertThat(console.size()).isEqualTo(4);
        assertThat(console.get(1).at("/interpretes/0/pseudo").asString()).isEqualTo("Joueur parti");
        assertThat(console.get(1).at("/interpretes/1/joueurId").asString()).isEqualTo(present.toString());
        assertThat(console.get(1).at("/chanson/titre").asString()).isEqualTo("Chanson 1");
        assertThat(console.get(3).path("rang").isNull()).isTrue();
        assertThat(console.get(3).path("moyenneDixiemes").isNull()).isTrue();
        // La salle reçoit la liste complète : elle en affiche le haut et compte les autres Passages (#236).
        assertThat(palmares(Destination.SALLE)).isEqualTo(console);
        assertThat(palmares(Destination.joueur(present)).isMissingNode()).isTrue();
    }

    @Test void retrouveLePalmaresFinalApresUneDerniereMancheDUnAutreMode() {
        doReturn(true).when(etatDeSoiree).estTerminee(soiree);
        manche(UUID.randomUUID(), ModeDeJeu.FREESTYLE, EtatManche.TERMINEE, FIN);
        assertThat(palmares(Destination.SALLE).isNull()).isTrue();
        assertThat(palmares(Destination.CONSOLE).isNull()).isTrue();

        UUID karaoke = UUID.randomUUID();
        manche(karaoke, ModeDeJeu.KARAOKE, EtatManche.TERMINEE, FIN.minusSeconds(60));
        var interpretes = List.of(ConfigurationTroisJoueurs.joueursDe(soiree).getFirst());
        new TransactionTemplate(socle.transactions()).executeWithoutResult(statut -> {
            enregistrer(karaoke, 1, interpretes, 2, 3);
            enregistrer(karaoke, 3, interpretes, 4, 5);
            enregistrer(karaoke, 5, interpretes, 1, 0);
        });

        assertThat(palmares(Destination.SALLE).findValuesAsString("numero")).containsExactly("4", "3", "2");
        assertThat(palmares(Destination.CONSOLE).findValuesAsString("numero")).containsExactly("4", "3", "2", "1", "5", "6");
    }

    @Test void ecarteUnPassageSansContenuSansCasserLesVuesNiLesRangs() {
        var manche = UUID.randomUUID();
        manche(manche, ModeDeJeu.KARAOKE, EtatManche.TERMINEE, FIN);
        var interpretes = List.of(ConfigurationTroisJoueurs.joueursDe(soiree).getFirst());
        var passages = List.of(
                passagePourPalmares(soiree, manche, 1, interpretes, EtatPassage.TERMINE, FIN.minusSeconds(30)),
                passagePourPalmares(soiree, manche, 2, interpretes, EtatPassage.TERMINE, FIN.minusSeconds(20)),
                passagePourPalmares(soiree, manche, 3, interpretes, EtatPassage.TERMINE, FIN.minusSeconds(10)));
        new TransactionTemplate(socle.transactions()).executeWithoutResult(statut -> enregistrerPourPalmares(persistance, passages,
                List.of(votePourPalmares(passages.get(0), FIN, notes(3)), votePourPalmares(passages.get(1), FIN, notes(5)),
                        votePourPalmares(passages.get(2), FIN, notes(4)))));
        jdbc.update("delete from karaoke_contenu_passage where passage_id = ?", passages.get(1).id());

        var console = palmares(Destination.CONSOLE);
        assertThat(console.findValuesAsString("numero")).containsExactly("3", "1");
        assertThat(console.findValuesAsString("rang")).containsExactly("1", "2");
        assertThat(palmares(Destination.SALLE)).isEqualTo(console);
    }

    private void manche(UUID id, ModeDeJeu mode, EtatManche etat, Instant modifieLe) {
        var transaction = new TransactionTemplate(socle.transactions());
        transaction.executeWithoutResult(statut -> {
            var manche = socle.depot().charger(id);
            if (manche == null) {
                String reglages = mode == ModeDeJeu.KARAOKE ? "{\"limitePassagesEnAttente\":2}"
                        : "{\"nombreEtapes\":1,\"tempsParEtapeSecondes\":20}";
                manche = new ManchePersistante(id, soiree, mode, reglages, FIN.minusSeconds(120));
            }
            manche.changerEtat(etat, modifieLe);
            socle.depot().enregistrer(manche);
        });
    }

    private void enregistrer(UUID manche, int numero, List<UUID> interpretes, int note, int noteSuivante) {
        var premier = passagePourPalmares(soiree, manche, numero, interpretes, EtatPassage.TERMINE, FIN.minusSeconds(20));
        var suivant = passagePourPalmares(soiree, manche, numero + 1L, interpretes, EtatPassage.TERMINE, FIN.minusSeconds(10));
        enregistrerPourPalmares(persistance, List.of(premier, suivant),
                List.of(votePourPalmares(premier, FIN, notes(note)), votePourPalmares(suivant, FIN, notes(noteSuivante))));
    }

    private static List<VoteRecu> notes(int note) {
        return note == 0 ? List.of() : List.of(new VoteRecu(UUID.randomUUID(), note, FIN.minusSeconds(1)));
    }

    private JsonNode palmares(Destination destination) {
        return socle.json().valueToTree(assembleur.assembler(soiree, destination, "manche-terminee").champs())
                .path("palmaresKaraoke");
    }
}
