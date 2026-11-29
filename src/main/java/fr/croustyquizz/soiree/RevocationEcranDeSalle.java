package fr.croustyquizz.soiree;

import java.util.UUID;

/** Identité technique de l’installation à déconnecter après validation de la transaction. */
public record RevocationEcranDeSalle(UUID installationId) { }
