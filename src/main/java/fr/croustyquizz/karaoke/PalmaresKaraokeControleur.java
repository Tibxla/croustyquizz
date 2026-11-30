package fr.croustyquizz.karaoke;

import fr.croustyquizz.animateur.ResolveurAnimateurConnecte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PalmaresKaraokeControleur {
    private final ServiceKaraoke service;

    PalmaresKaraokeControleur(ServiceKaraoke service) {
        this.service = service;
    }

    @GetMapping("/api/soirees/{soireeId}/palmares-karaoke")
    ResponseEntity<PalmaresKaraoke> consulter(@PathVariable UUID soireeId, Acteur acteur, HttpServletRequest requete) {
        AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
        // Le résolveur d’Acteur vérifie déjà le Lieu. Une session reste requise, même en recette.
        ResolveurAnimateurConnecte.resoudre(requete);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new PalmaresKaraoke(soireeId, service.palmaresKaraoke(soireeId)));
    }

    record PalmaresKaraoke(UUID soireeId, List<VuesKaraoke.LignePalmaresKaraoke> lignes) { }
}
