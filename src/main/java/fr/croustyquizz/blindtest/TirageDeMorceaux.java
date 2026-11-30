package fr.croustyquizz.blindtest;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/**
 * Tire au hasard les Morceaux d'une Manche dans sa source, sans doublon (ADR 0009, point 1). Deux versions d'un même
 * titre du même artiste comptent comme un doublon. Appelle le catalogue : hors du verrou de la Soirée.
 */
public final class TirageDeMorceaux {

	private static final String CORRECTION = "demandes-en moins ou choisis une autre source.";

	private final CatalogueMusical catalogue;
	private final RandomGenerator hasard;

	public TirageDeMorceaux(CatalogueMusical catalogue, RandomGenerator hasard) {
		this.catalogue = Objects.requireNonNull(catalogue, "catalogue");
		this.hasard = Objects.requireNonNull(hasard, "hasard");
	}

	/** Rend {@code nombreMorceaux} Morceaux distincts, ou lève {@link SourceMusicaleInvalide} s'il en manque. */
	public List<Morceau> tirer(ReglagesBlindTest reglages) {
		SourceDeMorceaux source = reglages.source();
		List<Morceau> candidats = switch (source.type()) {
			case PLAYLIST -> catalogue.morceauxDePlaylist(source.idDeezer());
			case GENRE -> catalogue.morceauxDuGenre(source.idDeezer());
			case SELECTION -> throw new IllegalArgumentException("Une Sélection composée ne se tire pas.");
		};
		List<Morceau> distincts = distincts(candidats);
		if (distincts.size() < reglages.nombreMorceaux()) {
			throw new SourceMusicaleInvalide(manque(source.type(), distincts.size(), reglages.nombreMorceaux()));
		}
		List<Morceau> melange = new ArrayList<>(distincts);
		Collections.shuffle(melange, hasard);
		return List.copyOf(melange.subList(0, reglages.nombreMorceaux()));
	}

	/**
	 * Le plus de Morceaux possible sans deux doublons, dans l'ordre du catalogue. Chaque tour retient le Morceau qui
	 * écarte le moins d'autres candidats : avec « A-ha », « Ha » et « Aha » du même artiste, « Ha » et « Aha », qui ne
	 * se recouvrent pas, sont gardés tous les deux, et seul « A-ha », doublon de chacun, est écarté.
	 */
	private static List<Morceau> distincts(List<Morceau> candidats) {
		List<Morceau> uniques = new ArrayList<>();
		Map<String, List<Integer>> parForme = new HashMap<>();
		Set<Long> identifiantsVus = new HashSet<>();
		for (Morceau morceau : candidats) {
			if (identifiantsVus.add(morceau.idDeezer())) {
				for (String forme : formes(morceau)) {
					parForme.computeIfAbsent(forme, cle -> new ArrayList<>()).add(uniques.size());
				}
				uniques.add(morceau);
			}
		}
		List<Set<Integer>> doublons = IntStream.range(0, uniques.size())
				.<Set<Integer>>mapToObj(i -> new HashSet<>()).toList();
		for (List<Integer> partageant : parForme.values()) {
			for (int i : partageant) {
				for (int j : partageant) {
					if (i != j) {
						doublons.get(i).add(j);
					}
				}
			}
		}
		int[] ecartes = doublons.stream().mapToInt(Set::size).toArray();
		BitSet traites = new BitSet(uniques.size());
		BitSet retenus = new BitSet(uniques.size());
		for (int choisi = moinsEcartant(ecartes, traites); choisi >= 0; choisi = moinsEcartant(ecartes, traites)) {
			retenus.set(choisi);
			traites.set(choisi);
			for (int doublon : doublons.get(choisi)) {
				if (!traites.get(doublon)) {
					traites.set(doublon);
					for (int voisin : doublons.get(doublon)) {
						ecartes[voisin]--;
					}
				}
			}
		}
		return retenus.stream().mapToObj(uniques::get).toList();
	}

	/** Le premier candidat restant qui a le moins de doublons restants, ou -1 s'il n'en reste aucun. */
	private static int moinsEcartant(int[] ecartes, BitSet traites) {
		int choisi = -1;
		for (int i = 0; i < ecartes.length; i++) {
			if (!traites.get(i) && (choisi < 0 || ecartes[i] < ecartes[choisi])) {
				choisi = i;
			}
		}
		return choisi;
	}

	/** Ce qui manque, et quoi corriger : le message est montré tel quel à l'Animateur. */
	private static String manque(SourceDeMorceaux.Type type, int jouables, int demandes) {
		String source = type == SourceDeMorceaux.Type.GENRE ? "Ce genre" : "Cette playlist";
		return switch (jouables) {
			case 0 -> source + " n’a aucun Morceau jouable : choisis une autre source.";
			case 1 -> source + " n’a qu’un Morceau jouable pour " + demandes + " demandés : " + CORRECTION;
			default -> source + " n’a que " + jouables + " Morceaux jouables pour " + demandes + " demandés : "
					+ CORRECTION;
		};
	}

	/**
	 * Couples titre et artiste que la correction accepte sans faute de frappe : deux Morceaux qui en partagent un ne
	 * se distinguent pas, comme « The Cure » et « Cure », ou « Get Lucky (feat. Pharrell Williams) » et « Get Lucky
	 * (Radio Edit) », du même artiste, et forment un doublon. La Sélection composée suit la même règle (#295).
	 */
	static Set<String> formes(Morceau morceau) {
		Set<String> formes = new HashSet<>();
		for (String titre : CorrecteurTolerant.formesExactesDuTitre(morceau.titre())) {
			for (String artiste : CorrecteurTolerant.formesExactes(morceau.artiste())) {
				formes.add(titre + "\n" + artiste);
			}
		}
		return formes;
	}

}
