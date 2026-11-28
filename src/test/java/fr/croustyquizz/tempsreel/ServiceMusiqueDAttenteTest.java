package fr.croustyquizz.tempsreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Set;
import java.util.Map;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.PlatformTransactionManager;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatDeSoiree;
import fr.croustyquizz.manche.PouvoirsDelegues;
import fr.croustyquizz.manche.RefusDeCommande;
import fr.croustyquizz.manche.SocleDeManche;

/** Musique d'attente dans un contexte partiel, sans les beans de la Délégation (#67). */
class ServiceMusiqueDAttenteTest {
	private static final UUID SOIREE = UUID.randomUUID();
	private final DepotMusiqueDAttente depot = mock(DepotMusiqueDAttente.class);
	private final EtatDeSoiree soirees = mock(EtatDeSoiree.class);
	private final PublicationDeVues publication = mock(PublicationDeVues.class);

	@Test
	void sansControleDesDelegationsSeulLAnimateurRegleLaMusique() {
		when(soirees.existe(SOIREE)).thenReturn(true);
		when(depot.lire(SOIREE)).thenReturn(MusiqueDAttente.PAR_DEFAUT);
		var sansDelegation = new StaticListableBeanFactory().getBeanProvider(PouvoirsDelegues.class);
		var socle = new SocleDeManche(new VerrousSoiree(), mock(PlatformTransactionManager.class),
				null, null, null, publication, null, null, id -> false, List.of());
		var service = new ServiceMusiqueDAttente(depot, soirees, socle, sansDelegation);
		var reglage = new MusiqueDAttenteControleur.Reglage("COUPEE", null);

		var refus = catchThrowableOfType(RefusDeCommande.class, () ->
				service.regler(new Acteur(Acteur.Type.JOUEUR, UUID.randomUUID(), SOIREE), reglage, null));
		assertThat(refus.refus().code()).isEqualTo("ACCES_REFUSE");
		verify(publication, never()).publier(any(), any(Accepte.class));

		service.regler(new Acteur(Acteur.Type.ANIMATEUR, UUID.randomUUID(), SOIREE), reglage, null);
		verify(depot).enregistrer(SOIREE, new MusiqueDAttente(MusiqueDAttente.Etat.COUPEE, null));
		verify(publication).publier(SOIREE, new Accepte(Map.of("etat", "COUPEE"),
				Set.of(Destination.SALLE, Destination.CONSOLE), "musique-attente-modifiee"));
	}
}
