package fr.croustyquizz.tempsreel;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.ModeDeJeu;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.core.type.TypeReference;

/** Assemble les blocs sous le verrou ; un mode sans fournisseur laisse un bloc nul. */
@Component
public final class AssembleurDeVues implements CaptureVueRepli {
	private static final Logger JOURNAL = LoggerFactory.getLogger(AssembleurDeVues.class);
	private final FournisseurPartieCommune commun;
	private final VerrousSoiree verrous;
	private final JsonMapper json;
	private final List<FournisseurDeChampCommun> champsCommuns;
	private final Function<UUID, MusiqueDAttente> lireMusiqueDAttente;
	private final Map<ModeDeJeu, FournisseurDeBloc> blocs = new EnumMap<>(ModeDeJeu.class);

	@Autowired
	AssembleurDeVues(FournisseurPartieCommune commun, List<FournisseurDeBloc> fournisseurs,
			ObjectProvider<FournisseurDeChampCommun> champs, VerrousSoiree verrous, JsonMapper json,
			DepotMusiqueDAttente musique) {
		this(commun, fournisseurs, champs.orderedStream().toList(), verrous, json, musique::lire);
	}

	public AssembleurDeVues(FournisseurPartieCommune commun, List<FournisseurDeBloc> fournisseurs,
			VerrousSoiree verrous, JsonMapper json) {
		this(commun, fournisseurs, List.of(), verrous, json, soireeId -> MusiqueDAttente.PAR_DEFAUT);
	}

	public AssembleurDeVues(FournisseurPartieCommune commun, List<FournisseurDeBloc> fournisseurs,
			ObjectProvider<FournisseurDeChampCommun> champs, VerrousSoiree verrous, JsonMapper json) {
		this(commun, fournisseurs, champs.orderedStream().toList(), verrous, json, soireeId -> MusiqueDAttente.PAR_DEFAUT);
	}

	private AssembleurDeVues(FournisseurPartieCommune commun, List<FournisseurDeBloc> fournisseurs,
			List<FournisseurDeChampCommun> champs, VerrousSoiree verrous, JsonMapper json,
			Function<UUID, MusiqueDAttente> lireMusiqueDAttente) {
		this.commun = commun; this.verrous = verrous; this.json = json;
		this.lireMusiqueDAttente = lireMusiqueDAttente;
		champsCommuns = champs;
		Set<String> noms = new HashSet<>();
		for (var fournisseur : champsCommuns) {
			if (!noms.add(fournisseur.champ())) {
				throw new IllegalArgumentException("Deux fournisseurs pour le champ " + fournisseur.champ() + ".");
			}
		}
		for (var fournisseur : fournisseurs) {
			if (blocs.put(fournisseur.mode(), fournisseur) != null) {
				throw new IllegalArgumentException("Deux fournisseurs pour le même mode.");
			}
		}
	}
	public VueComposee assembler(UUID soireeId, Destination destination, String type) {
		return assembler(soireeId, Set.of(destination), type).get(destination);
	}
	Map<Destination, VueComposee> assembler(UUID soireeId, Set<Destination> destinations, String type) {
		return verrous.executer(soireeId, () -> {
			var communes = commun.fournir(soireeId, destinations);
			boolean avecMusique = destinations.contains(Destination.SALLE) || destinations.contains(Destination.CONSOLE)
					|| communes.parties().values().stream().anyMatch(partie -> partie.containsKey("libreService"));
			MusiqueDAttente musique = avecMusique ? lireMusiqueDAttente.apply(soireeId) : null;
			Map<ModeDeJeu, Function<Destination, Object>> projections = new EnumMap<>(ModeDeJeu.class);
			Map<FournisseurDeChampCommun, FournisseurDeChampCommun.ChampPrepare> champs = new IdentityHashMap<>();
			Map<Destination, VueComposee> vues = new LinkedHashMap<>();
			for (var destination : destinations) {
				vues.put(destination, composer(soireeId, destination, type, communes.parties().get(destination),
						projections, champs, musique, communes.soireeTermineeLe()));
			}
			return vues;
		});
	}
	private VueComposee composer(UUID soireeId, Destination destination, String type, Map<String, Object> partie,
			Map<ModeDeJeu, Function<Destination, Object>> projections,
			Map<FournisseurDeChampCommun, FournisseurDeChampCommun.ChampPrepare> champs, MusiqueDAttente musique,
			Instant soireeTermineeLe) {
		var partieCommune = Collections.unmodifiableMap(partie);
		Map<String, Object> vue = new LinkedHashMap<>(partieCommune);
		if (destination.equals(Destination.SALLE) || destination.equals(Destination.CONSOLE)) {
			vue.put("musiqueAttente", musique);
		} else if (vue.get("libreService") instanceof Map<?, ?> libreService) {
			Map<String, Object> pilotage = new LinkedHashMap<>();
			pilotage.put("prochaineMancheId", libreService.get("prochaineMancheId"));
			pilotage.put("peutAjouterManche", libreService.get("peutAjouterManche"));
			pilotage.put("musiqueAttente", musique.etat());
			vue.put("libreService", pilotage);
		}
		for (var fournisseur : champsCommuns) {
			if (!fournisseur.concerne(destination)) { continue; }
			var nom = fournisseur.champ();
			if (vue.containsKey(nom)) {
				throw new IllegalStateException("Champ déjà présent dans la partie commune : " + nom);
			}
			// Préparé une fois par assemblage, comme les projections des modes.
			var champ = champs.computeIfAbsent(fournisseur, f -> f.preparer(soireeId));
			vue.put(nom, champ.fournir(destination, partieCommune));
		}
		Object mode = vue.get("modeEnCours");
		ModeDeJeu actif = mode == null ? null : ModeDeJeu.valueOf(mode.toString());
		for (var valeur : ModeDeJeu.values()) {
			vue.put(cle(valeur), null);
		}
		if (actif != null) {
			var projection = projections.computeIfAbsent(actif, valeur -> preparer(soireeId, valeur));
			vue.put(cle(actif), projection.apply(destination));
		}
		// Détache aussi les structures imbriquées avant de quitter la transaction.
		Map<String, Object> copie = json.convertValue(vue, new TypeReference<Map<String, Object>>() { });
		return new VueComposee(type, copie, soireeTermineeLe);
	}
	private Function<Destination, Object> preparer(UUID soireeId, ModeDeJeu mode) {
		var fournisseur = blocs.get(mode);
		if (fournisseur == null) {
			JOURNAL.warn("Bloc absent pour le mode {} de la Soirée {}", mode, soireeId);
			return destination -> null;
		}
		return fournisseur.preparer(soireeId);
	}
	private static String cle(ModeDeJeu mode) {
		return switch (mode) { case QUIZ -> "quiz"; case BLIND_TEST -> "blindtest";
			case KARAOKE -> "karaoke"; case FREESTYLE -> "freestyle"; };
	}
	@Override
	public Evenement capturerSalle(UUID soireeId) { return assembler(soireeId, Destination.SALLE, "manche-demarree"); }
	@Override
	public Evenement capturerConsole(UUID soireeId) { return assembler(soireeId, Destination.CONSOLE, "manche-demarree"); }
	@Override
	public Evenement capturerJoueur(UUID soireeId, UUID joueurId) {
		return assembler(soireeId, Destination.joueur(joueurId), "manche-demarree");
	}
}
