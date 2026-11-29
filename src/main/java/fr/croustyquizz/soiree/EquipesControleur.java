package fr.croustyquizz.soiree;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;

/** Routes creerEquipe et choisirEquipe du contrat (#342) : le Joueur choisit son Équipe depuis sa Manette. */
@RestController
class EquipesControleur {

	private final ServiceDesEquipes service;

	EquipesControleur(ServiceDesEquipes service) {
		this.service = service;
	}

	@PostMapping("/api/soirees/{soireeId}/equipes")
	ResponseEntity<ProjectionEquipe> creer(@PathVariable UUID soireeId, @RequestBody CreationEquipe creation,
			Acteur acteur) {
		var resultat = service.creer(acteur, soireeId, creation.nom());
		return ResponseEntity.status(resultat.creee() ? HttpStatus.CREATED : HttpStatus.OK)
				.cacheControl(CacheControl.noStore()).body(ProjectionEquipe.de(resultat.equipe()));
	}

	@PutMapping("/api/soirees/{soireeId}/equipe")
	ResponseEntity<Void> choisir(@PathVariable UUID soireeId, @RequestBody ChoixEquipe choix, Acteur acteur) {
		if (choix.equipeId() == null) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Choisis une Équipe.").exception();
		}
		service.choisir(acteur, soireeId, choix.equipeId());
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	record CreationEquipe(String nom) { }

	record ChoixEquipe(UUID equipeId) { }

	/** Équipe publique du contrat ({@code Equipe}). */
	record ProjectionEquipe(UUID id, String nom) {
		static ProjectionEquipe de(Equipe equipe) {
			return new ProjectionEquipe(equipe.getId(), equipe.getNom());
		}
	}

}
