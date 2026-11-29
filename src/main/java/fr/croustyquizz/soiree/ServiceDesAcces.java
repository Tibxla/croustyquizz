package fr.croustyquizz.soiree;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Refuse;

/**
 * Secrets d'accès à une Soirée : création de la clé d'un Écran de salle, et
 * reconnaissance de l'Acteur qui présente un jeton de reconnexion ou une clé.
 */
@Service
public class ServiceDesAcces {

	private final DepotDeSoirees depotDeSoirees;
	private final DepotDeJoueurs depotDeJoueurs;
	private final DepotDAccesEcran depotDAccesEcran;
	private final Clock horloge;
	private final SecureRandom hasard = new SecureRandom();

	ServiceDesAcces(DepotDeSoirees depotDeSoirees, DepotDeJoueurs depotDeJoueurs, DepotDAccesEcran depotDAccesEcran,
			Clock horloge) {
		this.depotDeSoirees = depotDeSoirees;
		this.depotDeJoueurs = depotDeJoueurs;
		this.depotDAccesEcran = depotDAccesEcran;
		this.horloge = horloge;
	}

	/**
	 * Crée l'accès d'un Écran de salle à cette Soirée. Chaque appel donne une
	 * nouvelle clé ; les précédentes restent valides jusqu'à leur expiration.
	 * Les accès expirés de toutes les Soirées sont purgés au passage : ils ne
	 * reconnaissent plus personne, et la table ne grossit pas sans fin.
	 *
	 * @throws SoireeIntrouvable si aucune Soirée ne porte cet identifiant
	 * @throws SoireeDejaLancee  si la Soirée est terminée
	 */
	@Transactional
	public OuvertureEcran ouvrirEcran(UUID soireeId) {
		Soiree soiree = depotDeSoirees.findById(soireeId).orElseThrow(() -> new SoireeIntrouvable(soireeId));
		if (soiree.getEtat() == EtatSoiree.TERMINEE) {
			throw new SoireeDejaLancee(soiree.getEtat());
		}
		Instant maintenant = horloge.instant();
		depotDAccesEcran.purgerExpiresA(maintenant);
		String cle = Secrets.tirer(hasard);
		AccesEcran acces = depotDAccesEcran.save(new AccesEcran(soireeId, cle, maintenant));
		return new OuvertureEcran(acces, cle);
	}

	/**
	 * Acteur prouvé par ce secret : un Joueur non exclu par son jeton de
	 * reconnexion, ou un Écran de salle par une clé non expirée. Vide sinon.
	 */
	@Transactional(readOnly = true)
	public Optional<Acteur> reconnaitre(String secret) {
		if (!Secrets.aLaForme(secret)) {
			return Optional.empty();
		}
		byte[] empreinte = Secrets.empreinte(secret);
		Optional<Acteur> joueur = depotDeJoueurs.findByEmpreinteJeton(empreinte)
				.filter(trouve -> !trouve.isExclu())
				.map(trouve -> new Acteur(Acteur.Type.JOUEUR, trouve.getId(), trouve.getSoireeId()));
		if (joueur.isPresent()) {
			return joueur;
		}
		return depotDAccesEcran.findByEmpreinteCle(empreinte)
				.filter(acces -> acces.estValideA(horloge.instant()))
				.map(acces -> new Acteur(Acteur.Type.ECRAN, acces.getId(), acces.getSoireeId()));
	}

	@Transactional
	void signalerEcran(UUID soireeId, String cle, EcranDeSalle.EtatLecteur lecteur) {
		Instant maintenant = horloge.instant();
		if (!Secrets.aLaForme(cle)) {
			throw cleEcranInvalide().exception();
		}
		AccesEcran acces = depotDAccesEcran.findByEmpreinteCle(Secrets.empreinte(cle))
				.filter(trouve -> trouve.estValideA(maintenant)).orElseThrow(() -> cleEcranInvalide().exception());
		if (!acces.getSoireeId().equals(soireeId)) {
			throw new SoireeIntrouvable(soireeId);
		}
		acces.signaler(lecteur, maintenant);
	}

	@Transactional(readOnly = true)
	List<EtatEcranParCle> ecransParCle(UUID lieuId, UUID soireeId) {
		if (!depotDeSoirees.existsByIdAndLieuId(soireeId, lieuId)) {
			throw new SoireeIntrouvable(soireeId);
		}
		Instant maintenant = horloge.instant();
		return depotDAccesEcran.findBySoireeIdAndExpireLeAfterAndSuiviDernierSignalIsNotNullOrderByCreeLeAscIdAsc(
				soireeId, maintenant).stream().map(AccesEcran::dernierSignal)
				.map(suivi -> new EtatEcranParCle(suivi.estRecent(maintenant), suivi.lecteur())).toList();
	}

	private static Refuse cleEcranInvalide() {
		return new Refuse(401, "AUTHENTIFICATION_REQUISE", "La clé de cet Écran est invalide ou expirée.");
	}

	record EtatEcranParCle(boolean connecte, EcranDeSalle.EtatLecteur lecteur) { }

}
