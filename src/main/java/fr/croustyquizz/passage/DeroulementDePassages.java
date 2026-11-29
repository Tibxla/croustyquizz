package fr.croustyquizz.passage;

import fr.croustyquizz.manche.DeroulementDeManche;
import fr.croustyquizz.manche.ResultatDeCommande;
import java.time.Instant;
import java.util.UUID;

/** Déroulement d’une Manche dont la File d’attente peut être affectée par un départ de Soirée. */
public interface DeroulementDePassages extends DeroulementDeManche {
    ResultatDeCommande retirerJoueurParti(UUID joueurId, Instant recueLe);
}
