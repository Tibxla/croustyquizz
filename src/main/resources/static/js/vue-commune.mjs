const modes = { QUIZ: 'Quiz', BLIND_TEST: 'Blind test', KARAOKE: 'Karaoké', FREESTYLE: 'Freestyle' };
const etats = { PREPARATION: 'En préparation', OUVERTE: 'Ouverte', EN_COURS: 'En cours',
	EN_PAUSE: 'En pause', TERMINEE: 'Terminée', EN_ATTENTE: 'En attente' };
const pilotages = { MANUEL: 'Pilotage manuel', AUTOMATIQUE: 'Pilotage automatique', LIBRE_SERVICE: 'Libre-service' };
export const libellePilotage = pilotage => pilotages[pilotage] ?? pilotage;

const pouvoirs = { FILE_ATTENTE: 'File d’attente', MUSIQUE_ATTENTE: 'Musique d’attente', PHOTOS: 'Photos', EQUIPES: 'Équipes' };
const libellePoints = points => `${points} ${points === 1 ? 'point' : 'points'}`;
const decrireLigne = ligne => `${ligne.rang}. ${ligne.nom} · ${libellePoints(ligne.points)}`;
const maximumParMarche = 3;
const contenusDesMarches = new WeakMap();
const finsDEntree = new WeakMap();
const classeEntree = 'salle__classement--entree';
const classeMarcheEnEntree = 'salle__podium-marche--entree';

export function decrireManche(manche) {
	return `${manche.ordre + 1}. ${modes[manche.mode] ?? manche.mode} · ${etats[manche.etat] ?? manche.etat}`;
}

export const formaterNote = note => `${note} sur 5`;
export const formaterValeurMoyenne = moyenneDixiemes => (moyenneDixiemes / 10).toFixed(1).replace('.', ',');
export const formaterMoyenne = moyenneDixiemes => formaterNote(formaterValeurMoyenne(moyenneDixiemes));
export const formaterNombreVotes = nombre => nombre === 0 ? 'Aucun vote' : `${nombre} vote${nombre > 1 ? 's' : ''}`;

const listeInterpretes = new Intl.ListFormat('fr', { type: 'conjunction' });
export const decomposerEnumerationInterpretes = interpretes =>
	listeInterpretes.formatToParts(interpretes.map(interprete => interprete.pseudo));
// Énumère les pseudos des Interprètes à la française (« Alizé, Basile et Chloé »).
export const enumererInterpretes = interpretes =>
	decomposerEnumerationInterpretes(interpretes).map(({ value }) => value).join('');

const pluriel = (nombre, mot) => `${nombre} ${mot}${nombre > 1 ? 's' : ''}`;

// Palmarès du Freestyle (#74) : un Interprète des Passages à plusieurs, classé par victoires.
function decrireLigneVictoires({ rang, interprete, nombreVictoires, nombrePassages }) {
	const titre = nombreVictoires === 0 ? 'Aucune victoire' : pluriel(nombreVictoires, 'victoire');
	const votes = `${pluriel(nombrePassages, 'Passage')} à plusieurs`;
	return { numero: null, rang, titre, interpretes: interprete.pseudo, moyenne: null, votes,
		texte: `${rang === null ? '' : `${rang}. `}${interprete.pseudo} · ${titre} · ${votes}` };
}

function decrireLignePalmares(ligne) {
	if ('nombreVictoires' in ligne) return decrireLigneVictoires(ligne);
	const { numero, rang, chanson, instrumentale, interpretes, interprete, nombreVotes, moyenneDixiemes } = ligne;
	const titre = (chanson ?? instrumentale).titre;
	const position = rang === null ? `n° ${numero}` : `${rang}. n° ${numero}`;
	const participants = interpretes ?? [interprete];
	const pseudos = enumererInterpretes(participants);
	const votes = formaterNombreVotes(nombreVotes);
	const moyenne = moyenneDixiemes === null ? null : formaterValeurMoyenne(moyenneDixiemes);
	const resultat = moyenne === null ? votes : `${formaterNote(moyenne)} (${votes})`;
	return { numero, rang, titre, interpretes: pseudos, nombreInterpretes: participants.length, moyenne, votes,
		texte: `${position} · ${titre} · ${pseudos} · ${resultat}` };
}

const soireeTerminee = vue => vue.soiree.etat === 'TERMINEE';

function modeDuPalmares(vue, ecran) {
	if (soireeTerminee(vue) && (ecran === 'ecran' || vue.palmaresKaraoke != null)) return 'karaoke';
	return vue.palmaresFreestyle != null ? 'freestyle' : 'karaoke';
}

function decrirePalmares(vue, mode) {
	const lignes = mode === 'freestyle' ? vue.palmaresFreestyle : vue.palmaresKaraoke;
	return lignes?.map(decrireLignePalmares) ?? null;
}

// Le Karaoké et le Freestyle ne font marquer de points à personne : le rang n'a rien à dire pendant leurs Manches.
const MODES_SANS_POINTS = new Set(['KARAOKE', 'FREESTYLE']);

function decrireRangPersonnel(vue) {
	if (vue.soiree.format !== 'SOLO' || MODES_SANS_POINTS.has(vue.modeEnCours)) return '';
	const ligne = vue.classement.find(ligne => ligne.concurrentId === vue.joueurId);
	return ligne ? `Rang ${ligne.rang} · ${libellePoints(ligne.points)}` : '';
}

/** L'état de connexion ne prend la parole qu'en cas de coupure ; sinon, une pastille discrète (#279). */
export function decrireConnexion(etat) {
	if (etat === 'refusee') return { texte: 'Connexion refusée.', coupure: true };
	if (etat === 'indisponible') return { texte: 'Connexion indisponible', coupure: true };
	if (etat === 'coupure') return { texte: 'Connexion perdue, on se reconnecte…', coupure: true };
	return { texte: etat === 'synchronisee' ? 'En direct' : 'Connexion…', coupure: false };
}

/**
 * Lignes de la liste des Joueurs. En Format Équipe (vue.equipes présent, ADR 0015), une ligne par Équipe dans
 * l'ordre de création, « Les Croustillants (3) : Léa, Tom, Nina », puis « Sans Équipe » s'il en reste ; la Console
 * signale les Joueurs déconnectés. En Solo, une ligne par Joueur, comme avant. sansEquipeEnTete place « Sans
 * Équipe » d'abord : l'Écran de salle n'a que quatre lignes, et ce groupe est celui qu'il faut encore inviter.
 */
export function decrireJoueurs(vue, { animateur = false, sansEquipeEnTete = false } = {}) {
	const nommer = j => (animateur && !j.connecte ? `${j.pseudo} (déconnecté)` : j.pseudo);
	if (!Array.isArray(vue.equipes)) {
		return vue.joueurs.map(j => (animateur ? `${j.pseudo} · ${j.connecte ? 'connecté' : 'déconnecté'}` : j.pseudo));
	}
	const groupe = (nom, membres) => `${nom} (${membres.length})${membres.length ? ` : ${membres.map(nommer).join(', ')}` : ''}`;
	const lignes = vue.equipes.map(equipe => groupe(equipe.nom, vue.joueurs.filter(j => j.equipeId === equipe.id)));
	const connues = new Set(vue.equipes.map(equipe => equipe.id));
	const sans = vue.joueurs.filter(j => !connues.has(j.equipeId));
	if (sans.length) lignes[sansEquipeEnTete ? 'unshift' : 'push'](groupe('Sans Équipe', sans));
	return lignes;
}

/** Joueurs de l'accueil de la salle (« Déjà là ») : en Format Équipe, chacun avec son Équipe. */
export function joueursAvecEquipe(vue) {
	if (!Array.isArray(vue.equipes)) return vue.joueurs;
	const noms = new Map(vue.equipes.map(equipe => [equipe.id, equipe.nom]));
	return vue.joueurs.map(j => (noms.has(j.equipeId) ? { ...j, pseudo: `${j.pseudo} · ${noms.get(j.equipeId)}` } : j));
}

// Aucune règle de jeu ici : l'éligibilité du retardataire vient du serveur (eligiblePourMancheActive).
// Le Format et le Pilotage, comme la présence des Joueurs, ne servent qu'à l'Animateur (#279).
export function decrireVue(vue, { ecran = 'console' } = {}) {
	const animateur = ecran === 'console';
	const joueur = vue.joueurs.find(j => j.id === vue.joueurId);
	const fin = soireeTerminee(vue);
	const modePalmares = modeDuPalmares(vue, ecran);
	const palmares = decrirePalmares(vue, modePalmares);
	const titreJoueurs = `Joueurs (${vue.joueurs.length})`;
	return {
		titre: vue.soiree.titre,
		resume: !animateur ? '' : [etats[vue.soiree.etat] ?? vue.soiree.etat, vue.soiree.format === 'EQUIPE' ? 'Équipe' : 'Solo',
			libellePilotage(vue.soiree.pilotage)].join(' · '),
		fin,
		manche: fin ? 'Soirée terminée' :
			vue.mancheActive ? `${modes[vue.modeEnCours] ?? vue.modeEnCours} · Manche ${vue.mancheActive.ordre + 1} · ${etats[vue.mancheActive.etat] ?? vue.mancheActive.etat}` : 'En attente de la prochaine Manche',
		attente: !fin && vue.modeEnCours === null && palmares === null && !vue.transitionManche
			? 'La prochaine Manche s’affichera ici.' : '',
		titreJoueurs: animateur ? `${titreJoueurs} · ${vue.joueurs.filter(j => j.connecte).length} en ligne` : titreJoueurs,
		joueurs: decrireJoueurs(vue, { animateur, sansEquipeEnTete: ecran === 'ecran' }),
		classement: vue.classement.map(decrireLigne),
		palmares,
		modePalmares,
		palmaresFreestyle: animateur && fin && modePalmares === 'karaoke' ? decrirePalmares(vue, 'freestyle') : null,
		// Le Buzz ne sert qu'entre deux Manches : pendant une Manche, il se tait (#281).
		buzz: vue.dernierBuzz && !vue.modeEnCours ? `Dernier Buzz : ${vue.dernierBuzz.pseudo}` : '',
		programme: (vue.programme ?? []).map(decrireManche),
		// Lecture seule (#67) : l'écran qui attribue et retire une Délégation relève de la Console (animateur).
		delegations: (vue.delegations ?? []).map(d => `${d.pseudo} · ${d.pouvoirs.map(p => pouvoirs[p] ?? p).join(', ')}`),
		pseudo: joueur?.pseudo ?? '',
		// Le pseudo est dans l'en-tête de la Manette (#280) : la ligne personnelle ne dit que ce qui change.
		personnel: joueur ? [decrireRangPersonnel(vue), vue.mancheActive && !vue.eligiblePourMancheActive ?
			'Tu participeras à la prochaine Manche.' : '', vue.resultatPersonnel ?
			`${vue.resultatPersonnel.pointsGagnes} points à la dernière correction` : ''].filter(Boolean).join(' · ') : '',
		codeAcces: fin ? null : vue.soiree.codeAcces,
	};
}

export const decrirePalmaresDeSalle = vue => decrirePalmares(vue, modeDuPalmares(vue, 'ecran'));

// Le Palmarès du Karaoké ou du Freestyle, quand il est présent, prend la place du Classement de salle (Q24, #123),
// sauf devant le Podium final.
// Pendant une transition, le Classement passe sous l'annonce : trois lignes, et rien s'il est vide.
export function decrireClassementDeSalle(vue) {
	if (soireeTerminee(vue)) {
		const marches = [1, 2, 3]
			.map(rang => ({ rang, concurrents: vue.classement.filter(ligne => ligne.rang === rang) }))
			.filter(marche => marche.concurrents.length > 0);
		return { titre: 'Podium final', podium: true, marches };
	}
	if (vue.palmaresKaraoke != null || vue.palmaresFreestyle != null) return null;
	if (vue.mancheActive || vue.classement.length === 0) return null;
	if (vue.transitionManche) {
		return { titre: 'Classement général', podium: false, lignes: vue.classement.slice(0, 3).map(decrireLigne) };
	}
	return { titre: 'Classement général · Top 10', podium: false, lignes: vue.classement.slice(0, 10).map(decrireLigne) };
}

function creerMarche(document, rang) {
	const marche = document.createElement('li');
	marche.className = 'salle__podium-marche';
	marche.setAttribute('data-rang', rang);
	const numero = document.createElement('h3');
	numero.className = 'salle__podium-rang';
	numero.textContent = rang;
	numero.setAttribute('aria-label', `Rang ${rang}`);
	const liste = document.createElement('ul');
	liste.className = 'salle__podium-concurrents';
	liste.setAttribute('role', 'list');
	marche.append(numero, liste);
	return marche;
}

function actualiserMarche(marche, concurrents) {
	const visibles = concurrents.slice(0, maximumParMarche);
	const contenu = JSON.stringify([concurrents.length, visibles.map(({ nom, points }) => [nom, points])]);
	if (contenusDesMarches.get(marche) === contenu) return;
	contenusDesMarches.set(marche, contenu);
	marche.setAttribute('data-nombre', concurrents.length);
	const document = marche.ownerDocument;
	const lignes = visibles.map(concurrent => {
		const ligne = document.createElement('li');
		const nom = document.createElement('span');
		nom.className = 'salle__podium-nom';
		nom.textContent = concurrent.nom;
		const points = document.createElement('span');
		points.className = 'salle__podium-points';
		points.textContent = libellePoints(concurrent.points);
		ligne.append(nom, points);
		return ligne;
	});
	const restants = concurrents.length - visibles.length;
	if (restants > 0) {
		const ligne = document.createElement('li');
		ligne.className = 'salle__podium-restants';
		ligne.textContent = `et ${restants} ${restants === 1 ? 'autre' : 'autres'}`;
		lignes.push(ligne);
	}
	marche.querySelector('ul').replaceChildren(...lignes);
}

function afficherMarches(liste, marches) {
	const enPlace = new Map(Array.from(liste.children, marche => [Number(marche.getAttribute('data-rang')), marche]));
	for (const [rang, marche] of enPlace) {
		if (!marches.some(description => description.rang === rang)) marche.remove();
	}
	marches.forEach(({ rang, concurrents }, index) => {
		const marche = enPlace.get(rang) ?? creerMarche(liste.ownerDocument, rang);
		actualiserMarche(marche, concurrents);
		if (!enPlace.has(rang)) liste.insertBefore(marche, liste.children[index] ?? null);
	});
}

function lancerEntree(zone, liste) {
	if (!liste.children.length || zone.ownerDocument.defaultView?.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return;
	for (const marche of liste.children) marche.classList.add(classeMarcheEnEntree);
	zone.classList.add(classeEntree);

	function terminer() {
		zone.classList.remove(classeEntree);
		liste.removeEventListener('animationend', finirMarche);
		liste.removeEventListener('animationcancel', finirMarche);
		finsDEntree.delete(zone);
	}
	function finirMarche(evenement) {
		if (evenement.animationName !== 'entree-marche' || evenement.target.parentNode !== liste) return;
		evenement.target.classList.remove(classeMarcheEnEntree);
		if (!liste.querySelector(`.${classeMarcheEnEntree}`)) terminer();
	}
	finsDEntree.set(zone, terminer);
	liste.addEventListener('animationend', finirMarche);
	liste.addEventListener('animationcancel', finirMarche);
}

export function afficherClassementDeSalle(zone, vue, origine) {
	const classement = decrireClassementDeSalle(vue);
	const podium = classement?.podium ?? false;
	const etaitPodium = zone.classList.contains('salle__classement--podium');
	zone.hidden = classement === null;
	zone.classList.toggle('salle__classement--podium', podium);
	if (!podium) finsDEntree.get(zone)?.();
	if (!classement) return false;
	const titre = zone.querySelector('h2');
	if (titre.textContent !== classement.titre) titre.textContent = classement.titre;
	const liste = zone.querySelector('ol');
	if (podium) {
		if (!etaitPodium) liste.replaceChildren();
		afficherMarches(liste, classement.marches);
		if (!liste.querySelector(`.${classeMarcheEnEntree}`)) finsDEntree.get(zone)?.();
		if (!etaitPodium && origine?.source === 'evenement') lancerEntree(zone, liste);
	} else {
		liste.replaceChildren(...classement.lignes.map(texte => {
			const li = liste.ownerDocument.createElement('li');
			li.textContent = texte;
			return li;
		}));
	}
	liste.hidden = liste.childElementCount === 0;
	zone.querySelector('p').hidden = !liste.hidden;
	return true;
}

const nombreJoueurs = n => (n === 0 ? 'Aucun Joueur' : `${n} Joueur${n > 1 ? 's' : ''}`);

/** Ce que la barre de pilotage de la Console montre d'un coup d'œil (#282) : l'étape, le code d'accès, les Joueurs. */
export function decrireBarre(vue) {
	const { etat, codeAcces } = vue.soiree;
	const manche = vue.mancheActive;
	let mode;
	if (etat === 'TERMINEE') mode = 'Soirée terminée';
	else if (manche) mode = [modes[vue.modeEnCours] ?? vue.modeEnCours, `Manche ${manche.ordre + 1}`,
		...(manche.etat === 'EN_PAUSE' ? ['En pause'] : [])].join(' · ');
	else if (etat === 'PREPARATION') mode = 'Soirée pas encore ouverte';
	else if (etat === 'OUVERTE') mode = 'Avant le lancement';
	else mode = 'Entre deux Manches';
	const ouverte = etat === 'OUVERTE' || etat === 'EN_COURS';
	return { mode, code: ouverte ? codeAcces ?? null : null, joueurs: nombreJoueurs(vue.joueurs.length) };
}

// Transition du Pilotage Automatique (#123). Le compte à rebours se cale sur l'heure du serveur : `maintenant`
// vient de contexte.maintenantServeur(), jamais de l'horloge du téléphone.
export function decrireTransition(vue, maintenant) {
	const transition = vue.transitionManche;
	if (!transition) return null;
	const finDeSoiree = transition.modeSuivant === null;
	return {
		annonce: finDeSoiree ? 'Fin de la Soirée' : `Prochaine Manche : ${modes[transition.modeSuivant] ?? transition.modeSuivant}`,
		restantSecondes: Math.max(0, Math.ceil((Date.parse(transition.finPrevueLe) - maintenant) / 1000)),
		finDeSoiree,
	};
}

// Textes de chaque écran : l'annonce, puis le délai qui change chaque seconde.
export function libellesTransition(ecran, { annonce, restantSecondes, finDeSoiree }) {
	const delai = `dans ${restantSecondes} s`;
	if (ecran === 'console') return { annonce: `Transition : ${annonce}`, delai };
	if (ecran === 'manette') return { annonce: finDeSoiree ? 'Fin de la Soirée' : 'Prochaine Manche', delai };
	return { annonce, delai };
}
