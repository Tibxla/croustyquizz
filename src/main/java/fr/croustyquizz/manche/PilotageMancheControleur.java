package fr.croustyquizz.manche;

import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import fr.croustyquizz.tempsreel.GesteLibreService;

/** Adapte piloterManche au service du mode ; identité et accusé restent ceux du serveur. */
@RestController
public class PilotageMancheControleur {
	private final RegistreServicesDeManche services;
	private final EtatDeSoiree soirees;
	private final SocleDeManche socle;
	private final PouvoirsDelegues pouvoirs;

	/** Le contrôle des Délégations est facultatif dans les contextes partiels du socle. */
	public PilotageMancheControleur(RegistreServicesDeManche services, EtatDeSoiree soirees, SocleDeManche socle,
			ObjectProvider<PouvoirsDelegues> pouvoirs) {
		this.services = services;
		this.soirees = soirees;
		this.socle = socle;
		this.pouvoirs = pouvoirs.getIfAvailable(() -> PouvoirsDelegues.ANIMATEUR_SEUL);
	}
	@PostMapping("/api/soirees/{soireeId}/manches/{mancheId}/commandes")
	@GesteLibreService
	public ResponseEntity<?> piloter(@PathVariable UUID soireeId, @PathVariable UUID mancheId,
			@RequestHeader("Idempotency-Key") UUID envoiId, @Valid @RequestBody InterventionDeManche intervention, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, acteur.type() == Acteur.Type.JOUEUR ? null : Acteur.Type.ANIMATEUR);
		String route = "/api/soirees/" + soireeId + "/manches/" + mancheId + "/commandes";
		var envoi = new EnvoiDeCommande(acteur, route, envoiId, intervention);
		ResultatDeCommande resultat = socle.verrous().executer(soireeId, () -> {
			boolean delegue = verifierActeur(acteur, intervention.action());
			var service = services.pourManche(soireeId, mancheId);
			if (intervention.action() == InterventionDeManche.Action.PASSER_ETAPE) {
				verifierModeDuSaut(acteur, service.mode(), delegue);
			}
			if (soirees.estEnCours(soireeId)) {
				return service.piloter(mancheId, envoi, intervention);
			}
			return service.refuserPilotage(mancheId, envoi, new Refuse(409, "ETAT_INCOMPATIBLE", "La Soirée doit être en cours."));
		});
		return ReponsesDeCommande.http(resultat, route);
	}

	private boolean verifierActeur(Acteur acteur, InterventionDeManche.Action action) {
		if (acteur.type() == Acteur.Type.JOUEUR && !socle.pilotage().estLibreService(acteur.soireeId())) {
			pouvoirs.autoriser(acteur, Pouvoir.FILE_ATTENTE);
			if (action != InterventionDeManche.Action.PASSER_ETAPE) {
				throw horsDelegation();
			}
			return true;
		}
		AccesAuxVues.verifierPilotage(acteur, socle.pilotage(), true);
		return false;
	}

	private static void verifierModeDuSaut(Acteur acteur, ModeDeJeu mode, boolean delegue) {
		if (delegue && mode != ModeDeJeu.KARAOKE) {
			throw horsDelegation();
		}
		if (!mode.aDesPassages()) {
			AccesAuxVues.verifier(acteur, acteur.soireeId(), Acteur.Type.ANIMATEUR);
		}
	}

	private static RefusDeCommande horsDelegation() {
		return new Refuse(403, "ACCES_REFUSE", "Ta Délégation permet seulement de passer le Passage en cours du Karaoké.").exception();
	}
}
