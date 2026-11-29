package fr.croustyquizz.soiree;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.croustyquizz.manche.Refuse;

@Service
public class ServiceSalles {

	private final DepotDeSalles salles;
	private final DepotDeSoirees soirees;
	private final JdbcClient jdbc;
	private final ServiceEcransDeSalle ecrans;

	ServiceSalles(DepotDeSalles salles, DepotDeSoirees soirees, JdbcClient jdbc, ServiceEcransDeSalle ecrans) {
		this.salles = salles;
		this.soirees = soirees;
		this.jdbc = jdbc;
		this.ecrans = ecrans;
	}

	/** Dans la transaction d’inscription, juste après la création du Lieu. */
	@Transactional
	public void initialiser(UUID lieuId) {
		salles.save(new Salle(lieuId, Salle.NOM_PAR_DEFAUT));
	}

	@Transactional(readOnly = true)
	List<Salle> duLieu(UUID lieuId) {
		return salles.findByLieuIdAndRetireeFalseOrderByOrdreAsc(lieuId);
	}

	@Transactional
	Salle declarer(UUID lieuId, String nom) {
		verrouillerLieu(lieuId);
		return salles.save(new Salle(lieuId, nom));
	}

	@Transactional
	Salle renommer(UUID lieuId, UUID salleId, String nom) {
		verrouillerLieu(lieuId);
		Salle salle = active(lieuId, salleId);
		salle.renommer(nom);
		return salle;
	}

	@Transactional
	void retirer(UUID lieuId, UUID salleId) {
		verrouillerLieu(lieuId);
		Salle salle = active(lieuId, salleId);
		salle.retirer(soirees.existsBySalleIdAndEtatIn(salleId, EtatSoiree.AVEC_CODE_ACTIF),
				soirees.countBySalleIdAndEtat(salleId, EtatSoiree.PREPARATION),
				salles.countByLieuIdAndRetireeFalse(lieuId) == 1);
		ecrans.revoquer(lieuId, salleId);
	}

	/** Dans la transaction de création d’une Soirée. */
	Salle choisir(UUID lieuId, UUID salleId) {
		verrouillerLieu(lieuId);
		if (salleId != null) {
			return active(lieuId, salleId);
		}
		return salles.findFirstByLieuIdAndRetireeFalseOrderByOrdreAsc(lieuId).orElseThrow();
	}

	/** Les ouvertures et le retrait de la Salle se départagent sous le verrou du Lieu. */
	void verifierPourOuverture(UUID lieuId, Salle salle) {
		verrouillerLieu(lieuId);
		if (!salles.existsByIdAndRetireeFalse(salle.getId())) {
			throw new Refuse(409, "SALLE_RETIREE", "La Salle de cette Soirée a été retirée.").exception();
		}
		if (soirees.existsBySalleIdAndEtatIn(salle.getId(), EtatSoiree.AVEC_CODE_ACTIF)) {
			throw Salle.REFUS_SOIREE_ACTIVE.exception();
		}
	}

	private Salle active(UUID lieuId, UUID salleId) {
		return salles.findByIdAndLieuIdAndRetireeFalse(salleId, lieuId)
				.orElseThrow(() -> new Refuse(404, "RESSOURCE_INTROUVABLE", "Salle introuvable.").exception());
	}

	private void verrouillerLieu(UUID lieuId) {
		jdbc.sql("select id from lieu where id = :lieu for no key update")
				.param("lieu", lieuId).query(UUID.class).single();
	}
}
