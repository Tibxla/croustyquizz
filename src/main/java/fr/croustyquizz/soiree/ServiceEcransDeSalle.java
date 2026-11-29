package fr.croustyquizz.soiree;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.manche.Acteur;
import fr.croustyquizz.manche.Horloge;
import fr.croustyquizz.manche.Refuse;

@Service
class ServiceEcransDeSalle {

	static final String PREFIXE_JETON = "ecran-salle.";
	private static final Duration DUREE_PODIUM = Duration.ofSeconds(30);

	private final DepotEcransDeSalle ecrans;
	private final DepotDeSalles salles;
	private final DepotDeSoirees soirees;
	private final JdbcClient jdbc;
	private final Horloge horloge;
	private final ApplicationEventPublisher evenements;
	private final SecureRandom hasard = new SecureRandom();

	ServiceEcransDeSalle(DepotEcransDeSalle ecrans, DepotDeSalles salles, DepotDeSoirees soirees,
			JdbcClient jdbc, Horloge horloge, ApplicationEventPublisher evenements) {
		this.ecrans = ecrans;
		this.salles = salles;
		this.soirees = soirees;
		this.jdbc = jdbc;
		this.horloge = horloge;
		this.evenements = evenements;
	}

	@Transactional(readOnly = true)
	List<EtatEcran> duLieu(UUID lieuId) {
		var actives = salles.findByLieuIdAndRetireeFalseOrderByOrdreAsc(lieuId);
		var parSalle = ecrans.findBySalleIdIn(actives.stream().map(Salle::getId).toList()).stream()
				.collect(Collectors.toMap(EcranDeSalle::getSalleId, Function.identity()));
		Instant maintenant = horloge.maintenant();
		return actives.stream().map(salle -> EtatEcran.de(salle, parSalle.get(salle.getId()), maintenant)).toList();
	}

	@Transactional
	Appairage preparer(UUID lieuId, UUID salleId) {
		verrouillerSalleDuLieu(lieuId, salleId);
		var ecran = ecrans.findById(salleId).orElseGet(() -> new EcranDeSalle(salleId));
		String cle = Secrets.tirer(hasard);
		Instant expiration = ecran.preparer(Secrets.empreinte(cle), horloge.maintenant());
		ecrans.save(ecran);
		return new Appairage(cle, expiration);
	}

	@Transactional
	Acces appairer(String cle) {
		if (!Secrets.aLaForme(cle)) {
			throw EcranDeSalle.appairageIntrouvable().exception();
		}
		byte[] empreinte = Secrets.empreinte(cle);
		UUID salleId = ecrans.sallePourAppairage(empreinte).orElseThrow(() -> EcranDeSalle.appairageIntrouvable().exception());
		verrouillerSalle(salleId).orElseThrow(() -> EcranDeSalle.appairageIntrouvable().exception());
		var ecran = ecrans.findById(salleId).orElseThrow(() -> EcranDeSalle.appairageIntrouvable().exception());
		String jeton = PREFIXE_JETON + Secrets.tirer(hasard);
		publierRevocation(ecran.installer(empreinte, Secrets.empreinte(jeton), horloge.maintenant()));
		return new Acces(jeton);
	}

	@Transactional
	void revoquer(UUID lieuId, UUID salleId) {
		verrouillerSalleDuLieu(lieuId, salleId);
		ecrans.findById(salleId).ifPresent(ecran -> {
			ecrans.delete(ecran);
			publierRevocation(ecran.getInstallationId());
		});
	}

	@Transactional
	Suivi suivre(String jeton, EcranDeSalle.EtatLecteur lecteur) {
		byte[] empreinte = empreinteJeton(jeton);
		UUID salleId = ecrans.sallePourJeton(empreinte).orElseThrow(() -> jetonInvalide().exception());
		UUID lieuId = verrouillerSalle(salleId).orElseThrow(() -> jetonInvalide().exception());
		var ecran = ecrans.findBySalleIdAndEmpreinteJeton(salleId, empreinte)
				.orElseThrow(() -> jetonInvalide().exception());
		Instant maintenant = horloge.maintenant();
		ecran.signaler(lecteur, maintenant);
		String nomLieu = jdbc.sql("select nom from lieu where id = :lieu").param("lieu", lieuId).query(String.class).single();
		return new Suivi(nomLieu, soireeAffichee(salleId, maintenant).orElse(null));
	}

	@Transactional(readOnly = true)
	Acteur acteur(String jeton, UUID soireeDemandee) {
		var ecran = ecrans.findByEmpreinteJeton(empreinteJeton(jeton)).orElseThrow(() -> jetonInvalide().exception());
		var soiree = soireeAffichee(ecran.getSalleId(), horloge.maintenant());
		if (soiree.isEmpty() || soireeDemandee != null && !soireeDemandee.equals(soiree.orElseThrow())) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Soirée introuvable.").exception();
		}
		return new Acteur(Acteur.Type.ECRAN, ecran.getInstallationId(), soiree.orElseThrow());
	}

	@Transactional(readOnly = true)
	boolean peutEncoreSuivre(Acteur acteur) {
		return ecrans.findByInstallationId(acteur.identifiant())
				.flatMap(ecran -> soireeAffichee(ecran.getSalleId(), horloge.maintenant()))
				.filter(acteur.soireeId()::equals).isPresent();
	}

	private Optional<UUID> soireeAffichee(UUID salleId, Instant maintenant) {
		return soirees.findFirstBySalleIdAndEtatInOrderByOuverteLeDescIdDesc(salleId, EtatSoiree.AVEC_CODE_ACTIF)
				.or(() -> soirees.findFirstBySalleIdAndTermineeLeAfterOrderByTermineeLeDescIdDesc(
						salleId, maintenant.minus(DUREE_PODIUM))).map(Soiree::getId);
	}

	private void verrouillerSalleDuLieu(UUID lieuId, UUID salleId) {
		if (verrouillerSalle(salleId).filter(lieuId::equals).isEmpty()) {
			throw new Refuse(404, "RESSOURCE_INTROUVABLE", "Salle introuvable.").exception();
		}
	}

	/** Appairage, suivi, révocation et retrait se départagent sur la ligne de la Salle. */
	private Optional<UUID> verrouillerSalle(UUID salleId) {
		return jdbc.sql("select lieu_id from salle where id = :salle and not retiree for no key update")
				.param("salle", salleId).query(UUID.class).optional();
	}

	private void publierRevocation(UUID installation) {
		if (installation != null) {
			evenements.publishEvent(new RevocationEcranDeSalle(installation));
		}
	}

	private static byte[] empreinteJeton(String jeton) {
		if (jeton == null || !jeton.startsWith(PREFIXE_JETON)
				|| !Secrets.aLaForme(jeton.substring(PREFIXE_JETON.length()))) {
			throw jetonInvalide().exception();
		}
		return Secrets.empreinte(jeton);
	}

	static Refuse jetonInvalide() {
		return new Refuse(401, "AUTHENTIFICATION_REQUISE", "L’accès de cet Écran est invalide. Installe-le depuis la Console.");
	}

	record Appairage(String cle, Instant expireLe) {
		@Override
		public String toString() {
			return "Appairage[expireLe=" + expireLe + "]";
		}
	}

	record Acces(String jeton) {
		@Override
		public String toString() {
			return "AccesEcranDeSalle";
		}
	}

	record Suivi(String nomLieu, UUID soireeId) { }

	record EtatEcran(ProjectionSalle salle, boolean installe, boolean connecte, EcranDeSalle.EtatLecteur lecteur) {
		static EtatEcran de(Salle salle, EcranDeSalle ecran, Instant maintenant) {
			boolean installe = ecran != null && ecran.getInstallationId() != null;
			return new EtatEcran(ProjectionSalle.de(salle), installe, installe && ecran.estConnecte(maintenant),
					installe ? ecran.lecteur() : null);
		}
	}
}
