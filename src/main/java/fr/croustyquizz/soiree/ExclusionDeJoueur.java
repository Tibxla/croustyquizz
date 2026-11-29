package fr.croustyquizz.soiree;

import java.util.UUID;

/**
 * Exclusion d'un Joueur (#11), publiée dans sa transaction : la Délégation s'efface avec elle, et les connexions de
 * sa Manette se ferment après le commit.
 */
public record ExclusionDeJoueur(UUID soireeId, UUID joueurId) { }
