package fr.croustyquizz.assistant;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import fr.croustyquizz.animateur.AnimateurConnecte;
import fr.croustyquizz.manche.Refuse;

/** Gestion des Clés d'Assistant depuis la Console, en session Animateur. */
@RestController
@ConditionalOnBooleanProperty(ConfigurationAssistant.ACTIF)
public class ClesDAssistantControleur {
	public static final String ROUTE = "/api/assistant/cles";

	private final ClesDAssistant cles;

	ClesDAssistantControleur(ClesDAssistant cles) {
		this.cles = cles;
	}

	@GetMapping(ROUTE)
	ResponseEntity<Liste> lister(AnimateurConnecte animateur) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Liste(cles.lister(animateur.lieuId())));
	}

	@PostMapping(ROUTE)
	ResponseEntity<ClesDAssistant.CleGeneree> generer(AnimateurConnecte animateur, @RequestBody Saisie saisie) {
		var generee = cles.generer(animateur.lieuId(), animateur.animateurId(), saisie.nomRequis());
		return ResponseEntity.created(URI.create(ROUTE + "/" + generee.fiche().id()))
				.cacheControl(CacheControl.noStore()).body(generee);
	}

	@DeleteMapping(ROUTE + "/{cleId}")
	ResponseEntity<Void> revoquer(AnimateurConnecte animateur, @PathVariable UUID cleId) {
		cles.revoquer(animateur.lieuId(), cleId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	record Liste(List<ClesDAssistant.FicheCle> cles) { }

	record Saisie(String nom) {
		String nomRequis() {
			if (nom == null) {
				throw new Refuse(400, "REQUETE_INVALIDE", "Le nom de la Clé est obligatoire.").exception();
			}
			return nom;
		}
	}
}
