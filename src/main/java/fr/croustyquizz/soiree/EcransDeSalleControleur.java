package fr.croustyquizz.soiree;

import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import fr.croustyquizz.animateur.AnimateurConnecte;
import fr.croustyquizz.manche.Refuse;

@RestController
class EcransDeSalleControleur {

	private final ServiceEcransDeSalle ecrans;
	private final ServiceDesAcces acces;

	EcransDeSalleControleur(ServiceEcransDeSalle ecrans, ServiceDesAcces acces) {
		this.ecrans = ecrans;
		this.acces = acces;
	}

	@GetMapping("/api/salles/ecrans")
	ResponseEntity<ListeEcrans> lister(AnimateurConnecte animateur) {
		return sansCache(new ListeEcrans(ecrans.duLieu(animateur.lieuId())));
	}

	@PostMapping("/api/salles/{salleId}/ecran/appairage")
	ResponseEntity<ServiceEcransDeSalle.Appairage> preparer(AnimateurConnecte animateur, @PathVariable UUID salleId) {
		return sansCache(ecrans.preparer(animateur.lieuId(), salleId));
	}

	@DeleteMapping("/api/salles/{salleId}/ecran")
	ResponseEntity<Void> revoquer(AnimateurConnecte animateur, @PathVariable UUID salleId) {
		ecrans.revoquer(animateur.lieuId(), salleId);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@PostMapping("/api/ecrans-de-salle/appairage")
	ResponseEntity<ServiceEcransDeSalle.Acces> appairer(@RequestBody DemandeAppairage demande) {
		if (demande.cle() == null) {
			throw new Refuse(400, "REQUETE_INVALIDE", "La clé d’appairage est obligatoire.").exception();
		}
		return sansCache(ecrans.appairer(demande.cle()));
	}

	@PutMapping("/api/ecrans-de-salle/suivi")
	ResponseEntity<ServiceEcransDeSalle.Suivi> suivre(@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false)
			String autorisation, @RequestBody EcranDeSalle.EtatLecteur lecteur) {
		String jeton = ResolveurDActeurSoiree.extraireSecret(autorisation);
		if (jeton == null) {
			throw ServiceEcransDeSalle.jetonInvalide().exception();
		}
		verifierLecteur(lecteur);
		return sansCache(ecrans.suivre(jeton, lecteur));
	}

	@GetMapping("/api/soirees/{soireeId}/suivi-ecrans")
	ResponseEntity<ListeEcransParCle> listerParCle(AnimateurConnecte animateur, @PathVariable UUID soireeId) {
		return sansCache(new ListeEcransParCle(acces.ecransParCle(animateur.lieuId(), soireeId)));
	}

	@PutMapping("/api/soirees/{soireeId}/suivi-ecrans")
	ResponseEntity<Void> signalerParCle(@PathVariable UUID soireeId,
			@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String autorisation,
			@RequestBody EcranDeSalle.EtatLecteur lecteur) {
		verifierLecteur(lecteur);
		acces.signalerEcran(soireeId, ResolveurDActeurSoiree.extraireSecret(autorisation), lecteur);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	private static void verifierLecteur(EcranDeSalle.EtatLecteur lecteur) {
		if (lecteur.sonAutorise() == null || lecteur.sourceMusique() == null) {
			throw new Refuse(400, "REQUETE_INVALIDE", "L’état du son et la source de musique sont obligatoires.").exception();
		}
		if (lecteur.instrumentalesDeclarees() != null && lecteur.instrumentalesDeclarees() < 0) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Le nombre d’Instrumentales doit être positif ou nul.").exception();
		}
	}

	private static <T> ResponseEntity<T> sansCache(T corps) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corps);
	}

	record ListeEcrans(List<ServiceEcransDeSalle.EtatEcran> ecrans) { }

	record ListeEcransParCle(List<ServiceDesAcces.EtatEcranParCle> ecrans) { }

	record DemandeAppairage(String cle) {
		@Override
		public String toString() {
			return "DemandeAppairage";
		}
	}
}
