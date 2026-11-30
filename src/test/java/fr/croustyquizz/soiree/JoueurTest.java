package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class JoueurTest {

	@Test
	void laCleDePseudoConfondAccentsCasseEtEspaces() {
		assertThat(Joueur.cleDePseudo("Léa")).isEqualTo(Joueur.cleDePseudo("LEA")).isEqualTo("lea");
		assertThat(Joueur.cleDePseudo("  Jean   Luc ")).isEqualTo("jean luc");
		assertThat(Joueur.cleDePseudo("한글")).isEqualTo("한글");
	}

	@Test
	void laCleDePseudoConfondLeSymboleEtSonEmoji() {
		// U+FE0F demande le rendu emoji du soleil : à l'écran, c'est le même nom.
		assertThat(Joueur.cleDePseudo("Léa ☀️")).isEqualTo(Joueur.cleDePseudo("lea ☀")).isEqualTo("lea ☀");
	}

	@Test
	void laCleDePseudoConfondLesEspacesInsecables() {
		// Insécable (U+00A0), insécable fine (U+202F) : un clavier de téléphone peut les produire.
		assertThat(Joueur.cleDePseudo("Jean Luc")).isEqualTo(Joueur.cleDePseudo("Jean Luc")).isEqualTo("jean luc");
		assertThat(Joueur.cleDePseudo(" Léa ")).isEqualTo("lea");
	}

	@Test
	void lExclusionEstDefinitiveEtNeSeRepetePas() {
		Joueur joueur = new Joueur(SOIREE, "Léa", jeton, ARRIVEE);
		assertThat(joueur.isExclu()).isFalse();

		assertThat(joueur.exclure()).as("première Exclusion").isTrue();
		assertThat(joueur.isExclu()).isTrue();
		assertThat(joueur.exclure()).as("Exclusion répétée, sans changement").isFalse();
		assertThat(joueur.isExclu()).isTrue();
	}

	@Test
	void lAvertissementEstLeveParUnChangementDePseudo() {
		Joueur joueur = new Joueur(SOIREE, "Léa", jeton, ARRIVEE);
		assertThat(joueur.isAverti()).isFalse();

		assertThat(joueur.avertir()).isTrue();
		assertThat(joueur.isAverti()).isTrue();
		assertThat(joueur.avertir()).as("déjà averti").isFalse();

		joueur.changerPseudo("  Léa Sage ");
		assertThat(joueur.isAverti()).isFalse();
		assertThat(joueur.getPseudo()).isEqualTo("Léa Sage");
		assertThat(joueur.getPseudoNormalise()).isEqualTo("lea sage");
	}

	@Test
	void unJoueurExcluGardeLEquipeASesPoints() {
		Joueur joueur = new Joueur(SOIREE, "Léa", jeton, ARRIVEE);
		UUID croustillants = UUID.randomUUID();
		joueur.rejoindre(croustillants);

		joueur.exclure();

		// Il disparaît des listes, mais ses Points restent comptés à son Équipe (#344).
		assertThat(joueur.getEquipeId()).isEqualTo(croustillants);
	}

	@Test
	void unJoueurRejointUneEquipePuisEnChangeSansDoublonDeChangement() {
		Joueur joueur = new Joueur(SOIREE, "Léa", jeton, ARRIVEE);
		UUID croustillants = UUID.randomUUID();
		assertThat(joueur.getEquipeId()).isNull();

		assertThat(joueur.rejoindre(croustillants)).isTrue();
		assertThat(joueur.rejoindre(croustillants)).as("déjà membre").isFalse();
		assertThat(joueur.rejoindre(UUID.randomUUID())).isTrue();
		assertThat(joueur.getEquipeId()).isNotEqualTo(croustillants);
	}

	@Test
	void leNomDUneEquipeSuitLesReglesDuPseudo() {
		Equipe equipe = new Equipe(SOIREE, "  Les Crôustillants ", ARRIVEE);
		assertThat(equipe.getNom()).isEqualTo("Les Crôustillants");
		assertThat(equipe.getNomNormalise()).isEqualTo(new Equipe(SOIREE, "les croustillants", ARRIVEE).getNomNormalise());
		assertThatThrownBy(() -> new Equipe(SOIREE, "a".repeat(31), ARRIVEE)).isInstanceOf(PseudoInvalide.class);
	}

	@Test
	void renommerUneEquipeChangeSaCleEtNeChangeRienAvecLeMemeNom() {
		Equipe equipe = new Equipe(SOIREE, "Les Gourmands", ARRIVEE);
		assertThat(equipe.renommer(" Les Gourmands ")).as("même nom une fois nettoyé").isFalse();
		assertThat(equipe.renommer("Les Gourmêts")).isTrue();
		assertThat(equipe.getNom()).isEqualTo("Les Gourmêts");
		assertThat(equipe.getNomNormalise()).isEqualTo("les gourmets");
		assertThatThrownBy(() -> equipe.renommer("  ")).isInstanceOf(PseudoInvalide.class);
	}

	@Test
	void unPseudoFaitDEspacesInsecablesEstVide() {
		assertThatThrownBy(() -> new Joueur(SOIREE, "   ", jeton, ARRIVEE)).isInstanceOf(PseudoInvalide.class);
		assertThat(new Joueur(SOIREE, " Léa ", jeton, ARRIVEE).getPseudo()).isEqualTo("Léa");
	}

	private static final UUID SOIREE = UUID.randomUUID();
	private static final Instant ARRIVEE = Instant.parse("2026-11-12T19:41:07Z");

	private final JetonDeReconnexion jeton = JetonDeReconnexion.generer(new SecureRandom());

	@Test
	void arriveAvecSonPseudoSansEspacesAutour() {
		Joueur joueur = new Joueur(SOIREE, "  Léa ", jeton, ARRIVEE);

		assertThat(joueur.getPseudo()).isEqualTo("Léa");
		assertThat(joueur.getSoireeId()).isEqualTo(SOIREE);
		assertThat(joueur.getArriveLe()).isEqualTo(ARRIVEE);
		assertThat(joueur.isExclu()).isFalse();
	}

	@Test
	void refuseUnPseudoVide() {
		assertThatThrownBy(() -> new Joueur(SOIREE, "   ", jeton, ARRIVEE)).isInstanceOf(PseudoInvalide.class);
		assertThatThrownBy(() -> new Joueur(SOIREE, null, jeton, ARRIVEE)).isInstanceOf(PseudoInvalide.class);
	}

	@Test
	void compteLesCaracteresEtPasLesUnitesUtf16() {
		String trenteEmojis = "🎤".repeat(30);

		assertThat(new Joueur(SOIREE, trenteEmojis, jeton, ARRIVEE).getPseudo()).isEqualTo(trenteEmojis);
		assertThatThrownBy(() -> new Joueur(SOIREE, "a".repeat(31), jeton, ARRIVEE))
				.isInstanceOf(PseudoInvalide.class);
	}

}
