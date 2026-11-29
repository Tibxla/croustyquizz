package fr.croustyquizz.blindtest;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Ce que le catalogue rend à la préparation d'un Morceau, en un seul appel : le lien signé de l'extrait de 30 s et
 * tous les artistes, l'artiste principal en premier, sans doublon (ADR 0009, points 2 et 6).
 */
public record ExtraitDeMorceau(URI lien, List<String> artistes) {

	public ExtraitDeMorceau {
		Objects.requireNonNull(lien, "lien");
		artistes = List.copyOf(new LinkedHashSet<>(artistes));
	}

}
