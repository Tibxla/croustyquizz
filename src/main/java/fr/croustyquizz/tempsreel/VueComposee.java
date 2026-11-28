package fr.croustyquizz.tempsreel;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonValue;

/** Vue complète figée à l'assemblage. Le JSON de la vue contient uniquement ses champs. */
public record VueComposee(String type, @JsonValue Map<String, Object> champs, Instant soireeTermineeLe) implements Evenement {
	public VueComposee { champs = figer(champs); }
	public VueComposee(String type, Map<String, Object> champs) { this(type, champs, null); }
	VueComposee annoncer(GesteDePilotage geste) {
		if (champs.get("joueurs") instanceof List<?> joueurs) {
			for (Object joueur : joueurs) {
				if (joueur instanceof Map<?, ?> joueurPublic && geste.joueurId().toString().equals(joueurPublic.get("id"))) {
					Map<String, Object> vue = new LinkedHashMap<>(champs);
					vue.put("annoncePilotage", Map.of("pseudo", joueurPublic.get("pseudo"), "action", geste.action().name()));
					return new VueComposee(type, vue, soireeTermineeLe);
				}
			}
		}
		return this;
	}
	VueComposee sansAnnonce() {
		if (!champs.containsKey("annoncePilotage")) {
			return this;
		}
		Map<String, Object> vue = new LinkedHashMap<>(champs);
		vue.remove("annoncePilotage");
		return new VueComposee(type, vue, soireeTermineeLe);
	}

	private static Map<String, Object> figer(Map<String, Object> source) {
		Map<String, Object> copie = new LinkedHashMap<>();
		source.forEach((cle, valeur) -> copie.put(cle, figerValeur(valeur)));
		return Collections.unmodifiableMap(copie);
	}
	private static Object figerValeur(Object valeur) {
		if (valeur instanceof Map<?, ?> objet) {
			Map<String, Object> copie = new LinkedHashMap<>();
			objet.forEach((cle, element) -> copie.put(cle.toString(), figerValeur(element)));
			return Collections.unmodifiableMap(copie);
		}
		if (valeur instanceof List<?> liste) { return liste.stream().map(VueComposee::figerValeur).toList(); }
		return valeur;
	}
}
