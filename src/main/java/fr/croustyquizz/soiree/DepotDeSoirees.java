package fr.croustyquizz.soiree;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

interface DepotDeSoirees extends JpaRepository<Soiree, UUID> {

	boolean existsByIdAndLieuId(UUID id, UUID lieuId);

	boolean existsBySalleIdAndEtatIn(UUID salleId, Collection<EtatSoiree> etats);

	long countBySalleIdAndEtat(UUID salleId, EtatSoiree etat);

	Optional<Soiree> findFirstBySalleIdAndEtatInOrderByOuverteLeDescIdDesc(UUID salleId, Collection<EtatSoiree> etats);

	Optional<Soiree> findFirstBySalleIdAndTermineeLeAfterOrderByTermineeLeDescIdDesc(UUID salleId, Instant borne);

	/** Soirées du Lieu, de la plus récemment créée à la plus ancienne ; l'identifiant départage. */
	@EntityGraph(attributePaths = "salle")
	List<Soiree> findByLieuIdOrderByCreeeLeDescIdDesc(UUID lieuId);

	Optional<Soiree> findByCodeAccesAndEtatIn(String codeAcces, Collection<EtatSoiree> etats);

	/** Charge la Soirée en bloquant les autres modifications jusqu'à la fin de la transaction. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Soiree s where s.id = :id")
	Optional<Soiree> verrouiller(UUID id);

}
