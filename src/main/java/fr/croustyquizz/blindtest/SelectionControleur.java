package fr.croustyquizz.blindtest;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Sélection composée par l'Animateur depuis le catalogue (ADR 0009, point 1, #295) : routes privées à la Console. */
@RestController
@RequestMapping("/api/soirees/{soireeId}/manches/{mancheId}")
public class SelectionControleur {

	private static final long ID_DEEZER_MAX = 9_007_199_254_740_991L;
	private static final int RECHERCHE_BRUTE_MAX = 120;
	private final ServiceSelection service;

	public SelectionControleur(ServiceSelection service) {
		this.service = service;
	}

	@GetMapping("/catalogue")
	public ResponseEntity<ResultatsCatalogueMusical> rechercherMorceaux(@PathVariable UUID soireeId,
			@PathVariable UUID mancheId, @RequestParam String recherche, @RequestParam UUID rechercheId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		if (recherche.isEmpty() || recherche.codePointCount(0, recherche.length()) > RECHERCHE_BRUTE_MAX) {
			throw invalide("Tape au moins une lettre ou un chiffre, en 120 caractères au plus.");
		}
		var morceaux = service.rechercher(soireeId, mancheId, recherche).stream().map(MorceauDuCatalogue::de).toList();
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(new ResultatsCatalogueMusical(rechercheId, morceaux));
	}

	@PutMapping("/selection")
	public ResponseEntity<SelectionComposee> composerSelection(@PathVariable UUID soireeId, @PathVariable UUID mancheId,
			@RequestBody SelectionDemandee corps, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		long version = entier(corps.version());
		if (version < 0) {
			throw invalide("Indique la version de la Sélection relue.");
		}
		List<Long> ids = identifiants(corps.idsDeezer())
				.orElseThrow(() -> invalide("Indique au plus 50 identifiants Deezer distincts."));
		return selection(service.composer(soireeId, mancheId, version, ids));
	}

	/**
	 * Les identifiants sont lus dans le JSON avant toute conversion : un nombre décimal ou une chaîne n'est pas un
	 * identifiant Deezer, et ne doit pas devenir l'entier voisin.
	 */
	private static Optional<List<Long>> identifiants(JsonNode tableau) {
		if (tableau == null || !tableau.isArray() || tableau.size() > ReglagesBlindTest.NOMBRE_MAX_MORCEAUX) {
			return Optional.empty();
		}
		List<Long> ids = new ArrayList<>();
		for (JsonNode element : tableau) {
			long id = entier(element);
			if (id < 0) {
				return Optional.empty();
			}
			ids.add(id);
		}
		return new HashSet<>(ids).size() == ids.size() ? Optional.of(ids) : Optional.empty();
	}

	/** Entier JSON de 0 à 2^53 - 1, ou -1. */
	private static long entier(JsonNode valeur) {
		if (valeur == null || !valeur.isIntegralNumber() || !valeur.canConvertToLong()) {
			return -1;
		}
		long entier = valeur.longValue();
		return entier >= 0 && entier <= ID_DEEZER_MAX ? entier : -1;
	}

	@GetMapping("/selection")
	public ResponseEntity<SelectionComposee> consulterSelection(@PathVariable UUID soireeId, @PathVariable UUID mancheId,
			Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		return selection(service.selection(soireeId, mancheId));
	}

	private static ResponseEntity<SelectionComposee> selection(ServiceSelection.SelectionVersionnee selection) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SelectionComposee(selection.version(),
				selection.morceaux().stream().map(MorceauDuCatalogue::de).toList()));
	}

	private static RuntimeException invalide(String detail) {
		return new Refuse(400, "REQUETE_INVALIDE", detail).exception();
	}

	/** Corps SelectionDemandee du contrat. */
	public record SelectionDemandee(JsonNode version, JsonNode idsDeezer) {
		@JsonAnySetter
		public void refuserChampInconnu(String nom, Object valeur) {
			throw new IllegalArgumentException("Champ non prévu dans une Sélection.");
		}
	}

	/** Morceau montré à l'Animateur seul : jamais dans une vue ni un événement. */
	public record MorceauDuCatalogue(long idDeezer, String titre, String artiste, URI pochette) {
		static MorceauDuCatalogue de(Morceau morceau) {
			return new MorceauDuCatalogue(morceau.idDeezer(), morceau.titre(), morceau.artiste(), morceau.pochette());
		}
	}

	public record ResultatsCatalogueMusical(UUID rechercheId, List<MorceauDuCatalogue> morceaux) {
	}

	public record SelectionComposee(long version, List<MorceauDuCatalogue> morceaux) {
	}

}
