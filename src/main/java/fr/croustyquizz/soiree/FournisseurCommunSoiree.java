package fr.croustyquizz.soiree;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.manche.AttributionDePoints;
import fr.croustyquizz.manche.DepotDeManches;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.EtatManche;
import fr.croustyquizz.manche.ManchePersistante;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.photos.PhotosEnMemoire;
import fr.croustyquizz.tempsreel.ConnexionsDesManettes;
import fr.croustyquizz.tempsreel.FournisseurPartieCommune;
import tools.jackson.databind.json.JsonMapper;

/**
 * Partie commune des vues tirée de la Soirée enregistrée : la Soirée, ses
 * Joueurs non exclus, sa Manche active et, pour la Console, son programme.
 * Le Classement général vient des Points acquis des Manches. La dernière Réponse
 * et le résultat personnel viennent de {@link ResultatsDeSoiree}.
 * <p>
 * Une Soirée absente de la base est confiée à l'autre fournisseur du profil,
 * s'il y en a un : la démonstration du prototype en dev et recette (#80).
 * Celle-ci est {@code @Fallback} : ce fournisseur l'emporte sans être {@code @Primary},
 * ce qui laisse une configuration de test imposer le sien.
 */
@Component
class FournisseurCommunSoiree implements FournisseurPartieCommune {

	private final DepotDeSoirees depotDeSoirees;
	private final DepotDeJoueurs depotDeJoueurs;
	private final DepotDeManches depotDeManches;
	private final JsonMapper json;
	private final ClassementDeSoiree calculDuClassement;
	private final ResultatsDeSoiree resultats;
	private final PhotosEnMemoire photos;
	private final ConnexionsDesManettes connexions;
	private final DepotDEquipes depotDEquipes;
	private final ObjectProvider<FournisseurPartieCommune> fournisseurs;

	FournisseurCommunSoiree(DepotDeSoirees depotDeSoirees, DepotDeJoueurs depotDeJoueurs,
			DepotDeManches depotDeManches, JsonMapper json, ClassementDeSoiree calculDuClassement,
			ResultatsDeSoiree resultats,
			ObjectProvider<FournisseurPartieCommune> fournisseurs, PhotosEnMemoire photos,
			ConnexionsDesManettes connexions, DepotDEquipes depotDEquipes) {
		this.depotDEquipes = depotDEquipes;
		this.depotDeSoirees = depotDeSoirees;
		this.depotDeJoueurs = depotDeJoueurs;
		this.depotDeManches = depotDeManches;
		this.json = json;
		this.calculDuClassement = calculDuClassement;
		this.resultats = resultats;
		this.photos = photos;
		this.connexions = connexions;
		this.fournisseurs = fournisseurs;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<String, Object> fournir(UUID soireeId, Destination destination) {
		return fournir(soireeId, Set.of(destination)).parties().get(destination);
	}

	@Override
	@Transactional(readOnly = true)
	public VuesCommunes fournir(UUID soireeId, Set<Destination> destinations) {
		if (destinations.isEmpty()) {
			return new VuesCommunes(Map.of(), null);
		}
		Soiree soiree = depotDeSoirees.findById(soireeId).orElse(null);
		if (soiree == null) {
			return autre().fournir(soireeId, destinations);
		}
		List<ManchePersistante> programme = depotDeManches.deLaSoiree(soireeId);
		List<Joueur> joueurs = presents(soireeId);
		ManchePersistante active = programme.stream()
				.filter(manche -> manche.getEtat() == EtatManche.EN_COURS || manche.getEtat() == EtatManche.EN_PAUSE)
				.findFirst().orElse(null);
		Map<String, Object> vue = new LinkedHashMap<>();
		vue.put("soiree", ProjectionSoiree.de(soiree));
		vue.put("mancheActive", active == null ? null : ProjectionManche.de(active, json));
		vue.put("modeEnCours", active == null ? null : active.getMode());
		boolean enEquipe = soiree.getFormat() == Format.EQUIPE;
		vue.put("joueurs", joueurs.stream()
				// Hors ligne une fois fermée la dernière connexion STOMP de sa Manette (#8).
				.map(joueur -> joueurPublic(joueur, enEquipe))
				.toList());
		if (enEquipe) {
			// Équipes de la Soirée et Équipe de chaque Joueur, en Format Équipe seulement (#342, ADR 0015).
			vue.put("equipes", depotDEquipes.findBySoireeIdOrderByCreeeLeAscIdAsc(soireeId).stream()
					.map(EquipesControleur.ProjectionEquipe::de).toList());
		}
		vue.put("classement", classement(soiree, programme, joueurs));
		vue.put("dernierBuzz", soiree.getDernierBuzz());
		if (soiree.getPilotage() == Pilotage.LIBRE_SERVICE && soiree.accepteLesArrivees()) {
			var libreService = new LinkedHashMap<String, Object>();
			libreService.put("prochaineMancheId", programme.stream().filter(manche -> manche.getEtat() == EtatManche.PRETE)
					.map(ManchePersistante::getMancheId).findFirst().orElse(null));
			libreService.put("peutAjouterManche", ProgrammeLibreService.peutAjouterManche(programme));
			vue.put("libreService", libreService);
		}
		Map<Destination, Map<String, Object>> parties = new LinkedHashMap<>();
		for (Destination destination : destinations) {
			parties.put(destination, completer(soiree, destination, vue, programme, active != null));
		}
		return new VuesCommunes(parties, soiree.getTermineeLe());
	}

	private Map<String, Object> completer(Soiree soiree, Destination destination, Map<String, Object> commun,
			List<ManchePersistante> programme, boolean mancheActive) {
		UUID soireeId = soiree.getId();
		Map<String, Object> vue = new LinkedHashMap<>(commun);
		vue.put("photos", photos.projection(soireeId, destination, soiree.accepteLesArrivees(), mancheActive));
		if (destination.type() != Destination.Type.JOUEUR) {
			vue.remove("libreService");
		}
		if (destination.type() == Destination.Type.CONSOLE) {
			vue.put("programme", programme.stream().map(manche -> ProjectionManche.de(manche, json)).toList());
			if (ProgrammeLibreService.estEnCours(soiree)) {
				vue.put("manchesRetirables", programme.stream().filter(ProgrammeLibreService::estAjoutDeJoueurEnAttente)
						.map(ManchePersistante::getMancheId).toList());
			}
		}
		if (destination.type() == Destination.Type.JOUEUR) {
			vue.put("joueurId", destination.joueurId());
			// L'éligibilité d'un retardataire à la Manche en cours relève de #10.
			vue.put("eligiblePourMancheActive", mancheActive);
			vue.put("derniereReponse", resultats.derniereReponse(soireeId, destination.joueurId()).orElse(null));
			vue.put("resultatPersonnel", resultats.resultatPersonnel(soireeId, destination.joueurId()).orElse(null));
			vue.put("averti", soiree.accepteLesArrivees() && depotDeJoueurs.findById(destination.joueurId())
					.filter(joueur -> soireeId.equals(joueur.getSoireeId()) && !joueur.isExclu())
					.map(Joueur::isAverti).orElse(false));
		}
		return vue;
	}

	/** JoueurPublic du contrat ; equipeId, nul tant qu'aucune Équipe n'est choisie, n'existe qu'en Format Équipe. */
	private Map<String, Object> joueurPublic(Joueur joueur, boolean enEquipe) {
		Map<String, Object> projection = new LinkedHashMap<>();
		projection.put("id", joueur.getId());
		projection.put("pseudo", joueur.getPseudo());
		projection.put("connecte", connexions.estConnecte(joueur.getId()));
		if (enEquipe) {
			projection.put("equipeId", joueur.getEquipeId());
		}
		return projection;
	}

	/** Lecture ponctuelle de la même projection, sous le verrou de la Soirée. */
	@Transactional(readOnly = true)
	public List<ClassementDeSoiree.LigneClassement> classement(UUID soireeId) {
		Soiree soiree = depotDeSoirees.findById(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
		return classement(soiree, depotDeManches.deLaSoiree(soireeId), presents(soireeId));
	}

	private List<ClassementDeSoiree.LigneClassement> classement(Soiree soiree, List<ManchePersistante> programme,
			List<Joueur> joueurs) {
		var points = programme.stream().filter(manche -> manche.getMode().compteAuClassementGeneral())
				.flatMap(manche -> manche.getPoints().stream()).toList();
		if (soiree.getFormat() == Format.EQUIPE) {
			return classementParEquipe(soiree.getId(), points);
		}
		var noms = joueurs.stream().collect(Collectors.toMap(Joueur::getId, Joueur::getPseudo));
		return calculDuClassement.calculer(noms, points);
	}

	/**
	 * Format Équipe (#344, ADR 0015) : les Équipes sont les Concurrents. Les Modes de jeu attribuent leurs Points au
	 * Joueur ; chacun va à l'Équipe dont le Joueur est membre, figée au lancement. Tous les Joueurs comptent, exclus
	 * compris : une Équipe garde les Points d'un membre exclu. Un Point sans Équipe n'existe pas, un Joueur sans
	 * Équipe ne pouvant pas jouer ; il serait ignoré.
	 */
	private List<ClassementDeSoiree.LigneClassement> classementParEquipe(UUID soireeId, List<AttributionDePoints> points) {
		Map<UUID, String> equipes = depotDEquipes.findBySoireeIdOrderByCreeeLeAscIdAsc(soireeId).stream()
				.collect(Collectors.toMap(Equipe::getId, Equipe::getNom));
		Map<UUID, UUID> equipeDuJoueur = new HashMap<>();
		for (Joueur joueur : depotDeJoueurs.findBySoireeIdOrderByArriveLeAsc(soireeId)) {
			if (joueur.getEquipeId() != null) {
				equipeDuJoueur.put(joueur.getId(), joueur.getEquipeId());
			}
		}
		List<AttributionDePoints> parEquipe = points.stream()
				.filter(attribution -> equipes.containsKey(equipeDuJoueur.get(attribution.concurrentId())))
				.map(attribution -> new AttributionDePoints(equipeDuJoueur.get(attribution.concurrentId()),
						attribution.valeur(), attribution.motif(), attribution.bonneReponse(), attribution.tempsMs()))
				.toList();
		return calculDuClassement.calculer(equipes, parEquipe);
	}

	@Override
	@Transactional(readOnly = true)
	public List<UUID> joueurs(UUID soireeId) {
		if (!depotDeSoirees.existsById(soireeId)) {
			return autre().joueurs(soireeId);
		}
		return presents(soireeId).stream().map(Joueur::getId).toList();
	}

	private List<Joueur> presents(UUID soireeId) {
		return depotDeJoueurs.findBySoireeIdOrderByArriveLeAsc(soireeId).stream()
				.filter(joueur -> !joueur.isExclu())
				.toList();
	}

	private FournisseurPartieCommune autre() {
		return fournisseurs.orderedStream().filter(fournisseur -> !(fournisseur instanceof FournisseurCommunSoiree)).findFirst()
				.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Soirée introuvable.").exception());
	}

}
