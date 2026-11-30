package fr.croustyquizz.soiree;

import fr.croustyquizz.manche.Accepte;
import fr.croustyquizz.manche.Destination;
import fr.croustyquizz.manche.Refuse;
import fr.croustyquizz.tempsreel.ConnexionsDesManettes;
import fr.croustyquizz.tempsreel.PublicationDeVues;
import fr.croustyquizz.tempsreel.VerrousSoiree;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Signalements des Joueurs, Avertissement par l'Animateur et changement de pseudo (#31).
 */
@Service
public class ServiceDesSignalements {

	private static final int LONGUEUR_MAX_MOTIF = 120;
	private static final Pattern BLANCS_AUTOUR = Pattern.compile("^\\s+|\\s+$", Pattern.UNICODE_CHARACTER_CLASS);
	private static final String ETAT_INCOMPATIBLE = "ETAT_INCOMPATIBLE";
	private static final String RESSOURCE_INTROUVABLE = "RESSOURCE_INTROUVABLE";
	private static final Accepte SIGNALEMENTS_MODIFIES = new Accepte(null, Set.of(Destination.CONSOLE), "signalements-modifies");
	private static final Accepte JOUEURS_MODIFIES = new Accepte(null,
			Set.of(Destination.SALLE, Destination.CONSOLE, Destination.TOUTES_LES_MANETTES), "joueurs-modifies");

	private final DepotDeSoirees soirees;
	private final DepotDeJoueurs joueurs;
	private final FiltreDePseudos filtre;
	private final Clock horloge;
	private final VerrousSoiree verrous;
	private final PublicationDeVues vues;
	private final ConnexionsDesManettes connexions;
	private final JdbcClient sql;
	private final TransactionTemplate transaction;

	ServiceDesSignalements(DepotDeSoirees soirees, DepotDeJoueurs joueurs, FiltreDePseudos filtre, Clock horloge,
			VerrousSoiree verrous, PublicationDeVues vues, ConnexionsDesManettes connexions, JdbcClient sql,
			PlatformTransactionManager transactions) {
		this.soirees = soirees;
		this.joueurs = joueurs;
		this.filtre = filtre;
		this.horloge = horloge;
		this.verrous = verrous;
		this.vues = vues;
		this.connexions = connexions;
		this.sql = sql;
		this.transaction = new TransactionTemplate(transactions);
		this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	public record SignalementGroupe(UUID joueurId, String pseudo, int nombre, List<String> motifs) { }

	public record JoueurPublic(UUID id, String pseudo, boolean connecte, UUID equipeId) { }

	public void signaler(UUID soireeId, UUID auteurId, UUID cibleId, String motifBrut) {
		String motif = nettoyerMotif(motifBrut);
		verrous.executer(soireeId, () -> {
			transaction.executeWithoutResult(statut -> {
				Soiree soiree = soireeActive(soireeId);
				joueurPresent(soiree.getId(), auteurId);
				joueurPresent(soiree.getId(), cibleId);
				if (auteurId.equals(cibleId)) {
					throw new Refuse(409, "SIGNALEMENT_INTERDIT", "Tu ne peux pas te signaler toi-même.").exception();
				}
				long deja = sql.sql("""
						select count(*) from signalement_joueur
						where soiree_id = ? and auteur_id = ? and cible_id = ?
						""").params(soireeId, auteurId, cibleId).query(Long.class).single();
				if (deja > 0) {
					throw new Refuse(409, "SIGNALEMENT_DEJA_ENVOYE", "Tu as déjà signalé ce Joueur.").exception();
				}
				sql.sql("""
						insert into signalement_joueur (id, soiree_id, auteur_id, cible_id, motif, cree_le)
						values (?, ?, ?, ?, ?, ?)
						""").params(UUID.randomUUID(), soireeId, auteurId, cibleId, motif, java.sql.Timestamp.from(horloge.instant())).update();
				vues.publier(soireeId, SIGNALEMENTS_MODIFIES);
			});
			return null;
		});
	}

	public void classerSansSuite(UUID soireeId, UUID cibleId) {
		verrous.executer(soireeId, () -> {
			transaction.executeWithoutResult(statut -> {
				soireeActive(soireeId);
				int supprimes = sql.sql("update signalement_joueur set traite_le = ? where soiree_id = ? and cible_id = ? and traite_le is null")
						.params(java.sql.Timestamp.from(horloge.instant()), soireeId, cibleId).update();
				if (supprimes > 0) {
					vues.publier(soireeId, SIGNALEMENTS_MODIFIES);
				}
			});
			return null;
		});
	}

	public void avertir(UUID soireeId, UUID cibleId) {
		verrous.executer(soireeId, () -> {
			transaction.executeWithoutResult(statut -> {
				soireeActive(soireeId);
				Joueur cible = joueurPresent(soireeId, cibleId);
				boolean nouvellementAverti = cible.avertir();
				if (nouvellementAverti) {
					joueurs.saveAndFlush(cible);
				}
				int supprimes = sql.sql("update signalement_joueur set traite_le = ? where soiree_id = ? and cible_id = ? and traite_le is null")
						.params(java.sql.Timestamp.from(horloge.instant()), soireeId, cibleId).update();
				if (nouvellementAverti || supprimes > 0) {
					vues.publier(soireeId, new Accepte(null,
							Set.of(Destination.CONSOLE, Destination.joueur(cibleId)), "joueurs-modifies"));
				}
			});
			return null;
		});
	}

	public Map<String, Object> changerPseudo(UUID soireeId, UUID joueurId, String nouveauPseudo) {
		return verrous.executer(soireeId, () -> transaction.execute(statut -> {
			Soiree soiree = soireeActive(soireeId);
			Joueur joueur = joueurPresent(soireeId, joueurId);
			if (!joueur.isAverti()) {
				throw new Refuse(409, ETAT_INCOMPATIBLE, "Aucun Avertissement ne te demande de changer de pseudo.")
						.exception();
			}
			String nettoye = Joueur.nettoyerPseudo(nouveauPseudo);
			String nouvelleCle = Joueur.cleDePseudo(nettoye);
			if (nouvelleCle.equals(joueur.getPseudoNormalise()) || !filtre.estAcceptable(nettoye)) {
				throw new PseudoRefuse();
			}
			if (joueurs.existsBySoireeIdAndPseudoNormalise(soireeId, nouvelleCle)) {
				throw new PseudoDejaPris();
			}
			joueur.changerPseudo(nettoye);
			try {
				joueurs.saveAndFlush(joueur);
			} catch (DataIntegrityViolationException refus) {
				if (ServiceSoiree.violeIndex(refus, ServiceSoiree.INDEX_PSEUDO)) {
					throw new PseudoDejaPris(refus);
				}
				throw refus;
			}
			vues.publier(soireeId, JOUEURS_MODIFIES);
			Map<String, Object> projection = new LinkedHashMap<>();
			projection.put("id", joueur.getId());
			projection.put("pseudo", joueur.getPseudo());
			projection.put("connecte", connexions.estConnecte(joueur.getId()));
			if (soiree.getFormat() == Format.EQUIPE) {
				projection.put("equipeId", joueur.getEquipeId());
			}
			return projection;
		}));
	}

	public List<SignalementGroupe> deLaSoiree(UUID soireeId) {
		record Ligne(UUID cibleId, String pseudo, String motif) { }
		List<Ligne> lignes = sql.sql("""
				select s.cible_id, j.pseudo, s.motif
				from signalement_joueur s
				join joueur j on j.id = s.cible_id
				where s.soiree_id = ? and s.traite_le is null and not j.exclu
				order by s.cree_le asc, s.id asc
				""").param(soireeId)
				.query((rs, rowNum) -> new Ligne(
						rs.getObject("cible_id", UUID.class),
						rs.getString("pseudo"),
						rs.getString("motif")))
				.list();
		if (lignes.isEmpty()) {
			return List.of();
		}
		Map<UUID, List<Ligne>> parCible = new LinkedHashMap<>();
		for (Ligne ligne : lignes) {
			parCible.computeIfAbsent(ligne.cibleId(), k -> new ArrayList<>()).add(ligne);
		}
		List<SignalementGroupe> groupes = new ArrayList<>();
		for (var entree : parCible.entrySet()) {
			List<Ligne> duJoueur = entree.getValue();
			String pseudo = duJoueur.getFirst().pseudo();
			List<String> motifs = duJoueur.stream()
					.map(Ligne::motif)
					.filter(m -> m != null && !m.isEmpty())
					.toList();
			groupes.add(new SignalementGroupe(entree.getKey(), pseudo, duJoueur.size(), motifs));
		}
		groupes.sort((a, b) -> Integer.compare(b.nombre(), a.nombre()));
		return groupes;
	}

	private Soiree soireeActive(UUID soireeId) {
		Soiree soiree = soirees.verrouiller(soireeId)
				.orElseThrow(() -> new Refuse(404, RESSOURCE_INTROUVABLE, "Soirée introuvable.").exception());
		if (!soiree.accepteLesArrivees()) {
			throw new Refuse(409, ETAT_INCOMPATIBLE, "Cette action exige une Soirée ouverte ou en cours.").exception();
		}
		return soiree;
	}

	private Joueur joueurPresent(UUID soireeId, UUID joueurId) {
		return joueurs.findById(joueurId)
				.filter(trouve -> soireeId.equals(trouve.getSoireeId()) && !trouve.isExclu())
				.orElseThrow(() -> new Refuse(404, RESSOURCE_INTROUVABLE, "Joueur introuvable.").exception());
	}

	private static String nettoyerMotif(String motif) {
		if (motif == null) {
			return null;
		}
		String nettoye = BLANCS_AUTOUR.matcher(motif).replaceAll("");
		int longueur = nettoye.codePointCount(0, nettoye.length());
		if (longueur == 0) {
			return null;
		}
		if (longueur > LONGUEUR_MAX_MOTIF) {
			throw new Refuse(400, "REQUETE_INVALIDE", "Le motif ne doit pas dépasser 120 caractères.").exception();
		}
		return nettoye;
	}

}
