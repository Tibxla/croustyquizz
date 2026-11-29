package fr.croustyquizz.blindtest;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Catalogue en mémoire pour les tests : playlists, genres et Morceaux sans extrait se déclarent à la main. */
final class FauxCatalogueMusical implements CatalogueMusical {

	private final Map<Long, List<Morceau>> playlists = new HashMap<>();
	private final Map<Long, List<Morceau>> genres = new HashMap<>();
	private final Set<Long> sansExtrait = new HashSet<>();
	private final Map<Long, Morceau> morceaux = new LinkedHashMap<>();
	private final List<Long> consultations = new ArrayList<>();
	private boolean compter;
	private boolean enPanne;

	FauxCatalogueMusical avecPlaylist(long id, Morceau... morceaux) {
		playlists.put(id, List.of(morceaux));
		return this;
	}

	FauxCatalogueMusical avecGenre(long id, Morceau... morceaux) {
		genres.put(id, List.of(morceaux));
		return this;
	}

	/** Morceaux que la recherche et la consultation trouvent, dans cet ordre. */
	FauxCatalogueMusical avecMorceaux(Morceau... connus) {
		for (Morceau morceau : connus) {
			morceaux.put(morceau.idDeezer(), morceau);
		}
		return this;
	}

	/** Retient les identifiants consultés un par un à partir de maintenant. */
	void compterLesConsultations() {
		compter = true;
		consultations.clear();
	}

	List<Long> consultations() {
		return List.copyOf(consultations);
	}

	FauxCatalogueMusical sansExtrait(long idDeezer) {
		sansExtrait.add(idDeezer);
		return this;
	}

	FauxCatalogueMusical enPanne() {
		enPanne = true;
		return this;
	}

	@Override
	public List<Morceau> morceauxDePlaylist(long playlistId) {
		verifier();
		return playlists.getOrDefault(playlistId, List.of());
	}

	@Override
	public List<Morceau> morceauxDuGenre(long genreId) {
		verifier();
		return genres.getOrDefault(genreId, List.of());
	}

	@Override
	public List<Morceau> rechercher(String recherche, int limite) {
		verifier();
		String cherche = recherche.toLowerCase(Locale.ROOT);
		return morceaux.values().stream().filter(morceau -> !sansExtrait.contains(morceau.idDeezer()))
				.filter(morceau -> (morceau.titre() + " " + morceau.artiste()).toLowerCase(Locale.ROOT).contains(cherche))
				.limit(limite).toList();
	}

	@Override
	public Optional<Morceau> morceau(long idDeezer) {
		verifier();
		if (compter) {
			consultations.add(idDeezer);
		}
		return sansExtrait.contains(idDeezer) ? Optional.empty() : Optional.ofNullable(morceaux.get(idDeezer));
	}

	@Override
	public Optional<ExtraitDeMorceau> extrait(long idDeezer) {
		verifier();
		return sansExtrait.contains(idDeezer) ? Optional.empty()
				: Optional.of(new ExtraitDeMorceau(
						URI.create("https://cdnt-preview.dzcdn.net/extrait-" + idDeezer + ".mp3?hdnea=signe"), List.of()));
	}

	private void verifier() {
		if (enPanne) {
			throw new SourceMusicaleIndisponible("Deezer ne répond pas.");
		}
	}

}
