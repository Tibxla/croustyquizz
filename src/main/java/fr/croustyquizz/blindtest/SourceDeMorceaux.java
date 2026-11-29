package fr.croustyquizz.blindtest;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Objects;

/**
 * Playlist ou genre Deezer où tirer les Morceaux, ou Sélection composée par l'Animateur (#295) : visible comme un
 * thème annoncé, ni la Sélection ni l'ordre.
 *
 * @param idDeezer identifiant de la playlist ou du genre ; absent pour une Sélection composée
 */
public record SourceDeMorceaux(Type type, @JsonInclude(JsonInclude.Include.NON_NULL) Long idDeezer) {

	public enum Type { PLAYLIST, GENRE, SELECTION }

	public SourceDeMorceaux {
		Objects.requireNonNull(type, "type");
		if ((type == Type.SELECTION) != (idDeezer == null)) {
			throw new IllegalArgumentException("Seules une playlist et un genre ont un identifiant Deezer.");
		}
		if (idDeezer != null && idDeezer < 0) {
			throw new IllegalArgumentException("Un identifiant Deezer n'est jamais négatif.");
		}
	}

	/** Sélection composée par l'Animateur depuis le catalogue. */
	public static SourceDeMorceaux selection() {
		return new SourceDeMorceaux(Type.SELECTION, null);
	}

	public boolean estComposee() {
		return type == Type.SELECTION;
	}

}
