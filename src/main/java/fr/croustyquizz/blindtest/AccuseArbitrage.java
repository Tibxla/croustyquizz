package fr.croustyquizz.blindtest;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;

/** Reçu de l'arbitrage, conforme au schéma {@code AccuseArbitrage} du contrat. */
public record AccuseArbitrage(UUID envoiId, UUID etapeId, Instant recueLe, UUID propositionId, PartieDuMorceau partie,
		@JsonInclude(JsonInclude.Include.NON_NULL) String artiste, VerdictChamp verdict, boolean modifie) { }
