package fr.croustyquizz.assistant;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

import fr.croustyquizz.blindtest.Morceau;
import fr.croustyquizz.blindtest.ServiceSelection;
import fr.croustyquizz.manche.ModeDeJeu;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.RefusDeCommande;
import fr.croustyquizz.soiree.Format;
import fr.croustyquizz.soiree.Pilotage;
import fr.croustyquizz.soiree.PreparationDuLieu;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Outils MCP de l'Assistant (docs/assistant.md, ADR 0016) : chacun agit pour le Lieu de la Clé, délègue au service de
 * la Console et rend du JSON. Aucun outil ne modifie ni ne supprime ce qui existe. Un refus devient un résultat en
 * erreur, « CODE : détail ».
 */
@Component
@ConditionalOnBooleanProperty(ConfigurationAssistant.ACTIF)
public class OutilsAssistant {
	private static final String SOIREE = "Identifiant (UUID) d'une Soirée du Lieu, rendu par lister_soirees ou creer_soiree.";
	private static final String MANCHE = "Identifiant (UUID) d'une Manche de Blind test, rendu par ajouter_manche ou consulter_soiree.";
	private static final String SANS_IDEMPOTENCE = " Après une erreur de réseau, relis les Soirées avant de réessayer : "
			+ "un nouvel appel recrée l'élément.";

	private final PreparationDuLieu preparation;
	private final ServiceSelection selections;
	private final JsonMapper json;

	OutilsAssistant(PreparationDuLieu preparation, ServiceSelection selections, JsonMapper json) {
		this.preparation = preparation;
		this.selections = selections;
		this.json = json;
	}

	@McpTool(name = "lister_soirees", description = "Liste les Soirées du Lieu, de la plus récente à la plus ancienne, "
			+ "avec leur identifiant, leur titre, leur état (PREPARATION, OUVERTE, EN_COURS, TERMINEE), leur Format et leur Pilotage.")
	public CallToolResult listerSoirees(McpTransportContext contexte) {
		return repondre(() -> preparation.soirees(portee(contexte).lieuId()));
	}

	@McpTool(name = "consulter_soiree", description = "Consulte une Soirée du Lieu et son programme : ses Manches dans "
			+ "l'ordre de jeu, avec leurs réglages et, pour un Blind test composé, ses Morceaux.")
	public CallToolResult consulterSoiree(McpTransportContext contexte,
			@McpToolParam(description = SOIREE) String soireeId) {
		return repondre(() -> {
			UUID soiree = uuid(soireeId);
			var consultee = preparation.consulter(portee(contexte).lieuId(), soiree, manche -> avecSelection(soiree, manche));
			var reponse = new LinkedHashMap<String, Object>();
			reponse.put("soiree", consultee.soiree());
			reponse.put("manches", consultee.manches());
			return reponse;
		});
	}

	@McpTool(name = "creer_soiree", description = "Crée une Soirée du Lieu, en Préparation, dans la Salle par défaut. "
			+ "Format : SOLO (chaque Joueur pour soi, par défaut) ou EQUIPE. Pilotage : MANUEL (l'Animateur lance chaque "
			+ "Manche, par défaut), AUTOMATIQUE ou LIBRE_SERVICE." + SANS_IDEMPOTENCE)
	public CallToolResult creerSoiree(McpTransportContext contexte,
			@McpToolParam(description = "Titre de la Soirée, 150 caractères au plus.") String titre,
			@McpToolParam(description = "SOLO ou EQUIPE ; SOLO par défaut.", required = false) String format,
			@McpToolParam(description = "MANUEL, AUTOMATIQUE ou LIBRE_SERVICE ; MANUEL par défaut.", required = false)
			String pilotage) {
		return repondre(() -> preparation.creer(portee(contexte).lieuId(), texte(titre),
				valeur(Format.class, format, Format.SOLO), valeur(Pilotage.class, pilotage, Pilotage.MANUEL)));
	}

	@McpTool(name = "ajouter_manche", description = "Ajoute une Manche à la fin du programme d'une Soirée en "
			+ "Préparation ou Ouverte. Modes : BLIND_TEST, KARAOKE, FREESTYLE ; QUIZ est refusé (ETAT_INCOMPATIBLE) tant "
			+ "que son déroulement n'est pas livré. Réglages : KARAOKE, facultatifs, {\"limitePassagesEnAttente\": 1 à 20} ; "
			+ "BLIND_TEST, facultatifs, {\"source\": {\"type\": \"SELECTION\"}} pour composer Morceau par Morceau ou "
			+ "{\"nombreMorceaux\": 1 à 50, \"source\": {\"type\": \"PLAYLIST\" ou \"GENRE\", \"idDeezer\": n}} ; FREESTYLE, "
			+ "obligatoires, {\"theme\": SOIREE|VILLE|SPORT, \"schemaDeRimes\": AABB|ABAB|AAAA, \"difficulte\": "
			+ "TOUS|PREMIER|DERNIER|AUCUN, \"nombreMesures\": 8|16|32, \"mesuresParCouplet\": 2|4|8 (facultatif), "
			+ "\"instrumentaleIds\": [UUID]}. Les Instrumentales viennent de l'Écran de salle et ne se voient que dans la "
			+ "Console : sans leurs identifiants, demande à l'Animateur d'ajouter le Freestyle depuis sa Console."
			+ SANS_IDEMPOTENCE)
	public CallToolResult ajouterManche(McpTransportContext contexte,
			@McpToolParam(description = SOIREE) String soireeId,
			@McpToolParam(description = "BLIND_TEST, KARAOKE ou FREESTYLE.") String mode,
			@McpToolParam(description = "Réglages du Mode de jeu ; obligatoires pour le Freestyle.", required = false)
			Map<String, Object> reglages) {
		return repondre(() -> {
			String modeChoisi = texte(mode);
			if (ModeDeJeu.QUIZ.name().equals(modeChoisi) && reglages != null) {
				throw new Refuse(409, "ETAT_INCOMPATIBLE", "Ce Mode de jeu n'est pas encore disponible.").exception();
			}
			var demande = new LinkedHashMap<String, Object>();
			demande.put("mode", modeChoisi);
			if (reglages != null) {
				demande.put("reglages", reglages);
			}
			return preparation.ajouterManche(portee(contexte).lieuId(), uuid(soireeId), json.valueToTree(demande));
		});
	}

	@McpTool(name = "chercher_morceaux", description = "Cherche dans le catalogue Deezer, pour un Blind test composé "
			+ "(réglages {\"source\": {\"type\": \"SELECTION\"}}), au plus 20 Morceaux qui ont un extrait. Chaque Morceau "
			+ "a un idDeezer à passer à ajouter_morceaux.")
	public CallToolResult chercherMorceaux(McpTransportContext contexte,
			@McpToolParam(description = SOIREE) String soireeId,
			@McpToolParam(description = MANCHE) String mancheId,
			@McpToolParam(description = "Titre, artiste ou les deux, 120 caractères au plus.") String recherche) {
		return repondre(() -> {
			UUID soiree = soireeDuLieu(contexte, soireeId);
			return Map.of("morceaux", selections.rechercher(soiree, uuid(mancheId), texte(recherche)));
		});
	}

	@McpTool(name = "ajouter_morceaux", description = "Ajoute des Morceaux à la fin de la Sélection d'un Blind test "
			+ "composé, dans l'ordre donné ; un Morceau déjà présent est ignoré. Rend la Sélection complète.")
	public CallToolResult ajouterMorceaux(McpTransportContext contexte,
			@McpToolParam(description = SOIREE) String soireeId,
			@McpToolParam(description = MANCHE) String mancheId,
			@McpToolParam(description = "idDeezer des Morceaux rendus par chercher_morceaux.") List<Long> idsDeezer) {
		return repondre(() -> {
			UUID soiree = soireeDuLieu(contexte, soireeId);
			UUID manche = uuid(mancheId);
			if (idsDeezer == null || idsDeezer.isEmpty() || idsDeezer.stream().anyMatch(Objects::isNull)) {
				throw invalide("Donne au moins un idDeezer.");
			}
			var actuelle = selections.selection(soiree, manche);
			var ids = new LinkedHashSet<Long>(actuelle.morceaux().stream().map(Morceau::idDeezer).toList());
			ids.addAll(idsDeezer);
			return Map.of("morceaux", selections.composer(soiree, manche, actuelle.version(), List.copyOf(ids)).morceaux());
		});
	}

	@McpTool(name = "consulter_classement", description = "Consulte le Classement général d'une Soirée Terminée du Lieu.")
	public CallToolResult consulterClassement(McpTransportContext contexte,
			@McpToolParam(description = SOIREE) String soireeId) {
		return repondre(() -> preparation.classement(portee(contexte).lieuId(), uuid(soireeId)));
	}

	/** Une Manche de Blind test composé porte ses Morceaux ; les autres restent telles quelles. */
	private JsonNode avecSelection(UUID soireeId, JsonNode manche) {
		boolean composee = "BLIND_TEST".equals(manche.path("mode").asString(""))
				&& "SELECTION".equals(manche.path("reglages").path("source").path("type").asString(""));
		if (!composee) {
			return manche;
		}
		var morceaux = selections.selection(soireeId, uuid(manche.path("id").asString())).morceaux();
		ObjectNode avec = (ObjectNode) manche.deepCopy();
		avec.set("morceaux", json.valueToTree(morceaux));
		return avec;
	}

	private UUID soireeDuLieu(McpTransportContext contexte, String soireeId) {
		UUID soiree = uuid(soireeId);
		preparation.verifierDuLieu(portee(contexte).lieuId(), soiree);
		return soiree;
	}

	private CallToolResult repondre(Supplier<Object> outil) {
		try {
			return CallToolResult.builder().addTextContent(json.writeValueAsString(outil.get())).isError(false).build();
		} catch (RefusDeCommande refus) {
			return CallToolResult.builder().addTextContent(refus.refus().code() + " : " + refus.refus().detail())
					.isError(true).build();
		}
	}

	private static PorteeAssistant portee(McpTransportContext contexte) {
		// La chaîne de sécurité de /mcp refuse toute requête sans Clé valide avant d'atteindre un outil.
		return Objects.requireNonNull((PorteeAssistant) contexte.get(ConfigurationServeurMcp.PORTEE),
				"Outil MCP appelé sans Clé d'Assistant");
	}

	private static UUID uuid(String valeur) {
		try {
			return UUID.fromString(texte(valeur));
		} catch (IllegalArgumentException mauvaisFormat) {
			throw invalide("Un identifiant doit être un UUID rendu par un autre outil.", mauvaisFormat);
		}
	}

	private static String texte(String valeur) {
		if (valeur == null) {
			throw invalide("Un paramètre obligatoire manque.");
		}
		return valeur;
	}

	private static <E extends Enum<E>> E valeur(Class<E> type, String saisie, E parDefaut) {
		if (saisie == null) {
			return parDefaut;
		}
		try {
			return Enum.valueOf(type, saisie);
		} catch (IllegalArgumentException inconnue) {
			throw invalide("Valeur inconnue : " + saisie + ".", inconnue);
		}
	}

	private static RefusDeCommande invalide(String detail) {
		return new Refuse(400, "REQUETE_INVALIDE", detail).exception();
	}

	private static RefusDeCommande invalide(String detail, IllegalArgumentException cause) {
		return new Refuse(400, "REQUETE_INVALIDE", detail).exception(cause);
	}
}
