import { creerSocle, ecrire, rendreParties, textePhase } from './commun.mjs';
import { creerAudioExtrait, creerLecteurExtrait } from './lecteur-extrait.mjs';
import { extraitRestantMs, formaterSecondes, nommerArtistes, tempsRestantMs, texteArbitrage, texteNumero }
	from './logique.mjs';

/** Événements qui animent leur élément ; une capture restaure le même état sans rien rejouer. */
const ANIMATIONS = { 'buzz-recu': 'main', 'proposition-jugee': 'parties', 'morceau-revele': 'revelation',
	'morceau-saute': 'annonce', 'verdict-renverse': 'arbitrage' };

export function monter(zones, contexte) {
	const document = zones.principale.ownerDocument;
	return creerEcranBlindTest(zones, contexte, {
		audio: creerAudioExtrait(document), verrous: document.defaultView.navigator.locks,
	});
}

/**
 * Écran de salle du Blind test : l'extrait joué par une seule fenêtre, qui a la main, les parties trouvées et la
 * Révélation. Le son passe par la coquille, qui fait taire la Musique d'attente pendant la Manche.
 */
export function creerEcranBlindTest(zones, contexte, { audio, verrous, intervalle }) {
	const socle = creerSocle(zones, contexte, { classe: 'blindtest--salle', intervalle });
	const { e } = socle;
	const numero = e('p', 'blindtest__numero chiffres');
	const phase = e('h2', 'blindtest__phase');
	const main = e('p', 'blindtest__main');
	const temps = e('p', 'blindtest__temps chiffres');
	const revelation = e('figure', 'blindtest__revelation');
	const pochette = e('img', 'blindtest__pochette');
	const legende = e('figcaption');
	const revelationTitre = e('p', 'blindtest__revele-titre'), revelationArtiste = e('p', 'blindtest__revele-artiste');
	legende.append(revelationTitre, revelationArtiste);
	revelation.append(pochette, legende);
	// ADR 0009, point 14 : un Morceau sans extrait est sauté, et la salle le dit brièvement.
	const annonce = e('p', 'blindtest__annonce', 'Extrait indisponible : ce Morceau est sauté.');
	annonce.hidden = true;
	// ADR 0009, point 15 : le dernier verdict renversé par l'Animateur, jusqu'au Morceau suivant.
	const arbitrage = e('p', 'blindtest__arbitrage');
	arbitrage.setAttribute('role', 'status');
	arbitrage.hidden = true;
	socle.principale.append(numero, phase, annonce, arbitrage, main, temps, revelation);

	const titreParties = e('h2', '', 'Trouvé');
	const parties = e('ul', 'blindtest__parties');
	(socle.laterale ?? socle.principale).append(titreParties, parties);

	const audioSalle = contexte.audioSalle;
	let bloc, detruit = false, etapeSautee, sonActif = audioSalle?.etat().sonDebloque ?? true;
	const signaler = incident => audioSalle?.signalerIncidentManche?.(incident);
	const lecteur = creerLecteurExtrait({ audio, verrous,
		signalerSonDeManche: actif => contexte.signalerSonDeManche(actif),
		sonActive: () => sonActif,
		maintenantServeur: () => contexte.maintenantServeur(),
		surBlocage: () => audioSalle?.signalerBlocage(), surIllisible: () => signaler('EXTRAIT_ILLISIBLE'),
		surLecture: () => signaler(null) });
	const retirerAudio = audioSalle?.surChangement(({ sonDebloque }) => {
		if (sonActif === sonDebloque) return;
		sonActif = sonDebloque;
		void lecteur.relancer();
	});

	function rafraichirTemps() {
		if (!bloc) return;
		const maintenant = contexte.maintenantServeur();
		if (bloc.phase === 'EXTRAIT') ecrire(temps, formaterSecondes(extraitRestantMs(bloc.lecture, maintenant)));
		else if (bloc.phase === 'PROPOSITION') ecrire(temps, formaterSecondes(tempsRestantMs(bloc.main, maintenant)));
	}

	function animer(element, nom, origine) {
		const actif = origine?.source === 'evenement' && ANIMATIONS[origine.type] === nom;
		element.classList.toggle('blindtest--arrivee', actif);
	}

	function rendre(origine) {
		ecrire(numero, texteNumero(bloc));
		ecrire(phase, bloc.etat === 'EN_PAUSE' ? 'Pause' : textePhase(bloc));
		// Le saut n'est connu que par son événement : l'annonce reste pendant la préparation du Morceau suivant.
		if (origine?.source === 'evenement' && origine.type === 'morceau-saute') etapeSautee = bloc.etapeId;
		annonce.hidden = etapeSautee !== bloc.etapeId || bloc.phase !== 'PREPARATION';
		animer(annonce, 'annonce', origine);
		ecrire(arbitrage, texteArbitrage(bloc.arbitrage));
		arbitrage.hidden = !bloc.arbitrage;
		animer(arbitrage, 'arbitrage', origine);
		main.hidden = bloc.phase !== 'PROPOSITION';
		ecrire(main, bloc.main ? `${bloc.main.pseudo} a la main` : '');
		animer(main, 'main', origine);
		temps.hidden = bloc.phase !== 'EXTRAIT' && bloc.phase !== 'PROPOSITION';
		rafraichirTemps();
		const nouvelles = rendreParties(socle, parties, bloc.partiesTrouvees, bloc.artistesRestants);
		titreParties.hidden = parties.hidden;
		// Une capture retire l'animation en cours ; une vue sans nouvelle partie ne la relance pas.
		if (nouvelles || origine?.source !== 'evenement') animer(parties, 'parties', origine);
		revelation.hidden = !bloc.revelation;
		if (bloc.revelation) {
			ecrire(revelationTitre, bloc.revelation.titre);
			ecrire(revelationArtiste, nommerArtistes(bloc.revelation));
			const lien = bloc.revelation.pochette;
			pochette.hidden = !lien;
			if (lien && pochette.getAttribute('src') !== lien) pochette.setAttribute('src', lien);
			pochette.setAttribute('alt', `Pochette de ${bloc.revelation.titre}`);
		}
		animer(revelation, 'revelation', origine);
		const decompte = bloc.etat === 'EN_COURS' && (bloc.phase === 'PROPOSITION'
			|| (bloc.phase === 'EXTRAIT' && bloc.lecture?.etat === 'EN_LECTURE'));
		socle.animer(decompte, rafraichirTemps);
	}

	return {
		afficher(vue, origine) {
			if (detruit) return;
			if (bloc?.etapeId !== vue.blindtest.etapeId) signaler(null);
			bloc = vue.blindtest;
			rendre(origine);
			void lecteur.suivre(bloc);
		},
		demonter() {
			if (detruit) return;
			detruit = true;
			lecteur.detruire();
			retirerAudio?.();
			signaler(null);
			socle.detruire();
		},
	};
}
