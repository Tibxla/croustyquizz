package fr.croustyquizz.soiree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import fr.croustyquizz.manche.RefusDeCommande;
import fr.croustyquizz.soiree.EcranDeSalle.EtatLecteur;
import fr.croustyquizz.soiree.EcranDeSalle.EtatDossier;
import fr.croustyquizz.soiree.EcranDeSalle.IncidentManche;
import fr.croustyquizz.soiree.EcranDeSalle.SourceMusique;

class EcranDeSalleTest {

	private static final Instant DEBUT = Instant.parse("2026-11-28T18:00:00Z");
	private static final byte[] CLE = {1};
	private static final byte[] AUTRE_CLE = {2};
	private static final byte[] JETON = {3};

	@Test
	void uneCleExpireEtNePeutServirQuUneFois() {
		var ecran = new EcranDeSalle(UUID.randomUUID());
		Instant expiration = ecran.preparer(CLE, DEBUT);
		assertThatThrownBy(() -> ecran.installer(CLE, JETON, expiration)).isInstanceOf(RefusDeCommande.class);
		assertThat(ecran.getInstallationId()).isNull();

		ecran.preparer(CLE, expiration);
		ecran.installer(CLE, JETON, expiration);
		assertThatThrownBy(() -> ecran.installer(CLE, JETON, expiration)).isInstanceOf(RefusDeCommande.class);
		assertThat(ecran.getInstallationId()).isNotNull();
	}

	@Test
	void preparerUnAutreLienConserveLInstallationJusquaSonRemplacement() {
		var ecran = new EcranDeSalle(UUID.randomUUID());
		ecran.preparer(CLE, DEBUT);
		ecran.installer(CLE, JETON, DEBUT);
		UUID ancienne = ecran.getInstallationId();
		var lecteur = new EtatLecteur(false, SourceMusique.DOSSIER_DU_LIEU, EtatDossier.ATTENTE_ILLISIBLE,
				IncidentManche.AUTRE_LECTEUR_INSTRUMENTALE, 3);
		ecran.signaler(lecteur, DEBUT);

		ecran.preparer(AUTRE_CLE, DEBUT);
		assertThat(ecran.getInstallationId()).isEqualTo(ancienne);
		assertThat(ecran.estConnecte(DEBUT.plusSeconds(14))).isTrue();
		assertThat(ecran.estConnecte(DEBUT.plusSeconds(15))).isFalse();
		assertThat(ecran.lecteur()).isEqualTo(lecteur);

		assertThat(ecran.installer(AUTRE_CLE, JETON, DEBUT.plusSeconds(15))).isEqualTo(ancienne);
		assertThat(ecran.getInstallationId()).isNotEqualTo(ancienne);
		assertThat(ecran.lecteur()).isNull();
	}
}
