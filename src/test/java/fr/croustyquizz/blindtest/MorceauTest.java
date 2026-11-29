package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Artistes d'un Morceau (ADR 0009, point 6, #326) : l'artiste principal en premier, sans doublon. */
class MorceauTest {

	@Test
	void unMorceauSansAutreArtisteNAttendQueSonArtistePrincipal() {
		assertThat(new Morceau(1, "Halo", "Beyoncé", null).artistes()).containsExactly("Beyoncé");
	}

	@Test
	void lArtistePrincipalPasseEnPremierEtLesDoublonsDisparaissent() {
		Morceau morceau = new Morceau(67238735, "Get Lucky", "Daft Punk", null)
				.avecArtistes(List.of("Pharrell Williams", "Daft Punk", "Pharrell Williams", " "));

		assertThat(morceau.artistes()).containsExactly("Daft Punk", "Pharrell Williams");
		assertThat(morceau.artiste()).isEqualTo("Daft Punk");
	}

	@Test
	void unMorceauEnregistreAvantLesArtistesSeRelitAvecSonArtistePrincipal() {
		Morceau relu = JsonMapper.builder().build().readValue(
				"{\"idDeezer\":3135556,\"titre\":\"Halo\",\"artiste\":\"Beyoncé\",\"pochette\":null}", Morceau.class);

		assertThat(relu).isEqualTo(new Morceau(3135556, "Halo", "Beyoncé", null));
		assertThat(relu.artistes()).containsExactly("Beyoncé");
	}

}
