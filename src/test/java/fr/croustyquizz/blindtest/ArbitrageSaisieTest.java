package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Corps d'un arbitrage, dont l'empreinte d'idempotence vient de sa sérialisation. */
class ArbitrageSaisieTest {

	private final JsonMapper json = JsonMapper.builder().build();

	@Test
	void unArbitrageDeTitreGardeLEmpreinteDAvantLesArtistesMultiples() {
		UUID propositionId = UUID.fromString("17400000-0000-4000-8000-000000000040");
		var titre = new BlindTestControleur.Arbitrage(propositionId, PartieDuMorceau.TITRE, null, VerdictChamp.JUSTE);

		// Avant #327, le corps n'avait pas de champ artiste : un rejeu doit retrouver la même empreinte.
		assertThat(json.valueToTree(titre).propertyNames()).containsExactly("propositionId", "partie", "verdict");
	}

	@Test
	void unArbitrageDArtisteNommeLArtisteVise() {
		var artiste = new BlindTestControleur.Arbitrage(UUID.randomUUID(), PartieDuMorceau.ARTISTE, "Daft Punk",
				VerdictChamp.FAUX);

		assertThat(json.valueToTree(artiste).path("artiste").asString()).isEqualTo("Daft Punk");
	}

}
