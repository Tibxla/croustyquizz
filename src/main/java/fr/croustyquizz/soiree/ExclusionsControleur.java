package fr.croustyquizz.soiree;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/** Route exclureJoueur du contrat (#11) : l'Exclusion reste à l'Animateur, même face à une Délégation. */
@RestController
class ExclusionsControleur {

	private final ServiceDesExclusions service;

	ExclusionsControleur(ServiceDesExclusions service) {
		this.service = service;
	}

	@PutMapping("/api/soirees/{soireeId}/exclusions/{joueurId}")
	ResponseEntity<Void> exclure(@PathVariable UUID soireeId, @PathVariable UUID joueurId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		if (acteur.type() != Acteur.Type.ANIMATEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Seul l’Animateur de la Soirée peut exclure un Joueur.").exception();
		}
		service.exclure(soireeId, joueurId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

}
