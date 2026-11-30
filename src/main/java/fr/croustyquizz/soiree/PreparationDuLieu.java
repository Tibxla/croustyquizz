package fr.croustyquizz.soiree;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.VerrousSoiree;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Préparation des Soirées d'un Lieu pour son Assistant (ADR 0016) : le Lieu remplace la session, sans Acteur. Chaque
 * méthode délègue aux services de la Console et rend les mêmes projections que ses routes HTTP, en JSON. Une Soirée
 * d'un autre Lieu est introuvable, comme une Soirée qui n'existe pas.
 */
@Service
public class PreparationDuLieu {

	private final ServiceSoiree service;
	private final EcheancesDeSoiree echeances;
	private final ServiceProgramme programme;
	private final DepotDeSoirees depot;
	private final FournisseurCommunSoiree commun;
	private final VerrousSoiree verrous;
	private final JsonMapper json;

	PreparationDuLieu(ServiceSoiree service, EcheancesDeSoiree echeances, ServiceProgramme programme,
			DepotDeSoirees depot, FournisseurCommunSoiree commun, VerrousSoiree verrous, JsonMapper json) {
		this.service = service;
		this.echeances = echeances;
		this.programme = programme;
		this.depot = depot;
		this.commun = commun;
		this.verrous = verrous;
		this.json = json;
	}

	/** Comme listerSoirees : de la plus récente à la plus ancienne. */
	public JsonNode soirees(UUID lieuId) {
		return json.valueToTree(Map.of("soirees", service.duLieu(lieuId).stream().map(DescriptionSoiree::de).toList()));
	}

	/** Une Soirée en Préparation, dans la Salle par défaut, sans heure de fin. Un titre refusé l'est comme par HTTP. */
	public JsonNode creer(UUID lieuId, String titre, Format format, Pilotage pilotage) {
		try {
			return json.valueToTree(DescriptionSoiree.de(echeances.creer(titre, format, pilotage, lieuId, null, null, null)));
		} catch (TitreInvalide erreur) {
			throw new Refuse(422, "DONNEES_INVALIDES", erreur.getMessage() + ".").exception(erreur);
		}
	}

	/**
	 * La Soirée comme consulterSoiree, et son programme dans l'ordre de jeu. Tout se lit sous le verrou de la Soirée,
	 * {@code completer} compris (la Sélection d'un Blind test) : une composition ou un retrait de la Console ne passe
	 * jamais entre deux lectures.
	 */
	public SoireeEtProgramme consulter(UUID lieuId, UUID soireeId, UnaryOperator<JsonNode> completer) {
		verifierDuLieu(lieuId, soireeId);
		return verrous.executer(soireeId, () -> {
			JsonNode soiree = json.valueToTree(DescriptionSoiree.de(service.consulter(soireeId)));
			List<JsonNode> manches = programme.programme(soireeId).stream()
					.map(manche -> completer.apply(json.valueToTree(manche))).toList();
			return new SoireeEtProgramme(soiree, manches);
		});
	}

	/** Demande au format de ajouterManche : {@code { mode, reglages }}, ou {@code { mode }} pour les réglages par défaut. */
	public JsonNode ajouterManche(UUID lieuId, UUID soireeId, JsonNode demande) {
		return json.valueToTree(programme.ajouterPourLeLieu(lieuId, soireeId, DemandeDeManche.lire(demande)));
	}

	/** Classement général d'une Soirée Terminée, comme consulterClassement. */
	public JsonNode classement(UUID lieuId, UUID soireeId) {
		verifierDuLieu(lieuId, soireeId);
		if (service.consulter(soireeId).getEtat() != EtatSoiree.TERMINEE) {
			throw new Refuse(409, "ETAT_INCOMPATIBLE",
					"Le Classement général se consulte une fois la Soirée terminée.").exception();
		}
		var lignes = verrous.executer(soireeId, () -> commun.classement(soireeId));
		var classement = new LinkedHashMap<String, Object>();
		classement.put("soireeId", soireeId);
		classement.put("classement", lignes);
		return json.valueToTree(classement);
	}

	@Transactional(readOnly = true)
	public void verifierDuLieu(UUID lieuId, UUID soireeId) {
		if (!depot.existsByIdAndLieuId(soireeId, lieuId)) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Cette Soirée n’existe pas dans ce Lieu.").exception();
		}
	}

	/** La Soirée et ses Manches ; l'Assistant y ajoute la Sélection de chaque Blind test composé. */
	public record SoireeEtProgramme(JsonNode soiree, List<JsonNode> manches) { }
}
