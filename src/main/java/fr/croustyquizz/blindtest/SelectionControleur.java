package fr.croustyquizz.blindtest;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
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
		List<Long> ids = corps.idsDeezer();
		if (ids == null || ids.size() > ReglagesBlindTest.NOMBRE_MAX_MORCEAUX || new HashSet<>(ids).size() != ids.size()
				|| ids.stream().anyMatch(id -> id == null || id < 0 || id > ID_DEEZER_MAX)) {
			throw invalide("Indique au plus 50 identifiants Deezer distincts.");
		}
		return selection(service.composer(soireeId, mancheId, ids));
	}

	@GetMapping("/selection")
	public ResponseEntity<SelectionComposee> consulterSelection(@PathVariable UUID soireeId, @PathVariable UUID mancheId,
			Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		return selection(service.selection(soireeId, mancheId));
	}

	private static ResponseEntity<SelectionComposee> selection(List<Morceau> morceaux) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(new SelectionComposee(morceaux.stream().map(MorceauDuCatalogue::de).toList()));
	}

	private static RuntimeException invalide(String detail) {
		return new Refuse(400, "REQUETE_INVALIDE", detail).exception();
	}

	/** Corps SelectionDemandee du contrat. */
	public record SelectionDemandee(List<Long> idsDeezer) {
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

	public record SelectionComposee(List<MorceauDuCatalogue> morceaux) {
	}

}
