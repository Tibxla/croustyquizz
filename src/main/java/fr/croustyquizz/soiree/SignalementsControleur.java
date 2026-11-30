package fr.croustyquizz.soiree;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Routes signalerJoueur, classerSignalements, avertirJoueur et changerPseudo du contrat (#31). */
@RestController
class SignalementsControleur {

	private final ServiceDesSignalements service;

	SignalementsControleur(ServiceDesSignalements service) {
		this.service = service;
	}

	@PutMapping("/api/soirees/{soireeId}/signalements/{joueurId}")
	ResponseEntity<Void> signaler(@PathVariable UUID soireeId, @PathVariable UUID joueurId,
			@RequestBody(required = false) SignalementSaisi saisie, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.JOUEUR);
		String motif = saisie == null ? null : saisie.motif();
		if (motif != null && motif.isEmpty()) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Le motif ne peut pas être vide.").exception();
		}
		service.signaler(soireeId, acteur.identifiant(), joueurId, motif);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@DeleteMapping("/api/soirees/{soireeId}/signalements/{joueurId}")
	ResponseEntity<Void> classer(@PathVariable UUID soireeId, @PathVariable UUID joueurId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		if (acteur.type() != Acteur.Type.ANIMATEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Seul l’Animateur de la Soirée peut classer un Signalement.").exception();
		}
		service.classerSansSuite(soireeId, joueurId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@PutMapping("/api/soirees/{soireeId}/avertissements/{joueurId}")
	ResponseEntity<Void> avertir(@PathVariable UUID soireeId, @PathVariable UUID joueurId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		if (acteur.type() != Acteur.Type.ANIMATEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Seul l’Animateur de la Soirée peut avertir un Joueur.").exception();
		}
		service.avertir(soireeId, joueurId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@PutMapping("/api/soirees/{soireeId}/pseudo")
	ResponseEntity<Map<String, Object>> changerPseudo(@PathVariable UUID soireeId,
			@RequestBody(required = false) ChangementPseudo saisie, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.JOUEUR);
		if (saisie == null || saisie.pseudo() == null) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Choisis un nouveau pseudo.").exception();
		}
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.body(service.changerPseudo(soireeId, acteur.identifiant(), saisie.pseudo()));
	}

	record SignalementSaisi(String motif) {
		@JsonAnySetter
		public void refuserChampInconnu(String nom, Object valeur) {
			throw new IllegalArgumentException("Champ non prévu dans un Signalement.");
		}
	}

	record ChangementPseudo(String pseudo) {
		@JsonAnySetter
		public void refuserChampInconnu(String nom, Object valeur) {
			throw new IllegalArgumentException("Champ non prévu dans un changement de pseudo.");
		}
	}

}
