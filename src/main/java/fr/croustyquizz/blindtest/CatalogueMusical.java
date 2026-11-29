package fr.croustyquizz.blindtest;

import java.util.List;
import java.util.Optional;

/**
 * Port vers le catalogue musical, implémenté avec Deezer (#176). Chaque appel est externe : le service l'appelle hors
 * du verrou de la Soirée (ADR 0006). Une panne lève {@link SourceMusicaleIndisponible} ; une playlist ou un genre que
 * le catalogue ne connaît pas lève {@link SourceMusicaleInvalide}.
 */
public interface CatalogueMusical {

	/** Morceaux d'une playlist qui ont un extrait. */
	List<Morceau> morceauxDePlaylist(long playlistId);

	/** Morceaux du classement d'un genre qui ont un extrait. */
	List<Morceau> morceauxDuGenre(long genreId);

	/** Morceaux qui ont un extrait et répondent à la recherche, au plus {@code limite}, par pertinence (#295). */
	List<Morceau> rechercher(String recherche, int limite);

	/** Morceau qui a un extrait ; vide s'il n'existe pas ou n'a pas d'extrait (#295). */
	Optional<Morceau> morceau(long idDeezer);

	/**
	 * Lien signé de l'extrait de 30 s et tous les artistes, redemandés au moment de jouer en un seul appel ; vide si le
	 * Morceau n'a plus d'extrait ou n'existe plus.
	 */
	Optional<ExtraitDeMorceau> extrait(long idDeezer);

}
