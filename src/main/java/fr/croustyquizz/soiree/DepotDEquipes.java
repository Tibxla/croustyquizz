package fr.croustyquizz.soiree;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface DepotDEquipes extends JpaRepository<Equipe, UUID> {

	/** Équipes d'une Soirée, de la plus ancienne à la plus récente. */
	List<Equipe> findBySoireeIdOrderByCreeeLeAscIdAsc(UUID soireeId);

	/** Équipe de la Soirée qui porte déjà ce nom, à la clé près. */
	Optional<Equipe> findBySoireeIdAndNomNormalise(UUID soireeId, String nomNormalise);

	/** Nombre d'Équipes de la Soirée, pour le plafond de création. */
	long countBySoireeId(UUID soireeId);

}
