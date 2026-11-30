package fr.croustyquizz.soiree;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.ReponsesDeCommande;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import fr.croustyquizz.tempsreel.GesteLibreService;
import fr.croustyquizz.tempsreel.VueSynchronisee;
import tools.jackson.databind.JsonNode;

/** Ajout, retrait et réordonnancement des Manches du programme. */
@RestController
@RequestMapping("/api/soirees/{soireeId}")
class ProgrammeSoireeControleur {
	private static final Pattern FORMAT_UUID = Pattern.compile(
			"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);
	private final ServiceProgramme service;

	ProgrammeSoireeControleur(ServiceProgramme service) {
		this.service = service;
	}

	@PostMapping("/manches")
	@GesteLibreService
	ResponseEntity<?> ajouter(@PathVariable UUID soireeId, @RequestBody JsonNode demande, Acteur acteur,
			@RequestHeader(value = "Idempotency-Key", required = false) UUID envoiId) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		service.verifierAccesAjout(acteur);
		if (acteur.type() == Acteur.Type.JOUEUR && (!DemandeDeManche.parDefaut(demande) || envoiId == null)) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Indique seulement le Mode de jeu et une clé d’envoi.").exception();
		}
		var ajout = DemandeDeManche.lire(demande);
		String route = "/api/soirees/" + soireeId + "/manches";
		var envoi = envoiId == null ? null : new EnvoiDeCommande(acteur, route, envoiId, demande);
		return ReponsesDeCommande.http(service.ajouter(acteur, ajout.mode(), ajout.reglages(), envoi), route);
	}

	@DeleteMapping("/manches/{mancheId}")
	ResponseEntity<Void> retirer(@PathVariable UUID soireeId, @PathVariable UUID mancheId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		service.retirer(soireeId, mancheId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@PutMapping("/ordre-des-manches")
	ResponseEntity<VueSynchronisee> ordonner(@PathVariable UUID soireeId, @RequestBody JsonNode demande, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		JsonNode ids = demande.path("mancheIds");
		if (!demande.isObject() || demande.size() != 1 || !ids.isArray() || ids.isEmpty()) {
			throw ordreInvalide();
		}
		var ordre = new LinkedHashSet<UUID>();
		for (JsonNode valeur : ids) {
			String texte = valeur.asString("");
			if (!FORMAT_UUID.matcher(texte).matches() || !ordre.add(UUID.fromString(texte))) {
				throw ordreInvalide();
			}
		}
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.ordonner(soireeId, List.copyOf(ordre)));
	}

	private static RuntimeException ordreInvalide() {
		return new Refuse(400, "REQUETE_INVALIDE", "Indique une liste d’identifiants de Manches distincts.").exception();
	}
}
