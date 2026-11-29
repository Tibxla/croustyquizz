package fr.croustyquizz.soiree;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface DepotEcransDeSalle extends JpaRepository<EcranDeSalle, UUID> {

	List<EcranDeSalle> findBySalleIdIn(Collection<UUID> salles);

	@Query("select e.salleId from EcranDeSalle e where e.empreinteAppairage = :empreinte")
	Optional<UUID> sallePourAppairage(byte[] empreinte);

	@Query("select e.salleId from EcranDeSalle e where e.empreinteJeton = :empreinte")
	Optional<UUID> sallePourJeton(byte[] empreinte);

	Optional<EcranDeSalle> findBySalleIdAndEmpreinteJeton(UUID salleId, byte[] empreinte);

	Optional<EcranDeSalle> findByEmpreinteJeton(byte[] empreinte);

	Optional<EcranDeSalle> findByInstallationId(UUID installationId);
}
