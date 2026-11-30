package fr.croustyquizz.blindtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.ActionJoueur;
import fr.croustyquizz.manche.AttributionDePoints;
import fr.croustyquizz.manche.CommandeDeManche;
import fr.croustyquizz.manche.CommandePilotage;
import fr.croustyquizz.manche.ContexteDeManche;
import fr.croustyquizz.manche.ContratDeroulementDeManche;
import fr.croustyquizz.manche.DeroulementDeManche;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.HorlogeFactice;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.ReglagesDeManche;
import fr.croustyquizz.manche.ResultatDeCommande;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class DeroulementBlindTestTest extends ContratDeroulementDeManche {

	private static final URI LIEN = URI.create("https://cdnt-preview.dzcdn.net/extrait.mp3?hdnea=signe");
	private static final Morceau HALO = new Morceau(3135556, "Halo", "Beyoncé",
			URI.create("https://e-cdns-images.dzcdn.net/images/cover/halo.jpg"));
	private static final Morceau GET_LUCKY = new Morceau(67238735, "Get Lucky", "Daft Punk", null);
	private static final Morceau RESPECT = new Morceau(2114295, "Respect", "Aretha Franklin", null);
	private static final List<Morceau> SELECTION = List.of(HALO, GET_LUCKY, RESPECT);
	private static final ReglagesBlindTest REGLAGES = new ReglagesBlindTest(
			new SourceDeMorceaux(SourceDeMorceaux.Type.PLAYLIST, 908_622_995L), 3);

	private static final UUID LEA = JOUEUR;
	private static final UUID SAM = UUID.fromString("00000000-0000-0000-0000-00000000a002");
	private static final UUID NOE = UUID.fromString("00000000-0000-0000-0000-00000000a003");
	private static final UUID RETARDATAIRE = UUID.fromString("00000000-0000-0000-0000-00000000a009");

	private final Set<UUID> presents = new HashSet<>(Set.of(LEA, SAM, NOE));
	private List<Morceau> selection = SELECTION;
	private int etapesTirees;
	private long numeroBrouillon;
	private DeroulementBlindTest blindTest;

	private FabriqueBlindTest fabrique() {
		return new FabriqueBlindTest(mancheId -> selection, soireeId -> Set.copyOf(presents),
				() -> new UUID(0xb1d, ++etapesTirees));
	}

	@Override
	protected DeroulementDeManche creer(ContexteDeManche contexte) {
		blindTest = fabrique().creer(contexte, REGLAGES);
		return new LienFourniAuDemarrage(blindTest);
	}

	@Override
	protected ActionJoueur uneAction(UUID joueurId, Instant recueLe) {
		return new BuzzerMorceau(joueurId, "Léa", recueLe, UUID.randomUUID(), etape());
	}

	// --- Buzz et Proposition de titre ---

	// --- Plusieurs artistes (ADR 0009, points 6 à 10 et 15, #326 et #327) ---

	/** Manche manuelle dont le premier Morceau a les artistes donnés, déjà en lecture. */
	private void ouvrirFeaturing(Morceau premier, String... artistes) {
		selection = List.of(premier, HALO, RESPECT);
		blindTest = fabrique().creer(new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge, () -> { }, false), REGLAGES);
		blindTest.demarrer();
		assertThat(blindTest.ouvrirMorceau(etape(), new ExtraitDeMorceau(LIEN, List.of(artistes))))
				.isInstanceOf(Accepte.class);
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> vue(Destination destination) {
		return (Map<String, Object>) VuesBlindTest.projeter(MANCHE, blindTest.instantane(), destination);
	}

	private static AccuseProposition accuse(ResultatDeCommande resultat) {
		return (AccuseProposition) ((Accepte) resultat).accuse();
	}

	@Test
	void laRevelationEtLaReponseNommentTousLesArtistesLusALaPreparation() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");

		assertThat(blindTest.instantane().etat().selection().get(0).artistes())
				.containsExactly("Daft Punk", "Pharrell Williams");
		Map<?, ?> reponse = (Map<?, ?>) vue(Destination.CONSOLE).get("reponse");
		assertThat(reponse.get("artiste")).isEqualTo("Daft Punk");
		assertThat(reponse.get("artistes")).isEqualTo(List.of("Daft Punk", "Pharrell Williams"));
	}

	@Test
	void chaqueArtisteDUnFeaturingEstUnePartieQuiRapporteSaPartDes40Points() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		// Avant le premier artiste trouvé, rien ne trahit le featuring, sauf au Joueur qui a la main.
		assertThat(vue(Destination.SALLE).get("artistesRestants")).isNull();
		buzz(LEA);
		assertThat(vue(Destination.joueur(LEA)).get("champsArtiste")).isEqualTo(2);
		assertThat(vue(Destination.joueur(SAM)).get("champsArtiste")).isNull();

		AccuseProposition lea = accuse(blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(),
				UUID.randomUUID(), etape(), new BrouillonProposition("get lucky", List.of("daft punk", "")))));

		// Le champ Artiste vide à côté d'un artiste trouvé ne bloque pas : Pharrell Williams reste à trouver.
		assertThat(lea.artiste()).isEqualTo(VerdictChamp.JUSTE);
		assertThat(lea.pointsGagnes()).isEqualTo(80);
		assertThat(courant().bloques()).doesNotContain(LEA);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		assertThat(courant().partiesTrouvees()).extracting(PartieTrouvee::valeur, PartieTrouvee::points)
				.containsExactly(tuple("Get Lucky", 60), tuple("Daft Punk", 20));
		assertThat(vue(Destination.SALLE).get("artistesRestants")).isEqualTo(1);

		buzz(SAM);
		assertThat(vue(Destination.joueur(SAM)).get("champsDemandes")).isEqualTo(List.of("ARTISTE"));
		assertThat(vue(Destination.joueur(SAM)).get("champsArtiste")).isEqualTo(1);
		AccuseProposition sam = accuse(valider(SAM, "", "pharell williams"));

		assertThat(sam.pointsGagnes()).isEqualTo(20);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(blindTest.points()).containsExactly(
				new AttributionDePoints(LEA, 80, "Titre et artiste trouvés", true, 0),
				new AttributionDePoints(SAM, 20, "Artiste trouvé", true, 0));
	}

	@Test
	void lesChampsArtisteSontInterchangeablesEtUnMemeArtisteNeCompteQuUneFois() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);

		AccuseProposition lea = accuse(blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(),
				UUID.randomUUID(), etape(), new BrouillonProposition("", List.of("pharrell", "Pharrell Williams")))));

		assertThat(lea.pointsGagnes()).isEqualTo(20);
		assertThat(courant().partiesTrouvees()).extracting(PartieTrouvee::valeur).containsExactly("Pharrell Williams");
	}

	@Test
	void unTrioSePartageLes40PointsAvecLeResteALArtistePrincipal() {
		assertThat(PartieDuMorceau.partArtiste(0, 3)).isEqualTo(14);
		assertThat(PartieDuMorceau.partArtiste(1, 3)).isEqualTo(13);
		assertThat(PartieDuMorceau.partArtiste(2, 3)).isEqualTo(13);
		assertThat(PartieDuMorceau.partArtiste(0, 1)).isEqualTo(40);
		assertThat(PartieDuMorceau.partArtiste(3, 4)).isEqualTo(10);
	}

	@Test
	void aucunArtisteTrouveBloqueLeJoueur() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);

		AccuseProposition lea = accuse(blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(),
				UUID.randomUUID(), etape(), new BrouillonProposition("get lucky", List.of("justice", "")))));

		assertThat(lea.artiste()).isEqualTo(VerdictChamp.FAUX);
		assertThat(courant().bloques()).containsExactly(LEA);
	}

	@Test
	void lAnimateurAccordeOuRefuseUnArtisteAttenduNommeParSonNom() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);
		blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(), UUID.randomUUID(), etape(),
				new BrouillonProposition("", List.of("daft punk", "Pharel l'ami"))));

		ResultatDeCommande accord = arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Pharrell Williams",
				VerdictChamp.JUSTE);

		assertThat(accord).isInstanceOf(Accepte.class);
		assertThat(courant().partiesTrouvees()).extracting(PartieTrouvee::valeur)
				.containsExactly("Daft Punk", "Pharrell Williams");
		assertThat(courant().propositions().getFirst().artistes().trouves())
				.containsExactly(new ArtistesJuges.ArtisteCredite("Daft Punk", 20, false),
						new ArtistesJuges.ArtisteCredite("Pharrell Williams", 20, true));
		assertThat(courant().arbitrage()).isEqualTo(new ArbitrageMorceau(PartieDuMorceau.ARTISTE, "Pharrell Williams",
				LEA, "Léa", VerdictChamp.JUSTE));
		// Le titre reste faux : Léa reste bloquée, mais garde ses 40 points d'artiste.
		assertThat(courant().bloques()).containsExactly(LEA);

		// Refuser ses deux artistes rend sa partie Artiste fausse ; un artiste inconnu ou déjà refusé ne change rien.
		arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Daft Punk", VerdictChamp.FAUX);
		arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Pharrell Williams", VerdictChamp.FAUX);
		assertThat(courant().propositions().getFirst().artistes().verdict()).isEqualTo(VerdictChamp.FAUX);
		assertThat(courant().partiesTrouvees()).isEmpty();
		assertThat(((AccuseArbitrage) ((Accepte) arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Daft Punk",
				VerdictChamp.FAUX)).accuse()).modifie()).isFalse();
		refusAttendu(arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Justice", VerdictChamp.JUSTE),
				"ETAT_INCOMPATIBLE");
	}

	@Test
	void unArtisteNeSAccordePasAUnePropositionSansChampArtisteRempli() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);
		blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(), UUID.randomUUID(), etape(),
				new BrouillonProposition("get lucky", List.of("", ""))));

		refusAttendu(arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Daft Punk", VerdictChamp.JUSTE),
				"ETAT_INCOMPATIBLE");
	}

	@Test
	void accorderLeDernierArtisteManquantDeclencheLaRevelation() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);
		blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(), UUID.randomUUID(), etape(),
				new BrouillonProposition("get lucky", List.of("daft punk", "Phareel W."))));

		ResultatDeCommande accord = arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Pharrell Williams",
				VerdictChamp.JUSTE);

		assertThat(((Accepte) accord).typeEvenement()).isEqualTo("morceau-revele");
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
	}

	@Test
	void lePremierBuzzMetLExtraitEnPauseEtDonneLaMain() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(5));

		ResultatDeCommande resultat = buzz(LEA);

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.typeEvenement()).isEqualTo("buzz-recu");
			assertThat(accepte.aRepublier()).containsExactlyInAnyOrder(
					Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES);
			assertThat(accepte.accuse()).isInstanceOfSatisfying(AccuseBuzz.class, accuse -> {
				assertThat(accuse.joueurId()).isEqualTo(LEA);
				assertThat(accuse.rang()).isEqualTo(1);
			});
		});
		MorceauEnCours courant = courant();
		assertThat(courant.phase()).isEqualTo(PhaseBlindTest.PROPOSITION);
		assertThat(courant.lecture()).isEqualTo(new LectureExtrait(5000, null));
		assertThat(courant.main().joueurId()).isEqualTo(LEA);
		assertThat(courant.main().saisie()).isEqualTo(new Delai(horloge.maintenant().plusSeconds(20), null));
		assertThat(courant.lienExtrait()).isEqualTo(LIEN);
		assertThat(blindTest.instantane().dernierBuzz()).isEqualTo(((Accepte) resultat).accuse());
		refusAttendu(buzz(SAM), "BUZZ_NON_AUTORISE");
	}

	@Test
	void lEcheanceJugeLeDernierBrouillonRecu() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(3));
		buzz(LEA);

		ResultatDeCommande depot = deposer(LEA, "hallo", "");
		deposer(LEA, "halo", "BEYONCE");

		assertThat(depot).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.accuse()).isNull();
			assertThat(accepte.typeEvenement()).isEqualTo("brouillon-depose");
			assertThat(accepte.aRepublier()).containsExactly(Destination.joueur(LEA));
		});
		assertThat(courant().main().brouillon()).isEqualTo(new BrouillonProposition("halo", "BEYONCE"));
		horloge.avancer(Duration.ofMillis(19_999));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.PROPOSITION);
		horloge.avancer(Duration.ofMillis(1));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(fabrique().typeEvenementMinuteur(blindTest)).isEqualTo("morceau-revele");
		assertThat(blindTest.points()).containsExactly(
				new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 3000));
	}

	@Test
	void unBrouillonRejoueEnRetardNEcrasePasUnBrouillonPlusRecent() {
		demarrer();
		buzz(LEA);
		deposer(LEA, 2, "halo", "beyonce");
		Object retenu = blindTest.instantane();

		ResultatDeCommande rejeu = deposer(LEA, 1, "hal", "");

		assertThat(rejeu).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.accuse()).isNull();
			assertThat(accepte.aRepublier()).isEmpty();
		});
		assertThat(blindTest.instantane()).isEqualTo(retenu);
		assertThat(courant().main().brouillon()).isEqualTo(new BrouillonProposition("halo", "beyonce"));
		assertThat(courant().main().numeroBrouillon()).isEqualTo(2);
	}

	@Test
	void sansBrouillonLEcheanceBloqueLeJoueurEtRouvreLeBuzz() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(2));
		buzz(LEA);

		horloge.avancer(Duration.ofSeconds(20));

		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(courant().lecture()).isEqualTo(new LectureExtrait(2000, horloge.maintenant()));
		assertThat(fabrique().typeEvenementMinuteur(blindTest)).isEqualTo("proposition-jugee");
		assertThat(blindTest.points()).isEmpty();
	}

	@Test
	void uneFauteDeFrappeEtUnArticleNEmpechentPasDeTrouver() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(4));
		buzz(LEA);

		ResultatDeCommande resultat = valider(LEA, "halo", "la Beyonse");

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class, accepte -> {
			AccuseProposition accuse = (AccuseProposition) accepte.accuse();
			assertThat(accuse.titre()).isEqualTo(VerdictChamp.JUSTE);
			assertThat(accuse.artiste()).isEqualTo(VerdictChamp.JUSTE);
			assertThat(accuse.pointsGagnes()).isEqualTo(100);
		});
	}

	/** #291 : le titre allégé rapporte les points, et la salle voit le titre complet Deezer. */
	@Test
	void leTitreSansSonFeaturingSuffitEtLaSalleVoitLeTitreComplet() {
		Morceau getLuckyFeat = new Morceau(67238735, "Get Lucky (feat. Pharrell Williams)", "Daft Punk", null);
		selection = List.of(getLuckyFeat, HALO, RESPECT);
		blindTest = fabrique().creer(new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge, () -> { }), REGLAGES);
		demarrer();
		horloge.avancer(Duration.ofSeconds(4));
		buzz(LEA);

		ResultatDeCommande resultat = valider(LEA, "get lucky", "Daft Punk");

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class, accepte -> {
			AccuseProposition accuse = (AccuseProposition) accepte.accuse();
			assertThat(accuse.titre()).isEqualTo(VerdictChamp.JUSTE);
			assertThat(accuse.pointsGagnes()).isEqualTo(100);
		});
		assertThat(courant().partiesTrouvees()).extracting(PartieTrouvee::valeur)
				.containsExactly("Get Lucky (feat. Pharrell Williams)", "Daft Punk");
	}

	@Test
	void unePartieTrouveeEstMontreeEtLeMorceauContinue() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(4));
		buzz(LEA);

		ResultatDeCommande resultat = valider(LEA, "Halo", "Rihanna");

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.typeEvenement()).isEqualTo("proposition-jugee");
			assertThat(accepte.accuse()).isInstanceOfSatisfying(AccuseProposition.class, accuse -> {
				assertThat(accuse.titre()).isEqualTo(VerdictChamp.JUSTE);
				assertThat(accuse.artiste()).isEqualTo(VerdictChamp.FAUX);
				assertThat(accuse.pointsGagnes()).isEqualTo(60);
			});
		});
		MorceauEnCours courant = courant();
		assertThat(courant.phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		assertThat(courant.lecture()).isEqualTo(new LectureExtrait(4000, horloge.maintenant()));
		assertThat(courant.partiesTrouvees()).containsExactly(
				new PartieTrouvee(PartieDuMorceau.TITRE, "Halo", LEA, "Léa", 60));
		assertThat(courant.partiesDemandees(artistesDuMorceau())).containsExactly(PartieDuMorceau.ARTISTE);
		assertThat(courant.bloques()).containsExactly(LEA);
		refusAttendu(buzz(LEA), "BUZZ_NON_AUTORISE");

		horloge.avancer(Duration.ofSeconds(2));
		assertThat(buzz(SAM)).isInstanceOfSatisfying(Accepte.class,
				accepte -> assertThat(((AccuseBuzz) accepte.accuse()).rang()).isEqualTo(2));
		ResultatDeCommande artiste = valider(SAM, "", "beyonce");

		assertThat(artiste).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.typeEvenement()).isEqualTo("morceau-revele");
			AccuseProposition accuse = (AccuseProposition) accepte.accuse();
			assertThat(accuse.titre()).isEqualTo(VerdictChamp.NON_DEMANDE);
			assertThat(accuse.artiste()).isEqualTo(VerdictChamp.JUSTE);
			assertThat(accuse.pointsGagnes()).isEqualTo(40);
		});
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(blindTest.points()).containsExactly(
				new AttributionDePoints(LEA, 60, "Titre trouvé", true, 4000),
				new AttributionDePoints(SAM, 40, "Artiste trouvé", true, 6000));
	}

	@Test
	void unChampDemandeVideCompteFauxEtBloque() {
		demarrer();
		buzz(LEA);

		ResultatDeCommande resultat = valider(LEA, "  ", "Beyoncé");

		AccuseProposition accuse = (AccuseProposition) ((Accepte) resultat).accuse();
		assertThat(accuse.titre()).isEqualTo(VerdictChamp.FAUX);
		assertThat(accuse.artiste()).isEqualTo(VerdictChamp.JUSTE);
		assertThat(accuse.pointsGagnes()).isEqualTo(40);
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
	}

	@Test
	void unTitreEtUnArtisteDUnMemeBuzzDonnentUneSeuleAttribution() {
		demarrer();
		horloge.avancer(Duration.ofMillis(7250));
		buzz(SAM);

		valider(SAM, "HALO", "beyonce");

		assertThat(blindTest.points()).containsExactly(
				new AttributionDePoints(SAM, 100, "Titre et artiste trouvés", true, 7250));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
	}

	@Test
	void unRetardataireBuzzeAussitot() {
		demarrer();

		assertThat(buzz(RETARDATAIRE)).isInstanceOf(Accepte.class);
		assertThat(courant().main().joueurId()).isEqualTo(RETARDATAIRE);
	}

	@Test
	void refuseLaSaisieDUnJoueurSansLaMainOuDejaJuge() {
		demarrer();
		buzz(LEA);

		refusAttendu(deposer(SAM, "Halo", ""), "ETAT_INCOMPATIBLE");
		refusAttendu(valider(SAM, "Halo", ""), "ETAT_INCOMPATIBLE");
		valider(LEA, "Hello", "Adele");
		Object avant = blindTest.instantane();

		refusAttendu(valider(LEA, "Halo", "Beyoncé"), "HORS_DELAI");
		refusAttendu(deposer(LEA, "Halo", "Beyoncé"), "HORS_DELAI");
		assertThat(blindTest.instantane()).isEqualTo(avant);
	}

	@Test
	void apresUnJugementALEcheanceQuiReveleLeMorceauLaSaisieEstHorsDelai() {
		demarrer();
		buzz(LEA);
		valider(LEA, "", "Beyoncé");
		buzz(SAM);
		deposer(SAM, "halo", "");
		horloge.avancer(Duration.ofSeconds(20));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		Object revele = blindTest.instantane();

		refusAttendu(valider(SAM, "halo", ""), "HORS_DELAI");
		refusAttendu(deposer(SAM, "halo", ""), "HORS_DELAI");
		refusAttendu(valider(LEA, "Halo", ""), "HORS_DELAI");
		refusAttendu(valider(NOE, "Halo", ""), "ETAT_INCOMPATIBLE");
		refusAttendu(buzz(NOE), "BUZZ_NON_AUTORISE");
		assertThat(blindTest.instantane()).isEqualTo(revele);
	}

	@Test
	void uneSaisieApresLEcheanceEstRefuseeAvantQueLeRappelNeLaJuge() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(4));
		buzz(LEA);
		deposer(LEA, "Halo", "Beyoncé");
		InstantaneBlindTest avant = blindTest.instantane();
		UUID etapeId = avant.courant().etapeId();
		HorlogeFactice rappelEnAttente = new HorlogeFactice(horloge.maintenant().plusSeconds(25));
		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), rappelEnAttente, () -> finsSignalees++),
				REGLAGES, avant.etat(), avant.etatManche());

		refusAttendu(restaure.recevoir(new DeposerBrouillon(LEA, rappelEnAttente.maintenant(), etapeId, 99,
				new BrouillonProposition("Hello", ""))), "HORS_DELAI");
		refusAttendu(restaure.recevoir(new ValiderProposition(LEA, rappelEnAttente.maintenant(), UUID.randomUUID(),
				etapeId, new BrouillonProposition("Hello", ""))), "HORS_DELAI");
		assertThat(restaure.instantane()).isEqualTo(avant);

		rappelEnAttente.avancer(Duration.ZERO);
		assertThat(restaure.instantane().courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(restaure.points()).containsExactly(
				new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 4000));
	}

	@Test
	void unBuzzRecuA30sDExtraitEstRefuseAvantQueLeRappelNeRevele() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(10));
		InstantaneBlindTest avant = blindTest.instantane();
		HorlogeFactice rappelEnAttente = new HorlogeFactice(horloge.maintenant().plusMillis(20_001));
		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), rappelEnAttente, () -> finsSignalees++),
				REGLAGES, avant.etat(), avant.etatManche());

		refusAttendu(restaure.recevoir(new BuzzerMorceau(SAM, "Sam", rappelEnAttente.maintenant(), UUID.randomUUID(),
				avant.courant().etapeId())), "BUZZ_NON_AUTORISE");
		assertThat(restaure.instantane()).isEqualTo(avant);

		rappelEnAttente.avancer(Duration.ZERO);
		assertThat(restaure.instantane().courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
	}

	// --- Fin d'un Morceau ---

	@Test
	void leMorceauSeTermineAuBoutDe30sDExtraitHorsPauses() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(10));
		buzz(LEA);
		horloge.avancer(Duration.ofSeconds(2));
		valider(LEA, "Single Ladies", "Shakira");

		horloge.avancer(Duration.ofMillis(19_999));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		horloge.avancer(Duration.ofMillis(1));

		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().lecture()).isNull();
		assertThat(courant().lienExtrait()).isNull();
		assertThat(fabrique().typeEvenementMinuteur(blindTest)).isEqualTo("morceau-revele");
	}

	@Test
	void leMorceauSeTermineQuandTousLesJoueursSontBloques() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Crazy in Love", "Beyoncé");
		buzz(SAM);
		valider(SAM, "", "");
		buzz(NOE);

		ResultatDeCommande dernier = valider(NOE, "Hello", "Rihanna");

		assertThat(((Accepte) dernier).typeEvenement()).isEqualTo("morceau-revele");
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().bloques()).containsExactly(LEA, SAM, NOE);
	}

	@Test
	void unMorceauReveleRefuseLeBuzzEtUnMorceauPasseLeRendPerime() {
		demarrer();
		UUID premier = etape();
		blindTest.passerEtape(pilotage());
		Object revele = blindTest.instantane();

		refusAttendu(blindTest.recevoir(new BuzzerMorceau(LEA, "Léa", horloge.maintenant(), UUID.randomUUID(),
				premier)), "BUZZ_NON_AUTORISE");
		assertThat(blindTest.instantane()).isEqualTo(revele);

		blindTest.passerEtape(pilotage());
		ouvrir();
		Object second = blindTest.instantane();
		refusAttendu(blindTest.recevoir(new BuzzerMorceau(LEA, "Léa", horloge.maintenant(), UUID.randomUUID(),
				premier)), "COMMANDE_PERIMEE");
		refusAttendu(blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(), UUID.randomUUID(),
				premier, BrouillonProposition.VIDE)), "COMMANDE_PERIMEE");
		assertThat(blindTest.instantane()).isEqualTo(second);
	}

	// --- Enchaînement des Morceaux ---

	@Test
	void enPilotageAutomatiqueLeMorceauSuivantEstPrepare8sApresLaRevelation() {
		demarrerAutomatique();
		UUID premier = etape();

		horloge.avancer(Duration.ofSeconds(30));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().attente()).isEqualTo(new Delai(horloge.maintenant().plusSeconds(8), null));
		horloge.avancer(Duration.ofMillis(7999));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		horloge.avancer(Duration.ofMillis(1));

		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.PREPARATION);
		assertThat(courant().numero()).isEqualTo(2);
		assertThat(etape()).isNotEqualTo(premier);
		assertThat(fabrique().typeEvenementMinuteur(blindTest)).isEqualTo("morceau-en-preparation");
		assertThat(blindTest.extraitAPreparer()).contains(new ExtraitAPreparer(etape(), GET_LUCKY.idDeezer()));
		assertThat(horloge.minuteursEnAttente()).isZero();
	}

	@Test
	void enPilotageAutomatiqueLaMancheSeTermine8sApresLeDernierMorceau() {
		demarrerAutomatique();
		for (int numero = 1; numero < SELECTION.size(); numero++) {
			horloge.avancer(Duration.ofSeconds(38));
			ouvrir();
		}

		horloge.avancer(Duration.ofSeconds(38));

		assertThat(blindTest.estTerminee()).isTrue();
		assertThat(finsSignalees).isEqualTo(1);
		assertThat(fabrique().typeEvenementMinuteur(blindTest)).isEqualTo("manche-terminee");
	}

	@Test
	void enPilotageManuelUnPremierPasserEtapeReveleEtLeSecondPasseAuSuivant() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(30));
		horloge.avancer(Duration.ofMinutes(5));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().attente()).isNull();

		ResultatDeCommande suivant = blindTest.passerEtape(pilotage());

		assertThat(((Accepte) suivant).typeEvenement()).isEqualTo("morceau-en-preparation");
		assertThat(courant().numero()).isEqualTo(2);
		ouvrir();
		buzz(LEA);
		ResultatDeCommande revelation = blindTest.passerEtape(pilotage());
		assertThat(((Accepte) revelation).typeEvenement()).isEqualTo("morceau-revele");
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().main()).isNull();
		assertThat(horloge.minuteursEnAttente()).isZero();
	}

	@Test
	void lePilotageNommeToujoursLeMorceauAffiche() {
		assertThat(blindTest.viseEtape(null)).isTrue();
		demarrer();
		UUID premier = etape();

		assertThat(blindTest.viseEtape(null)).isFalse();
		assertThat(blindTest.viseEtape(premier)).isTrue();
		blindTest.passerEtape(pilotage());
		assertThat(blindTest.viseEtape(premier)).isTrue();
		blindTest.passerEtape(pilotage());
		assertThat(blindTest.viseEtape(premier)).isFalse();
		assertThat(blindTest.viseEtape(etape())).isTrue();
	}

	@Test
	void leDernierBuzzSurvitAuMorceauSuivantEtALaRestauration() {
		demarrer();
		AccuseBuzz buzzDeLea = (AccuseBuzz) ((Accepte) buzz(LEA)).accuse();
		blindTest.passerEtape(pilotage());
		blindTest.passerEtape(pilotage());
		InstantaneBlindTest avant = blindTest.instantane();

		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), new HorlogeFactice(horloge.maintenant()), () -> { }),
				REGLAGES, avant.etat(), avant.etatManche());

		assertThat(avant.dernierBuzz()).isEqualTo(buzzDeLea);
		assertThat(restaure.instantane().dernierBuzz()).isEqualTo(buzzDeLea);
	}

	@Test
	void enPilotageManuelPasserLaDerniereRevelationTermineLaManche() {
		demarrer();
		for (int numero = 1; numero < SELECTION.size(); numero++) {
			blindTest.passerEtape(pilotage());
			blindTest.passerEtape(pilotage());
			ouvrir();
		}
		blindTest.passerEtape(pilotage());

		ResultatDeCommande fin = blindTest.passerEtape(pilotage());

		assertThat(((Accepte) fin).typeEvenement()).isEqualTo("manche-terminee");
		assertThat(blindTest.estTerminee()).isTrue();
	}

	@Test
	void unMorceauSansExtraitEstSauteSansPoints() {
		blindTest.demarrer();

		ResultatDeCommande saut = blindTest.sauterMorceau(etape());

		assertThat(((Accepte) saut).typeEvenement()).isEqualTo("morceau-saute");
		assertThat(courant().numero()).isEqualTo(2);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.PREPARATION);
		assertThat(blindTest.points()).isEmpty();
	}

	@Test
	void unDernierMorceauSansExtraitTermineLaManche() {
		blindTest.demarrer();
		blindTest.sauterMorceau(etape());
		blindTest.sauterMorceau(etape());

		ResultatDeCommande fin = blindTest.sauterMorceau(etape());

		assertThat(((Accepte) fin).typeEvenement()).isEqualTo("manche-terminee");
		assertThat(blindTest.estTerminee()).isTrue();
		assertThat(finsSignalees).isEqualTo(1);
		assertThat(blindTest.extraitAPreparer()).isEmpty();
	}

	@Test
	void unLienPourUnMorceauQuiNEstPlusAttenduEstAbandonne() {
		blindTest.demarrer();
		UUID premier = etape();
		ouvrir();
		Object avant = blindTest.instantane();

		refusAttendu(blindTest.ouvrirMorceau(premier, LIEN), "COMMANDE_PERIMEE");
		refusAttendu(blindTest.sauterMorceau(premier), "COMMANDE_PERIMEE");
		refusAttendu(blindTest.ouvrirMorceau(UUID.randomUUID(), LIEN), "COMMANDE_PERIMEE");
		assertThat(blindTest.instantane()).isEqualTo(avant);
		assertThat(blindTest.extraitAPreparer()).isEmpty();
	}

	// --- Pause et restauration ---

	@Test
	void laPauseGeleLExtraitEtLeTempsDeSaisieRestant() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(1));
		buzz(LEA);
		horloge.avancer(Duration.ofSeconds(5));
		assertThat(deposer(LEA, "Halo", "Beyoncé")).isInstanceOf(Accepte.class);

		blindTest.mettreEnPause(pilotage());
		Object enPause = blindTest.instantane();
		horloge.avancer(Duration.ofHours(1));

		assertThat(blindTest.instantane()).isEqualTo(enPause);
		assertThat(courant().main().saisie()).isEqualTo(new Delai(null, 15_000L));
		refusAttendu(buzz(SAM), "BUZZ_NON_AUTORISE");
		refusAttendu(valider(LEA, "Halo", "Beyoncé"), "ETAT_INCOMPATIBLE");
		// La saisie est figée pendant la pause (#334) : le brouillon retenu avant elle sera jugé.
		refusAttendu(deposer(LEA, "Hello", "Adele"), "ETAT_INCOMPATIBLE");
		assertThat(blindTest.instantane()).isEqualTo(enPause);

		blindTest.reprendre(pilotage());
		assertThat(courant().main().saisie()).isEqualTo(new Delai(horloge.maintenant().plusSeconds(15), null));
		assertThat(courant().lecture().enLecture()).isFalse();
		horloge.avancer(Duration.ofSeconds(15));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(blindTest.points()).containsExactly(
				new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 1000));
	}

	@Test
	void laPauseGeleLExtraitEnLecture() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(12));
		blindTest.mettreEnPause(pilotage());
		assertThat(courant().lecture()).isEqualTo(new LectureExtrait(12_000, null));

		horloge.avancer(Duration.ofMinutes(3));
		blindTest.reprendre(pilotage());
		horloge.avancer(Duration.ofMillis(17_999));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		horloge.avancer(Duration.ofMillis(1));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
	}

	@Test
	void unMorceauOuvertPendantLaPauseAttendLaReprise() {
		blindTest.demarrer();
		blindTest.mettreEnPause(pilotage());

		ouvrir();

		assertThat(courant().lecture()).isEqualTo(new LectureExtrait(0, null));
		assertThat(horloge.minuteursEnAttente()).isZero();
		blindTest.reprendre(pilotage());
		assertThat(courant().lecture()).isEqualTo(new LectureExtrait(0, horloge.maintenant()));
		horloge.avancer(Duration.ofSeconds(30));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
	}

	@Test
	void laRestaurationEnPleineSaisieReprogrammeLeTempsRestant() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(5));
		buzz(LEA);
		deposer(LEA, "Halo", "");
		horloge.avancer(Duration.ofSeconds(7));
		InstantaneBlindTest avant = blindTest.instantane();
		HorlogeFactice apresRedemarrage = new HorlogeFactice(horloge.maintenant());

		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), apresRedemarrage, () -> finsSignalees++),
				REGLAGES, avant.etat(), avant.etatManche());

		assertThat(restaure.instantane()).isEqualTo(avant);
		assertThat(apresRedemarrage.minuteursEnAttente()).isEqualTo(1);
		apresRedemarrage.avancer(Duration.ofMillis(12_999));
		assertThat(restaure.instantane().courant().phase()).isEqualTo(PhaseBlindTest.PROPOSITION);
		apresRedemarrage.avancer(Duration.ofMillis(1));
		assertThat(restaure.instantane().courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		assertThat(restaure.points()).containsExactly(new AttributionDePoints(LEA, 60, "Titre trouvé", true, 5000));
	}

	@Test
	void laRestaurationEnPauseNeProgrammeRien() {
		demarrer();
		buzz(LEA);
		blindTest.mettreEnPause(pilotage());
		InstantaneBlindTest avant = blindTest.instantane();
		HorlogeFactice apresRedemarrage = new HorlogeFactice(horloge.maintenant().plusSeconds(600));

		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), apresRedemarrage, () -> finsSignalees++),
				REGLAGES, avant.etat(), EtatManche.EN_PAUSE);

		assertThat(restaure.instantane()).isEqualTo(avant);
		assertThat(apresRedemarrage.minuteursEnAttente()).isZero();
	}

	// --- Arbitrage de l'Animateur (ADR 0009, point 15) ---

	@Test
	void accorderUnChampFauxDonneSesPointsDebloqueLeJoueurEtReveleLeMorceau() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(4));
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		assertThat(courant().bloques()).containsExactly(LEA);

		ResultatDeCommande resultat = arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE);

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.typeEvenement()).isEqualTo("morceau-revele");
			assertThat(accepte.aRepublier()).contains(Destination.SALLE, Destination.CONSOLE);
			assertThat(((AccuseArbitrage) accepte.accuse()).modifie()).isTrue();
		});
		MorceauEnCours courant = courant();
		assertThat(courant.phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant.bloques()).isEmpty();
		assertThat(courant.partiesTrouvees()).extracting(PartieTrouvee::partie)
				.containsExactly(PartieDuMorceau.TITRE, PartieDuMorceau.ARTISTE);
		assertThat(courant.arbitrage())
				.isEqualTo(new ArbitrageMorceau(PartieDuMorceau.ARTISTE, "Beyoncé", LEA, "Léa", VerdictChamp.JUSTE));
		assertThat(courant.propositions().getFirst().artistes()).isEqualTo(new ArtistesJuges(List.of("Queen B"), true,
				List.of(new ArtistesJuges.ArtisteCredite("Beyoncé", 40, true))));
		assertThat(blindTest.points())
				.containsExactly(new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 4000));
	}

	@Test
	void refuserUnChampJusteAvantLaRevelationLeRedemandeAuxAutres() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "");

		ResultatDeCommande resultat = arbitrer(LEA, PartieDuMorceau.TITRE, VerdictChamp.FAUX);

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class,
				accepte -> assertThat(accepte.typeEvenement()).isEqualTo("verdict-renverse"));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		assertThat(courant().partiesTrouvees()).isEmpty();
		assertThat(courant().partiesDemandees(artistesDuMorceau())).containsExactlyInAnyOrder(PartieDuMorceau.TITRE, PartieDuMorceau.ARTISTE);
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(blindTest.points()).isEmpty();

		horloge.avancer(Duration.ofSeconds(2));
		buzz(SAM);
		assertThat(valider(SAM, "Halo", "Beyoncé")).isInstanceOfSatisfying(Accepte.class,
				accepte -> assertThat(((AccuseProposition) accepte.accuse()).pointsGagnes()).isEqualTo(100));
	}

	@Test
	void refuserUnChampApresLaRevelationLaMaintient() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Beyoncé");
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);

		ResultatDeCommande resultat = arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.FAUX);

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class,
				accepte -> assertThat(accepte.typeEvenement()).isEqualTo("verdict-renverse"));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().partiesTrouvees()).extracting(PartieTrouvee::partie).containsExactly(PartieDuMorceau.TITRE);
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(blindTest.points()).containsExactly(new AttributionDePoints(LEA, 60, "Titre trouvé", true, 0));
	}

	@Test
	void uneValidationNeFaitPasJugerPlusDArtistesQueLeFormulaireNEnMontrait() {
		demarrer();
		buzz(LEA);

		blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(), UUID.randomUUID(), etape(),
				new BrouillonProposition("", List.of("Rihanna", "Beyoncé"))));

		ArtistesJuges artistes = courant().propositions().getFirst().artistes();
		assertThat(artistes.saisies()).containsExactly("Rihanna");
		assertThat(artistes.verdict()).isEqualTo(VerdictChamp.FAUX);
		assertThat(blindTest.points()).isEmpty();
	}

	@Test
	void unBrouillonAuDelaDuFormulaireEstTronqueAvantDEtreJugeALEcheance() {
		demarrer();
		buzz(LEA);
		blindTest.recevoir(new DeposerBrouillon(LEA, horloge.maintenant(), etape(), 1,
				new BrouillonProposition("", List.of("", "Beyoncé"))));
		assertThat(courant().main().brouillon().artistes()).containsExactly("");

		horloge.avancer(Duration.ofSeconds(20));

		assertThat(courant().propositions().getFirst().artistes().trouves()).isEmpty();
		assertThat(blindTest.points()).isEmpty();
	}

	@Test
	void sansArtisteDemandeLeBrouillonGardeUnChampArtisteVide() {
		demarrer();
		buzz(LEA);
		valider(LEA, "", "Beyoncé");
		buzz(SAM);

		deposer(SAM, 1, "Hal", "Queen B");

		// Le contrat montre toujours au moins un champ Artiste dans monBrouillon, vide quand aucun n'est demandé.
		assertThat(vue(Destination.joueur(SAM))).containsEntry("champsArtiste", 0);
		assertThat(((Map<?, ?>) vue(Destination.joueur(SAM)).get("monBrouillon")).get("artistes")).isEqualTo(List.of(""));
	}

	@Test
	void unMorceauAOnzeArtistesNeDonneQueDixChampsQuiTrouventNImporteLequel() {
		String[] artistes = { "Daft Punk", "Pharrell Williams", "Nile Rodgers", "Giorgio Moroder", "Julian Casablancas",
				"Panda Bear", "Todd Edwards", "DJ Falcon", "Chilly Gonzales", "Paul Williams", "Omar Hakim" };
		ouvrirFeaturing(GET_LUCKY, artistes);
		buzz(LEA);
		assertThat(vue(Destination.joueur(LEA)).get("champsArtiste")).isEqualTo(10);

		blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(), UUID.randomUUID(), etape(),
				new BrouillonProposition("", List.of("omar hakim", "", "", "", "", "", "", "", "", "", "daft punk"))));

		assertThat(courant().propositions().getFirst().artistes().trouves())
				.extracting(ArtistesJuges.ArtisteCredite::artiste).containsExactly("Omar Hakim");
	}

	@Test
	void unFormulaireDontPlusAucunArtisteNeResteNeDemandeNiNeBloquePourLArtiste() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(SAM);
		valider(SAM, "", "daft punk");
		buzz(NOE);
		valider(NOE, "", "Kanye");
		buzz(LEA);
		// Pendant la saisie de Léa, l'Animateur accorde Pharrell à Noé et rouvre Daft Punk, absent du formulaire de Léa.
		arbitrerArtiste(etape(), NOE, PartieDuMorceau.ARTISTE, "Pharrell Williams", VerdictChamp.JUSTE);
		arbitrerArtiste(etape(), SAM, PartieDuMorceau.ARTISTE, "Daft Punk", VerdictChamp.FAUX);

		Map<String, Object> manette = vue(Destination.joueur(LEA));
		assertThat(manette.get("champsDemandes")).isEqualTo(List.of("TITRE"));
		assertThat(manette.get("champsArtiste")).isEqualTo(0);
		AccuseProposition accuse = accuse(blindTest.recevoir(new ValiderProposition(LEA, horloge.maintenant(),
				UUID.randomUUID(), etape(), new BrouillonProposition("get lucky", List.of()))));
		assertThat(accuse.artiste()).isEqualTo(VerdictChamp.NON_DEMANDE);
		assertThat(courant().bloques()).doesNotContain(LEA);
	}

	@Test
	void unArtisteRefuseAvantLaRevelationNEstPasNommeALaSalleNiAuxManettes() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);
		valider(LEA, "", "pharrell williams");

		arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Pharrell Williams", VerdictChamp.FAUX);

		for (Destination destination : List.of(Destination.SALLE, Destination.joueur(SAM))) {
			Map<?, ?> annonce = (Map<?, ?>) vue(destination).get("arbitrage");
			assertThat(annonce.get("partie")).isEqualTo("ARTISTE");
			assertThat(annonce.get("artiste")).isNull();
			assertThat(vue(destination).toString()).doesNotContain("Pharrell");
		}
		// Accordé, l'artiste est trouvé, donc déjà public : l'annonce le nomme.
		arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Pharrell Williams", VerdictChamp.JUSTE);
		assertThat(((Map<?, ?>) vue(Destination.SALLE).get("arbitrage")).get("artiste")).isEqualTo("Pharrell Williams");
	}

	@Test
	void uneMancheEnregistreeAvantLesArtistesSeRestaureAvecSesPointsEtResteArbitrable() {
		demarrer();
		horloge.avancer(Duration.ofSeconds(3));
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE);
		buzz(SAM);
		valider(SAM, "", "");
		InstantaneBlindTest avant = blindTest.instantane();

		// Avant #327, une Proposition jugée portait un seul champ « artiste » (ChampJuge) au lieu de « artistes ».
		JsonMapper json = JsonMapper.builder().build();
		ObjectNode etat = json.valueToTree(avant.etat());
		for (JsonNode proposition : etat.path("courant").path("propositions")) {
			ObjectNode ancienne = (ObjectNode) proposition;
			JsonNode artistes = ancienne.remove("artistes");
			boolean juste = !artistes.path("trouves").isEmpty();
			ancienne.putObject("artiste")
					.put("saisie", artistes.path("saisies").get(0).asString())
					.put("verdict", juste ? "JUSTE" : "FAUX")
					.put("arbitre", juste && artistes.path("trouves").get(0).path("arbitre").asBoolean());
		}
		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge, () -> finsSignalees++), REGLAGES,
				json.treeToValue(etat, EtatBlindTestPersiste.class), avant.etatManche());

		assertThat(restaure.instantane()).isEqualTo(avant);
		assertThat(restaure.points()).containsExactly(
				new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 3000));
		// Refuser l'artiste accordé avant le redéploiement retire ses 40 points, au même temps de Buzz.
		blindTest = restaure;
		assertThat(arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.FAUX)).isInstanceOf(Accepte.class);
		assertThat(blindTest.points()).containsExactly(new AttributionDePoints(LEA, 60, "Titre trouvé", true, 3000));
	}

	@Test
	void unDuoEnregistreAvantLesArtistesNeRapporteRienDePlusQueSesQuaranteMorceaux() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);
		valider(LEA, "", "daft punk");

		// Avant #327, la partie Artiste trouvée valait ses 40 points entiers, invité du duo compris.
		JsonMapper json = JsonMapper.builder().build();
		ObjectNode etat = json.valueToTree(blindTest.instantane().etat());
		for (JsonNode trouvee : etat.path("courant").path("partiesTrouvees")) {
			if ("ARTISTE".equals(trouvee.path("partie").asString())) {
				((ObjectNode) trouvee).put("points", PartieDuMorceau.ARTISTE.points());
			}
		}
		ObjectNode ancienne = (ObjectNode) etat.path("courant").path("propositions").get(0);
		JsonNode artistes = ancienne.remove("artistes");
		ancienne.putObject("artiste").put("saisie", artistes.path("saisies").get(0).asString()).put("verdict", "JUSTE")
				.put("arbitre", false);
		blindTest = fabrique().restaurer(new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge, () -> { }),
				REGLAGES, json.treeToValue(etat, EtatBlindTestPersiste.class), blindTest.instantane().etatManche());

		// La partie Artiste est complète : Pharrell n'est plus demandé, ni accordable par arbitrage.
		assertThat(blindTest.points()).containsExactly(new AttributionDePoints(LEA, 40, "Artiste trouvé", true, 0));
		buzz(SAM);
		assertThat(vue(Destination.joueur(SAM))).containsEntry("champsDemandes", List.of("TITRE"))
				.containsEntry("champsArtiste", 0);
		assertThat(arbitrerArtiste(etape(), LEA, PartieDuMorceau.ARTISTE, "Pharrell Williams", VerdictChamp.JUSTE))
				.isNotInstanceOf(Accepte.class);
		assertThat(blindTest.points()).containsExactly(new AttributionDePoints(LEA, 40, "Artiste trouvé", true, 0));
	}

	@Test
	void revenirAuVerdictDeLaCorrectionEffaceLaMarqueDArbitrage() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE);

		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.FAUX);

		assertThat(courant().propositions().getFirst().artistes()).isEqualTo(new ArtistesJuges(List.of("Queen B"), true, List.of()));
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(blindTest.points()).containsExactly(new AttributionDePoints(LEA, 60, "Titre trouvé", true, 0));
	}

	@Test
	void redemanderLeVerdictCourantEstSansEffetNiPublication() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "");
		InstantaneBlindTest avant = blindTest.instantane();

		ResultatDeCommande resultat = arbitrer(LEA, PartieDuMorceau.TITRE, VerdictChamp.JUSTE);

		assertThat(resultat).isInstanceOfSatisfying(Accepte.class, accepte -> {
			assertThat(accepte.aRepublier()).isEmpty();
			assertThat(((AccuseArbitrage) accepte.accuse()).modifie()).isFalse();
		});
		assertThat(blindTest.instantane()).isEqualTo(avant);
	}

	@Test
	void accorderUnePartieTrouveeDepuisParUnAutreJoueurEstRefuseSansMutation() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		buzz(SAM);
		valider(SAM, "", "Beyoncé");
		InstantaneBlindTest avant = blindTest.instantane();

		refusAttendu(arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE), "ETAT_INCOMPATIBLE");

		assertThat(blindTest.instantane()).isEqualTo(avant);
		assertThat(blindTest.points()).extracting(AttributionDePoints::concurrentId).containsExactly(LEA, SAM);
	}

	@Test
	void unChampVideOuNonDemandeNeSAccordePas() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "");
		buzz(SAM);
		valider(SAM, "Halo", "Rihanna");
		InstantaneBlindTest avant = blindTest.instantane();

		refusAttendu(arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE), "ETAT_INCOMPATIBLE");
		refusAttendu(arbitrer(SAM, PartieDuMorceau.TITRE, VerdictChamp.JUSTE), "ETAT_INCOMPATIBLE");

		assertThat(blindTest.instantane()).isEqualTo(avant);
	}

	@Test
	void enPilotageAutomatiqueLeVerdictDeLaCorrectionEstDefinitif() {
		demarrerAutomatique();
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		InstantaneBlindTest avant = blindTest.instantane();

		refusAttendu(arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE), "ETAT_INCOMPATIBLE");

		assertThat(blindTest.instantane()).isEqualTo(avant);
	}

	@Test
	void unePropositionInconnueOuUnMorceauQuitteSontRefuses() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Beyoncé");
		UUID morceau1 = etape();
		assertThat(arbitrer(SAM, PartieDuMorceau.TITRE, VerdictChamp.FAUX)).isInstanceOfSatisfying(Refuse.class,
				refus -> assertThat(refus.statutHttp()).isEqualTo(404));

		blindTest.passerEtape(pilotage());

		refusAttendu(arbitrer(morceau1, LEA, PartieDuMorceau.TITRE, VerdictChamp.FAUX), "COMMANDE_PERIMEE");
		assertThat(blindTest.points()).containsExactly(
				new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 0));
	}

	/** Relecture de #297, point 1 : un Joueur déjà jugé ne reprend jamais la main, même débloqué par un arbitrage. */
	@Test
	void unJoueurDebloqueParUnArbitrageNeRebuzzePas() {
		demarrer();
		buzz(LEA);
		valider(LEA, "", "Beyoncé");
		buzz(SAM);
		valider(SAM, "Hallo", "");
		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.FAUX);
		arbitrer(SAM, PartieDuMorceau.TITRE, VerdictChamp.JUSTE);
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);

		refusAttendu(buzz(SAM), "BUZZ_NON_AUTORISE");

		assertThat(VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.joueur(SAM)))
				.asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP).containsEntry("peutBuzzer", false);
		horloge.avancer(DeroulementBlindTest.DUREE_SAISIE);
		assertThat(courant().propositions()).hasSize(2);
		assertThat(blindTest.points()).containsExactly(new AttributionDePoints(SAM, 60, "Titre trouvé", true, 0));
	}

	/** Un Joueur débloqué mais déjà jugé ne peut plus buzzer : il compte avec les bloqués pour la Révélation. */
	@Test
	void quandPlusPersonneNePeutBuzzerLeMorceauSeRevele() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Hallo", "Beyoncé");
		buzz(SAM);
		valider(SAM, "Hallo", "");
		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.FAUX);
		arbitrer(SAM, PartieDuMorceau.TITRE, VerdictChamp.JUSTE);
		buzz(NOE);

		valider(NOE, "", "Rihanna");

		assertThat(courant().bloques()).containsExactlyInAnyOrder(LEA, NOE);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
	}

	/** Relecture de #297, point 2 : la Proposition est jugée sur les parties que son formulaire demandait. */
	@Test
	void unePartieRouverteParUnArbitragePendantLaSaisieNEstPasJugee() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "");
		buzz(SAM);

		arbitrer(LEA, PartieDuMorceau.TITRE, VerdictChamp.FAUX);

		assertThat(VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.joueur(SAM)))
				.asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP)
				.containsEntry("champsDemandes", List.of("ARTISTE"));
		assertThat(valider(SAM, "", "Beyoncé")).isInstanceOfSatisfying(Accepte.class, accepte -> {
			AccuseProposition accuse = (AccuseProposition) accepte.accuse();
			assertThat(accuse.titre()).isEqualTo(VerdictChamp.NON_DEMANDE);
			assertThat(accuse.artiste()).isEqualTo(VerdictChamp.JUSTE);
		});
		assertThat(courant().bloques()).containsExactly(LEA);
		assertThat(courant().partiesDemandees(artistesDuMorceau())).containsExactly(PartieDuMorceau.TITRE);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
	}

	/** Une partie trouvée par arbitrage pendant la saisie n'est plus jugée : elle n'a qu'un auteur. */
	@Test
	void unePartieAccordeePendantLaSaisieNEstPlusJugee() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		buzz(SAM);

		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE);

		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(courant().partiesTrouvees()).extracting(PartieTrouvee::joueurId).containsExactly(LEA, LEA);
	}

	@Test
	void lArbitrageResteOuvertPendantLaPause() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		blindTest.mettreEnPause(pilotage());

		assertThat(arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE)).isInstanceOf(Accepte.class);
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.REVELATION);
		assertThat(horloge.minuteursEnAttente()).isZero();
	}

	@Test
	void laRestaurationApresUnArbitrageRendLesMemesPoints() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Halo", "Queen B");
		arbitrer(LEA, PartieDuMorceau.ARTISTE, VerdictChamp.JUSTE);
		blindTest.passerEtape(pilotage());
		InstantaneBlindTest avant = blindTest.instantane();

		DeroulementBlindTest restaure = fabrique().restaurer(
				new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge, () -> finsSignalees++),
				REGLAGES, avant.etat(), avant.etatManche());

		assertThat(restaure.instantane()).isEqualTo(avant);
		assertThat(restaure.points()).isEqualTo(blindTest.points())
				.containsExactly(new AttributionDePoints(LEA, 100, "Titre et artiste trouvés", true, 0));
		assertThat(restaure.instantane().courant().arbitrage()).isNull();
	}

	// --- Fabrique ---

	@Test
	void laFabriqueDeclareLeModeEtSesReglagesCommuns() {
		FabriqueBlindTest fabrique = fabrique();

		assertThat(fabrique.mode()).isEqualTo(ModeDeJeu.BLIND_TEST);
		assertThat(fabrique.typeReglages()).isEqualTo(ReglagesBlindTest.class);
		assertThat(fabrique.reglagesCommuns(REGLAGES)).isEqualTo(new ReglagesDeManche(3, Duration.ofSeconds(30)));
	}

	@Test
	void laFabriqueRefuseUneSelectionQuiNeCorrespondPasAuxReglages() {
		FabriqueBlindTest fabrique = new FabriqueBlindTest(mancheId -> List.of(HALO), soireeId -> Set.of());
		ContexteDeManche contexte = new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge, () -> { });

		assertThatThrownBy(() -> fabrique.creer(contexte, REGLAGES)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> fabrique.restaurer(contexte, REGLAGES,
				new EtatBlindTestPersiste(SELECTION, null, List.of(), null), EtatManche.PRETE))
				.isInstanceOf(IllegalStateException.class);
	}

	// --- Format Équipe (ADR 0015, point 8, #346) ---

	private static final UUID CROUSTILLANTS = UUID.fromString("00000000-0000-0000-0000-0000000e0001");
	private static final Map<UUID, UUID> EQUIPES = Map.of(LEA, CROUSTILLANTS, SAM, CROUSTILLANTS);

	private ResultatDeCommande buzzEnEquipe(UUID joueurId) {
		return blindTest.recevoir(new BuzzerMorceau(joueurId, pseudo(joueurId), horloge.maintenant(), UUID.randomUUID(),
				etape(), EquipesDesJoueurs.coequipiers(EQUIPES, joueurId)));
	}

	@Test
	void uneMauvaiseReponseBloqueToutLEquipeJusquAuMorceauSuivant() {
		demarrer();
		buzzEnEquipe(LEA);
		valider(LEA, "Hello", "");

		// Sam, coéquipier de Léa, ne buzze plus ; Noé, d'une autre Équipe ou seul, le peut.
		refusAttendu(buzzEnEquipe(SAM), "BUZZ_NON_AUTORISE");
		Map<?, ?> vueSam = (Map<?, ?>) VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.joueur(SAM),
				EQUIPES);
		assertThat(vueSam.get("bloque")).isEqualTo(true);
		assertThat(vueSam.get("peutBuzzer")).isEqualTo(false);
		assertThat(courant().bloques()).as("seul Léa est jugée fausse, pour la Console").containsExactly(LEA);
		assertThat(buzzEnEquipe(NOE)).isInstanceOf(Accepte.class);
	}

	@Test
	void uneEquipeDejaJugeeNeReprendPasLaMainMemeSansErreur() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzzEnEquipe(LEA);
		// Léa trouve le titre et un artiste sur deux : elle n'est pas bloquée, mais son Équipe a déjà proposé.
		valider(LEA, "Get Lucky", "daft punk");
		assertThat(courant().phase()).isEqualTo(PhaseBlindTest.EXTRAIT);
		assertThat(courant().bloques()).isEmpty();

		refusAttendu(buzzEnEquipe(SAM), "BUZZ_NON_AUTORISE");
		Map<?, ?> vueSam = (Map<?, ?>) VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.joueur(SAM),
				EQUIPES);
		assertThat(vueSam.get("bloque")).isEqualTo(false);
		assertThat(vueSam.get("peutBuzzer")).isEqualTo(false);
		// Un Morceau compte au plus une bonne réponse par Équipe : Noé, seul, peut encore trouver Pharrell.
		assertThat(buzzEnEquipe(NOE)).isInstanceOf(Accepte.class);
	}

	@Test
	void enSoloLeBuzzDUnJoueurNeDependQueDeLui() {
		demarrer();
		buzz(LEA);
		valider(LEA, "Hello", "");

		// Sans Équipe, Sam joue pour son compte : le blocage de Léa ne le concerne pas.
		assertThat(buzz(SAM)).isInstanceOf(Accepte.class);
	}

	// --- Pseudo courant (#359) ---

	@Test
	void lesVuesAffichentLePseudoCourantDUnJoueurRenommeApresSonBuzz() {
		ouvrirFeaturing(GET_LUCKY, "Daft Punk", "Pharrell Williams");
		buzz(LEA);
		valider(LEA, "Get Lucky", "daft punk");
		buzz(SAM);
		// Léa et Sam changent de pseudo après leur Buzz, par exemple après un Avertissement (#31).
		Map<UUID, String> pseudos = Map.of(LEA, "Léonie", SAM, "Samuel", NOE, "Noé");

		Map<?, ?> console = (Map<?, ?>) VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.CONSOLE,
				Map.of(), pseudos);
		Map<?, ?> salle = (Map<?, ?>) VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.SALLE,
				Map.of(), pseudos);

		assertThat(((Map<?, ?>) salle.get("main")).get("pseudo")).isEqualTo("Samuel");
		assertThat(pseudosDe(salle.get("partiesTrouvees"))).containsExactly("Léonie", "Léonie");
		assertThat(pseudosDe(console.get("propositions"))).containsExactly("Léonie");
	}

	@Test
	void unJoueurQuiNEstPlusPresentGardeLePseudoDeSonBuzz() {
		demarrer();
		buzz(LEA);

		// Léa a été exclue : elle n'est plus parmi les pseudos courants, son pseudo enregistré reste affiché.
		Map<?, ?> salle = (Map<?, ?>) VuesBlindTest.projeter(MANCHE, blindTest.instantane(), Destination.SALLE,
				Map.of(), Map.of(SAM, "Sam", NOE, "Noé"));

		assertThat(((Map<?, ?>) salle.get("main")).get("pseudo")).isEqualTo("Léa");
	}

	@Test
	void lInstantaneGardeLaSelectionHorsDesReglages() {
		demarrer();

		assertThat(blindTest.instantane().etat().selection()).isEqualTo(SELECTION);
		assertThat(REGLAGES.toString()).doesNotContain("Halo", String.valueOf(HALO.idDeezer()));
	}

	// --- Outils ---

	private void demarrer() {
		blindTest.demarrer();
		ouvrir();
	}

	private void demarrerAutomatique() {
		blindTest = fabrique().creer(new ContexteDeManche(SOIREE, MANCHE, reglages(), horloge,
				() -> finsSignalees++, true), REGLAGES);
		demarrer();
	}

	private void ouvrir() {
		assertThat(blindTest.ouvrirMorceau(etape(), LIEN)).isInstanceOf(Accepte.class);
	}

	private MorceauEnCours courant() {
		return blindTest.instantane().courant();
	}

	private UUID etape() {
		return courant().etapeId();
	}

	private ResultatDeCommande buzz(UUID joueurId) {
		return blindTest.recevoir(new BuzzerMorceau(joueurId, pseudo(joueurId), horloge.maintenant(),
				UUID.randomUUID(), etape()));
	}

	private ResultatDeCommande deposer(UUID joueurId, String titre, String artiste) {
		return deposer(joueurId, ++numeroBrouillon, titre, artiste);
	}

	private ResultatDeCommande deposer(UUID joueurId, long numero, String titre, String artiste) {
		return blindTest.recevoir(new DeposerBrouillon(joueurId, horloge.maintenant(), etape(), numero,
				new BrouillonProposition(titre, artiste)));
	}

	private ResultatDeCommande valider(UUID joueurId, String titre, String artiste) {
		return blindTest.recevoir(new ValiderProposition(joueurId, horloge.maintenant(), UUID.randomUUID(), etape(),
				new BrouillonProposition(titre, artiste)));
	}

	private ResultatDeCommande arbitrer(UUID joueurId, PartieDuMorceau partie, VerdictChamp verdict) {
		return arbitrer(etape(), joueurId, partie, verdict);
	}

	/** L'arbitrage d'un artiste vise l'artiste principal du Morceau affiché. */
	private ResultatDeCommande arbitrer(UUID etapeId, UUID joueurId, PartieDuMorceau partie, VerdictChamp verdict) {
		String artiste = partie == PartieDuMorceau.ARTISTE ? artistesDuMorceau().getFirst() : null;
		return arbitrerArtiste(etapeId, joueurId, partie, artiste, verdict);
	}

	private ResultatDeCommande arbitrerArtiste(UUID etapeId, UUID joueurId, PartieDuMorceau partie, String artiste,
			VerdictChamp verdict) {
		return blindTest.commander(new ArbitrerProposition(pilotage().acteur(), horloge.maintenant(), UUID.randomUUID(),
				etapeId, DeroulementBlindTest.propositionId(etapeId, joueurId), partie, artiste, verdict));
	}

	/** Artistes du Morceau affiché, l'artiste principal en premier. */
	private List<String> artistesDuMorceau() {
		InstantaneBlindTest instantane = blindTest.instantane();
		return instantane.etat().selection().get(instantane.courant().numero() - 1).artistes();
	}

	private static List<Object> pseudosDe(Object lignes) {
		return ((List<?>) lignes).stream().<Object>map(ligne -> ((Map<?, ?>) ligne).get("pseudo")).toList();
	}

	private static String pseudo(UUID joueurId) {
		if (LEA.equals(joueurId)) {
			return "Léa";
		}
		return SAM.equals(joueurId) ? "Sam" : "Noé";
	}

	private static void refusAttendu(ResultatDeCommande resultat, String code) {
		assertThat(resultat).isInstanceOfSatisfying(Refuse.class, refus -> {
			assertThat(refus.statutHttp()).isEqualTo(409);
			assertThat(refus.code()).isEqualTo(code);
		});
	}

	/** Pour le contrat commun : le service fournit le lien du premier Morceau juste après le démarrage. */
	private static final class LienFourniAuDemarrage implements DeroulementDeManche {

		private final DeroulementBlindTest cible;

		LienFourniAuDemarrage(DeroulementBlindTest cible) {
			this.cible = cible;
		}

		@Override
		public void demarrer() {
			cible.demarrer();
			cible.ouvrirMorceau(cible.extraitAPreparer().orElseThrow().etapeId(), LIEN);
		}

		@Override
		public ResultatDeCommande recevoir(ActionJoueur action) {
			return cible.recevoir(action);
		}

		@Override
		public ResultatDeCommande commander(CommandeDeManche commande) {
			return cible.commander(commande);
		}

		@Override
		public ResultatDeCommande mettreEnPause(CommandePilotage commande) {
			return cible.mettreEnPause(commande);
		}

		@Override
		public ResultatDeCommande reprendre(CommandePilotage commande) {
			return cible.reprendre(commande);
		}

		@Override
		public ResultatDeCommande passerEtape(CommandePilotage commande) {
			return cible.passerEtape(commande);
		}

		@Override
		public ResultatDeCommande terminer(CommandePilotage commande) {
			return cible.terminer(commande);
		}

		@Override
		public boolean viseEtape(UUID etapeId) {
			return cible.viseEtape(etapeId);
		}

		@Override
		public Object instantane() {
			return cible.instantane();
		}

		@Override
		public boolean estTerminee() {
			return cible.estTerminee();
		}

		@Override
		public List<AttributionDePoints> points() {
			return cible.points();
		}

	}

}
