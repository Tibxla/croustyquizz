package fr.croustyquizz.soiree;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import fr.croustyquizz.animateur.AnimateurConnecte;
import fr.croustyquizz.animateur.ResolveurAnimateurConnecte;
import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.GesteLibreService;
import fr.croustyquizz.tempsreel.ResolveurDActeur;
import fr.croustyquizz.tempsreel.ResolveurDActeurDuProfil;

/**
 * Résout la portée de l'Animateur et les accès portés par un Bearer.
 * <p>
 * Sans Bearer, l'Animateur est reconnu à sa session, pour une Soirée de son Lieu.
 * Un Bearer est d'abord un jeton de reconnexion de Joueur ou une clé d'Écran ;
 * sinon il est confié au résolveur du profil (démonstration en dev et recette,
 * refus en production). Une identité de démonstration ne vise qu'une Soirée
 * fictive : sur une Soirée enregistrée, l'Animateur passe par sa session, le
 * Joueur par son jeton de reconnexion et l'Écran par sa clé. Un Joueur de
 * démonstration ne porte pas non plus l'UUID d'un vrai Joueur.
 * Au CONNECT, un secret opaque non reconnu reçoit des consignes de reprise.
 * Un Joueur exclu reçoit un motif propre à son Exclusion.
 */
@Component
class ResolveurDActeurSoiree implements ResolveurDActeur {

	private static final String PREFIXE = "Bearer ";
	private static final String AUTHENTIFICATION_REQUISE = "AUTHENTIFICATION_REQUISE";

	private static final String SOIREES = "/api/soirees/{soireeId}";
	private static final String POST_PASSAGE = "POST " + SOIREES + "/manches/{mancheId}/passages/{passageId}";
	private static final Set<String> ROUTES_ECRAN = Set.of(
			"GET " + SOIREES + "/etat/salle", "GET " + SOIREES + "/qrcode", "GET " + SOIREES + "/photos/{photoId}",
			"PUT " + SOIREES + "/musique-attente/disponibilite", "PUT " + SOIREES + "/manches/{mancheId}/lecteur",
			"PUT " + SOIREES + "/freestyle/instrumentales",
			POST_PASSAGE + "/lecture", POST_PASSAGE + "/fin-lecture",
			POST_PASSAGE + "/erreur-lecture", POST_PASSAGE + "/calage/position");

	private final ServiceDesAcces acces;
	private final ServiceEcransDeSalle ecrans;
	private final DepotDeSoirees soirees;
	private final DepotDeJoueurs joueurs;
	private final ResolveurDActeurDuProfil profil;

	ResolveurDActeurSoiree(ServiceDesAcces acces, DepotDeSoirees soirees, DepotDeJoueurs joueurs,
			ResolveurDActeurDuProfil profil, ServiceEcransDeSalle ecrans) {
		this.acces = acces;
		this.soirees = soirees;
		this.joueurs = joueurs;
		this.profil = profil;
		this.ecrans = ecrans;
	}

	@Override
	public Acteur resoudre(HttpServletRequest requete) {
		if (ResolveurAnimateurConnecte.porteUnBearer(requete)) {
			String secret = extraireSecret(requete.getHeader(HttpHeaders.AUTHORIZATION));
			if (estJetonEcranDeSalle(secret)) {
				return resoudreEcranInstalle(requete, secret);
			}
			return refuserSiAverti(requete, reconnaitre(secret).orElseGet(() -> {
				UUID soireeId = soireeDeLaRoute(requete);
				// Un geste de Libre-service garde son refus ACCES_REFUSE (README) ; toute autre route dit l'Exclusion.
				verifierExclusionDuPilotage(requete, secret, soireeId);
				refuserSiExclu(secret);
				return limiter(profil.resoudre(requete), soireeId);
			}));
		}
		var animateur = ResolveurAnimateurConnecte.resoudre(requete);
		UUID soireeId = soireeDeLaRoute(requete);
		if (soireeId == null) {
			throw soireeIntrouvable().exception();
		}
		return resoudre(animateur, soireeId);
	}

	@Override
	public Acteur resoudre(SimpMessageHeaderAccessor connexion) {
		String secret = extraireSecret(connexion.getFirstNativeHeader(HttpHeaders.AUTHORIZATION));
		return reconnaitre(secret).orElseGet(() -> {
			if (Secrets.aLaForme(secret)) {
				refuserSiExclu(secret);
				// Une clé d'Écran purgée et un jeton Joueur inconnu ont la même forme.
				throw new Refuse(401, AUTHENTIFICATION_REQUISE, "Accès invalide ou expiré. "
						+ "Rouvre l'Écran de salle depuis la préparation de la Soirée pour obtenir une nouvelle clé, "
						+ "ou rejoins la Soirée avec son code si tu utilises la Manette.").exception();
			}
			return limiter(profil.resoudre(connexion), null);
		});
	}

	private Acteur resoudreEcranInstalle(HttpServletRequest requete, String secret) {
		UUID soireeId = soireeDeLaRoute(requete);
		if (soireeId == null) {
			throw soireeIntrouvable().exception();
		}
		Acteur acteur = ecrans.acteur(secret, soireeId);
		String route = requete.getMethod() + " " + requete.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		if (!ROUTES_ECRAN.contains(route)) {
			throw new Refuse(403, "ACCES_REFUSE", "Cet accès ne permet pas cette opération.").exception();
		}
		return acteur;
	}

	@Override
	public Optional<Acteur> resoudreEcranDeSalle(SimpMessageHeaderAccessor connexion) {
		String secret = extraireSecret(connexion.getFirstNativeHeader(HttpHeaders.AUTHORIZATION));
		return estJetonEcranDeSalle(secret) ? Optional.of(ecrans.acteur(secret, null)) : Optional.empty();
	}

	@Override
	public boolean peutEncoreSuivre(Acteur ecran) {
		return ecrans.peutEncoreSuivre(ecran);
	}

	private static boolean estJetonEcranDeSalle(String secret) {
		return secret != null && secret.startsWith(ServiceEcransDeSalle.PREFIXE_JETON);
	}

	@Override
	public Acteur resoudre(AnimateurConnecte animateur, UUID soireeId) {
		if (!soirees.existsByIdAndLieuId(soireeId, animateur.lieuId())) {
			throw soireeIntrouvable().exception();
		}
		return new Acteur(Acteur.Type.ANIMATEUR, animateur.animateurId(), soireeId);
	}

	static String extraireSecret(String autorisation) {
		return autorisation != null && autorisation.regionMatches(true, 0, PREFIXE, 0, PREFIXE.length())
				? autorisation.substring(PREFIXE.length()) : null;
	}

	/**
	 * Le jeton d'un Joueur exclu reçoit son propre refus, en HTTP comme au CONNECT (#11) : la Manette le distingue
	 * d'un jeton inconnu, qu'elle oublierait, et garde le jeton pour refuser une nouvelle arrivée dans la Soirée.
	 */
	private void refuserSiExclu(String secret) {
		if (Secrets.aLaForme(secret)
				&& joueurs.findByEmpreinteJeton(Secrets.empreinte(secret)).filter(Joueur::isExclu).isPresent()) {
			throw new Refuse(403, "JOUEUR_EXCLU", JoueurExclu.MOTIF).exception();
		}
	}

	/**
	 * Un Joueur averti (#31) ne peut plus agir tant qu'il ne s'est pas renommé : toute mutation est refusée en 409,
	 * sauf le changement de pseudo. Les lectures restent permises pour que sa Manette affiche l'Avertissement.
	 * L'Avertissement cesse à la clôture de la Soirée : le Joueur peut alors s'inscrire comme Contact.
	 */
	private Acteur refuserSiAverti(HttpServletRequest requete, Acteur acteur) {
		boolean mutation = !Set.of("GET", "HEAD", "OPTIONS").contains(requete.getMethod());
		String route = requete.getMethod() + " " + requete.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		if (mutation && acteur.type() == Acteur.Type.JOUEUR && !"PUT /api/soirees/{soireeId}/pseudo".equals(route)
				&& soirees.findById(acteur.soireeId()).filter(Soiree::accepteLesArrivees).isPresent()
				&& joueurs.findById(acteur.identifiant()).filter(Joueur::isAverti).isPresent()) {
			throw new Refuse(409, "JOUEUR_AVERTI", "L'Animateur t'a demandé de changer de pseudo avant de continuer.")
					.exception();
		}
		return acteur;
	}

	private Optional<Acteur> reconnaitre(String secret) {
		return secret == null ? Optional.empty() : acces.reconnaitre(secret);
	}

	private void verifierExclusionDuPilotage(HttpServletRequest requete, String secret, UUID soireeId) {
		if (!(requete.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE) instanceof HandlerMethod methode)
				|| !methode.hasMethodAnnotation(GesteLibreService.class) || !Secrets.aLaForme(secret)) {
			return;
		}
		if (joueurs.findByEmpreinteJeton(Secrets.empreinte(secret))
				.filter(joueur -> joueur.isExclu() && joueur.getSoireeId().equals(soireeId)).isPresent()
				&& soirees.findById(soireeId).filter(soiree -> soiree.getPilotage() == Pilotage.LIBRE_SERVICE).isPresent()) {
			throw new Refuse(403, "ACCES_REFUSE", "Tu ne fais plus partie de cette Soirée.").exception();
		}
	}

	private static UUID soireeDeLaRoute(HttpServletRequest requete) {
		Map<?, ?> variables = (Map<?, ?>) requete.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		if (variables == null || !(variables.get("soireeId") instanceof String id)) {
			return null;
		}
		try {
			return UUID.fromString(id);
		} catch (IllegalArgumentException invalide) {
			throw soireeIntrouvable().exception(invalide);
		}
	}

	/**
	 * Réserve les identités de démonstration aux Soirées fictives. Le canal d'une
	 * Manette et sa dernière vue ne dépendent que de l'UUID du Joueur : un vrai
	 * Joueur est donc refusé même derrière une Soirée fictive.
	 */
	private Acteur limiter(Acteur acteur, UUID soireeDemandee) {
		if (acteur.type() == Acteur.Type.ANIMATEUR) {
			return verifierDemonstration(acteur, soireeDemandee);
		}
		if (soirees.existsById(acteur.soireeId())
				|| acteur.type() == Acteur.Type.JOUEUR && joueurs.existsById(acteur.identifiant())) {
			throw new Refuse(401, AUTHENTIFICATION_REQUISE, acteur.type() == Acteur.Type.ECRAN
					? "Cette Soirée n'accepte pas d'Écran de démonstration : ouvre l'Écran de salle avec la clé créée depuis la Console."
					: "Cette Soirée n'accepte pas d'identité de démonstration : rejoins-la avec son code.").exception();
		}
		return acteur;
	}

	private Acteur verifierDemonstration(Acteur acteur, UUID soireeDemandee) {
		if (soirees.existsById(acteur.soireeId())
				|| soireeDemandee != null && !soireeDemandee.equals(acteur.soireeId()) && soirees.existsById(soireeDemandee)) {
			throw new Refuse(401, AUTHENTIFICATION_REQUISE, "Une Soirée enregistrée exige une session Animateur.").exception();
		}
		return acteur;
	}

	private static Refuse soireeIntrouvable() {
		return new Refuse(404, "RESSOURCE_INTROUVABLE", "Soirée introuvable.");
	}
}
