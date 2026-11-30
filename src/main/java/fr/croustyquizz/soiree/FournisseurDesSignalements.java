package fr.croustyquizz.soiree;

import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.tempsreel.FournisseurDeChampCommun;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Champ {@code signalements} de la Console (#31) : les Signalements ouverts visant des Joueurs présents,
 * regroupés par Joueur visé. Vide une fois la Soirée terminée.
 */
@Component
class FournisseurDesSignalements implements FournisseurDeChampCommun {

	private static final String TERMINEE = "TERMINEE";
	private final ObjectProvider<ServiceDesSignalements> signalements;
	private final JsonMapper json;

	FournisseurDesSignalements(ObjectProvider<ServiceDesSignalements> signalements, JsonMapper json) {
		this.signalements = signalements;
		this.json = json;
	}

	@Override
	public String champ() {
		return "signalements";
	}

	@Override
	public boolean concerne(Destination destination) {
		return Destination.CONSOLE.equals(destination);
	}

	@Override
	public Object fournir(UUID soireeId, Destination destination, Map<String, Object> partieCommune) {
		if (!concerne(destination)) {
			return List.of();
		}
		var commun = json.valueToTree(partieCommune);
		if (TERMINEE.equals(commun.path("soiree").path("etat").asString())) {
			return List.of();
		}
		return signalements.getObject().deLaSoiree(soireeId);
	}

}
