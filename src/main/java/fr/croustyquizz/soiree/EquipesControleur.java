package fr.croustyquizz.soiree;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.EnvoiDeCommande;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.ReponsesDeCommande;
import fr.croustyquizz.tempsreel.AccesAuxVues;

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

	@PostMapping("/api/soirees/{soireeId}/equipes/preparees")
	ResponseEntity<?> preparer(@PathVariable UUID soireeId, @RequestBody CreationEquipe creation, Acteur acteur,
			@RequestHeader(name = "Idempotency-Key", required = false) String cle) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		UUID envoiId;
		try {
			envoiId = UUID.fromString(String.valueOf(cle));
		} catch (IllegalArgumentException invalide) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Fournis une Idempotency-Key.").exception(invalide);
		}
		String route = "/api/soirees/" + soireeId + "/equipes/preparees";
		var envoi = new EnvoiDeCommande(acteur, route, envoiId, Map.of("nom", String.valueOf(creation.nom())));
		return ReponsesDeCommande.http(service.preparer(envoi, creation.nom()), route);
	}

	@PutMapping("/api/soirees/{soireeId}/equipes/{equipeId}")
	ResponseEntity<ProjectionEquipe> renommer(@PathVariable UUID soireeId, @PathVariable UUID equipeId,
			@RequestBody CreationEquipe renommage, Acteur acteur) {
		Equipe equipe = service.renommer(acteur, soireeId, equipeId, renommage.nom());
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ProjectionEquipe.de(equipe));
	}

	@DeleteMapping("/api/soirees/{soireeId}/equipes/{equipeId}")
	ResponseEntity<Void> supprimer(@PathVariable UUID soireeId, @PathVariable UUID equipeId, Acteur acteur) {
		service.supprimer(acteur, soireeId, equipeId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@PutMapping("/api/soirees/{soireeId}/creation-equipes")
	ResponseEntity<Void> reglerCreation(@PathVariable UUID soireeId, @RequestBody ReglageCreation reglage,
			Acteur acteur) {
		if (reglage.creationEquipes() == null) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Choisis qui crée les Équipes.").exception();
		}
		service.reglerCreation(acteur, soireeId, reglage.creationEquipes());
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	record ReglageCreation(CreationEquipes creationEquipes) { }

	record CreationEquipe(String nom) { }

	record ChoixEquipe(UUID equipeId) { }

	/** Équipe publique du contrat ({@code Equipe}). */
	record ProjectionEquipe(UUID id, String nom) {
		static ProjectionEquipe de(Equipe equipe) {
			return new ProjectionEquipe(equipe.getId(), equipe.getNom());
		}
	}

}
