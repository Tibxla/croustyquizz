package fr.croustyquizz.soiree;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface DepotDeSalles extends JpaRepository<Salle, UUID> {

	List<Salle> findByLieuIdAndRetireeFalseOrderByOrdreAsc(UUID lieuId);

	Optional<Salle> findFirstByLieuIdAndRetireeFalseOrderByOrdreAsc(UUID lieuId);

	Optional<Salle> findByIdAndLieuIdAndRetireeFalse(UUID id, UUID lieuId);

	long countByLieuIdAndRetireeFalse(UUID lieuId);

	boolean existsByIdAndRetireeFalse(UUID id);
}
