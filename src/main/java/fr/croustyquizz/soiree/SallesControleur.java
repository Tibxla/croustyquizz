package fr.croustyquizz.soiree;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fr.croustyquizz.animateur.AnimateurConnecte;
import fr.croustyquizz.manche.Refuse;

@RestController
@RequestMapping("/api/salles")
class SallesControleur {

	private final ServiceSalles service;

	SallesControleur(ServiceSalles service) {
		this.service = service;
	}

	@GetMapping
	ResponseEntity<ListeSalles> lister(AnimateurConnecte animateur) {
		var salles = service.duLieu(animateur.lieuId()).stream().map(ProjectionSalle::de).toList();
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ListeSalles(salles));
	}

	@PostMapping
	ResponseEntity<ProjectionSalle> declarer(AnimateurConnecte animateur, @RequestBody SaisieDeSalle saisie) {
		Salle salle = service.declarer(animateur.lieuId(), saisie.nomRequis());
		return ResponseEntity.created(URI.create("/api/salles/" + salle.getId()))
				.cacheControl(CacheControl.noStore()).body(ProjectionSalle.de(salle));
	}

	@PatchMapping("/{salleId}")
	ResponseEntity<ProjectionSalle> renommer(AnimateurConnecte animateur, @PathVariable UUID salleId,
			@RequestBody SaisieDeSalle saisie) {
		Salle salle = service.renommer(animateur.lieuId(), salleId, saisie.nomRequis());
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ProjectionSalle.de(salle));
	}

	@DeleteMapping("/{salleId}")
	ResponseEntity<Void> retirer(AnimateurConnecte animateur, @PathVariable UUID salleId) {
		service.retirer(animateur.lieuId(), salleId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	record ListeSalles(List<ProjectionSalle> salles) { }

	record SaisieDeSalle(String nom) {
		String nomRequis() {
			if (nom == null) {
				throw new Refuse(400, "REQUETE_INVALIDE", "Le nom de la Salle est obligatoire.").exception();
			}
			return nom;
		}
	}
}
