package fr.croustyquizz.soiree;

import java.net.URI;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import fr.croustyquizz.animateur.AnimateurConnecte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.manche.ReponsesDeCommande;
import fr.croustyquizz.tempsreel.AccesAuxVues;
import tools.jackson.databind.JsonNode;

/**
 * Routes de Soirée du contrat docs/api/openapi.yaml : listerSoirees, creerSoiree,
 * consulterSoiree, ouvrirSoiree, creerAccesEcran, consulterQrCodeSoiree et
 * rejoindreSoiree. Toutes passent par
 * {@link ServiceSoiree} et répondent en {@code Cache-Control: no-store}.
 * <p>
 * L'en-tête Idempotency-Key de l'ouverture est accepté sans être
 * stocké : rouvrir une Soirée déjà ouverte la rend inchangée.
 */
@RestController
class SoireeControleur {
	private static final Pattern DATE_HEURE = Pattern.compile(
			"\\d{4}-\\d{2}-\\d{2}[Tt]\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,9})?(?:[Zz]|[+-]\\d{2}:\\d{2})");

	private final ServiceSoiree service;
	private final ServiceDesAcces acces;
	private final EcheancesDeSoiree echeances;
	private final ServiceDesEquipes equipes;

	SoireeControleur(ServiceSoiree service, ServiceDesAcces acces, EcheancesDeSoiree echeances,
			ServiceDesEquipes equipes) {
		this.equipes = equipes;
		this.service = service;
		this.acces = acces;
		this.echeances = echeances;
	}

	/** Le Lieu vient de la session : une Soirée d'un autre Lieu ou sans Lieu n'y figure jamais. */
	@GetMapping("/api/soirees")
	ResponseEntity<ListeSoirees> lister(AnimateurConnecte animateur) {
		return ok(new ListeSoirees(service.duLieu(animateur.lieuId()).stream().map(DescriptionSoiree::de).toList()));
	}

	@PostMapping("/api/soirees")
	ResponseEntity<DescriptionSoiree> creer(AnimateurConnecte animateur, @RequestBody DemandeDeCreation demande) {
		// Un champ requis absent viole le schéma (400) ; un titre vide après nettoyage est refusé par la Soirée (422).
		if (demande.titre() == null || demande.format() == null || demande.pilotage() == null) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Le titre, le Format et le Pilotage sont obligatoires.").exception();
		}
		Instant heureFin = demande.heureFin() == null || demande.heureFin().isNull() ? null : lireHeureFin(demande.heureFin());
		Soiree soiree = echeances.creer(demande.titre(), demande.format(), demande.pilotage(), animateur.lieuId(),
				demande.salleId(), heureFin);
		// En Format Équipe, l'Animateur peut se réserver la création des Équipes dès la création (#343).
		if (demande.creationEquipes() == CreationEquipes.ANIMATEUR && demande.format() == Format.EQUIPE) {
			equipes.reglerALaCreation(soiree.getId(), CreationEquipes.ANIMATEUR);
			soiree = service.consulter(soiree.getId());
		}
		return ResponseEntity.created(URI.create("/api/soirees/" + soiree.getId()))
				.cacheControl(CacheControl.noStore())
				.body(DescriptionSoiree.de(soiree));
	}

	@GetMapping("/api/soirees/{soireeId}")
	ResponseEntity<DescriptionSoiree> consulter(@PathVariable UUID soireeId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		return ok(DescriptionSoiree.de(service.consulter(soireeId)));
	}

	@PutMapping("/api/soirees/{soireeId}/heure-fin")
	ResponseEntity<?> modifierHeureDeFin(@PathVariable UUID soireeId, Acteur acteur,
			@RequestHeader("Idempotency-Key") UUID envoiId, @Valid @RequestBody ModificationHeureDeFin demande) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		String route = "/api/soirees/" + soireeId + "/heure-fin";
		return ReponsesDeCommande.http(echeances.modifier(acteur, route, envoiId, lireHeureFin(demande.heureFin())), route);
	}

	@PostMapping("/api/soirees/{soireeId}/ouverture")
	ResponseEntity<DescriptionSoiree> ouvrir(@PathVariable UUID soireeId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		return ok(DescriptionSoiree.de(service.ouvrir(soireeId)));
	}

	@PostMapping("/api/soirees/rejoindre")
	ResponseEntity<ProjectionAccesJoueur> rejoindre(@RequestBody DemandeArrivee demande,
			@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String autorisation) {
		// Le jeton que la Manette garde pour cette Soirée ne rejoint jamais seul : il refuse seulement un Joueur exclu.
		ArriveeDeJoueur arrivee = service.rejoindre(demande.codeAcces(), demande.pseudo(),
				ResolveurDActeurSoiree.extraireSecret(autorisation));
		UUID soireeId = arrivee.soiree().getId();
		return ResponseEntity.created(URI.create("/api/soirees/" + soireeId + "/etat/manette"))
				.cacheControl(CacheControl.noStore())
				.body(ProjectionAccesJoueur.de(arrivee));
	}

	@PostMapping("/api/soirees/{soireeId}/acces-ecran")
	ResponseEntity<ProjectionAccesEcran> ouvrirEcran(@PathVariable UUID soireeId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, Acteur.Type.ANIMATEUR);
		OuvertureEcran ouverture = acces.ouvrirEcran(soireeId);
		return ok(new ProjectionAccesEcran(soireeId, ouverture.cle(), ouverture.acces().getExpireLe()));
	}

	/**
	 * QR code qui mène à la page d'arrivée de la Manette avec le code d'accès dans le fragment : le
	 * code n'est pas un secret, et un fragment n'est jamais envoyé au serveur. L'adresse reprend le
	 * schéma et l'hôte publics transmis par le relais HTTPS ({@code server.forward-headers-strategy})
	 * ainsi que le chemin de contexte de l'application. Le talon reçoit la même adresse sans le fragment.
	 * Accessible à l'Écran de salle de cette Soirée et à l'Animateur du Lieu ; un Joueur reçoit 403.
	 */
	@GetMapping("/api/soirees/{soireeId}/qrcode")
	ResponseEntity<String> qrCode(@PathVariable UUID soireeId, Acteur acteur) {
		AccesAuxVues.verifier(acteur, soireeId, null);
		if (acteur.type() == Acteur.Type.JOUEUR) {
			throw new Refuse(403, "ACCES_REFUSE", "Le QR code est réservé à l’Écran de salle et à l’Animateur.").exception();
		}
		Soiree soiree = service.consulter(soireeId);
		if (!soiree.accepteLesArrivees()) {
			throw new Refuse(409, "SOIREE_NON_OUVERTE", "La Soirée n'est pas ouverte aux Joueurs.").exception();
		}
		var pageArrivee = ServletUriComponentsBuilder.fromCurrentContextPath().path("/rejoindre.html");
		String adresseManette = pageArrivee.toUriString();
		String cibleQrCode = pageArrivee.fragment("code=" + soiree.getCodeAcces()).toUriString();
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.header("Adresse-Manette", adresseManette)
				.contentType(MediaType.valueOf("image/svg+xml"))
				.body(QrCodeSvg.de(cibleQrCode));
	}

	private static <T> ResponseEntity<T> ok(T corps) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corps);
	}

	private static Instant lireHeureFin(JsonNode valeur) {
		var refus = new Refuse(400, "REQUETE_INVALIDE", "Indique une date et une heure de fin avec son décalage UTC.");
		if (!valeur.isString() || !DATE_HEURE.matcher(valeur.asString()).matches()) {
			throw refus.exception();
		}
		try {
			return Instant.parse(valeur.asString());
		} catch (DateTimeParseException erreur) {
			throw refus.exception(erreur);
		}
	}

	/** Réponse de listerSoirees ({@code ListeSoirees} dans schemas.yaml). */
	record ListeSoirees(List<DescriptionSoiree> soirees) {
	}

	/** Corps de creerSoiree ({@code CreationSoiree} dans schemas.yaml). */
	record DemandeDeCreation(String titre, Format format, Pilotage pilotage, UUID salleId, JsonNode heureFin,
			CreationEquipes creationEquipes) {
	}

	record ModificationHeureDeFin(@NotNull JsonNode heureFin) {
		@JsonAnySetter
		public void refuserChampInconnu(String nom, Object valeur) {
			throw new IllegalArgumentException("Champ non prévu dans la modification de l’Heure de fin.");
		}
	}

	/** Réponse de creerAccesEcran ({@code AccesEcran} dans schemas.yaml). */
	record ProjectionAccesEcran(UUID soireeId, String cleEcran, Instant expireLe) {

		/** La clé ne doit jamais finir dans un journal. */
		@Override
		public String toString() {
			return "ProjectionAccesEcran[soireeId=" + soireeId + ", cleEcran=***, expireLe=" + expireLe + "]";
		}

	}

	/** Corps de rejoindreSoiree ({@code Rejoindre} dans schemas.yaml). */
	record DemandeArrivee(String codeAcces, String pseudo) {
	}

}
