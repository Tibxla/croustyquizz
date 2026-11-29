const modes = { QUIZ: 'Quiz', BLIND_TEST: 'Blind test', KARAOKE: 'Karaoké', FREESTYLE: 'Freestyle' };
const etats = { PREPARATION: 'En préparation', OUVERTE: 'Ouverte', EN_COURS: 'En cours',
	EN_PAUSE: 'En pause', TERMINEE: 'Terminée', EN_ATTENTE: 'En attente' };
const pilotages = { MANUEL: 'Pilotage manuel', AUTOMATIQUE: 'Pilotage automatique', LIBRE_SERVICE: 'Libre-service' };
export const libellePilotage = pilotage => pilotages[pilotage] ?? pilotage;

const pouvoirs = { FILE_ATTENTE: 'File d’attente', MUSIQUE_ATTENTE: 'Musique d’attente', PHOTOS: 'Photos' };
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

const decrirePalmares = vue => (vue.palmaresFreestyle ?? vue.palmaresKaraoke)?.map(decrireLignePalmares) ?? null;

function decrireRangPersonnel(vue) {
	if (vue.soiree.format !== 'SOLO') return '';
	const ligne = vue.classement.find(ligne => ligne.concurrentId === vue.joueurId);
	return ligne ? `Rang ${ligne.rang} · ${libellePoints(ligne.points)}` : 'Non classé · 0 point';
}

// Aucune règle de jeu ici : l'éligibilité du retardataire vient du serveur (eligiblePourMancheActive).
export function decrireVue(vue) {
	const joueur = vue.joueurs.find(j => j.id === vue.joueurId);
	const terminee = vue.soiree.etat === 'TERMINEE';
	const palmares = decrirePalmares(vue);
	return {
		titre: vue.soiree.titre,
		resume: [etats[vue.soiree.etat] ?? vue.soiree.etat, vue.soiree.format === 'EQUIPE' ? 'Équipe' : 'Solo',
			libellePilotage(vue.soiree.pilotage)].join(' · '),
		manche: terminee ? 'Soirée terminée' :
			vue.mancheActive ? `${modes[vue.modeEnCours] ?? vue.modeEnCours} · Manche ${vue.mancheActive.ordre + 1} · ${etats[vue.mancheActive.etat] ?? vue.mancheActive.etat}` : 'En attente de la prochaine Manche',
		attente: !terminee && vue.modeEnCours === null && palmares === null && !vue.transitionManche
			? 'La prochaine Manche s’affichera ici.' : '',
		titreJoueurs: `Joueurs (${vue.joueurs.length}) · ${vue.joueurs.filter(j => j.connecte).length} en ligne`,
		joueurs: vue.joueurs.map(j => `${j.pseudo} · ${j.connecte ? 'connecté' : 'déconnecté'}`),
		classement: vue.classement.map(decrireLigne),
		palmares,
		buzz: vue.dernierBuzz ? `Dernier Buzz : ${vue.dernierBuzz.pseudo}` : 'Aucun Buzz reçu',
		programme: (vue.programme ?? []).map(decrireManche),
		// Lecture seule (#67) : l'écran qui attribue et retire une Délégation relève de la Console (animateur).
		delegations: (vue.delegations ?? []).map(d => `${d.pseudo} · ${d.pouvoirs.map(p => pouvoirs[p] ?? p).join(', ')}`),
		personnel: joueur ? [joueur.pseudo, decrireRangPersonnel(vue), vue.mancheActive && !vue.eligiblePourMancheActive ?
			'Tu participeras à la prochaine Manche.' : '', vue.resultatPersonnel ?
			`${vue.resultatPersonnel.pointsGagnes} points à la dernière correction` : ''].filter(Boolean).join(' · ') : '',
		codeAcces: terminee ? null : vue.soiree.codeAcces,
	};
}

// Sur la salle, le Podium final de la Soirée terminée passe avant le Palmarès (#224) ; la Console garde le Palmarès.
const podiumFinal = vue => vue.soiree.etat === 'TERMINEE';
export const decrirePalmaresDeSalle = vue => podiumFinal(vue) ? null : decrirePalmares(vue);

// Le Palmarès du Karaoké ou du Freestyle, quand il est présent, prend la place du Classement de salle (Q24, #123),
// sauf devant le Podium final.
// Pendant une transition, le Classement passe sous l'annonce : trois lignes, et rien s'il est vide.
export function decrireClassementDeSalle(vue) {
	if (podiumFinal(vue)) {
		const marches = [1, 2, 3]
			.map(rang => ({ rang, concurrents: vue.classement.filter(ligne => ligne.rang === rang) }))
			.filter(marche => marche.concurrents.length > 0);
		return { titre: 'Podium final', podium: true, marches };
	}
	if (vue.palmaresKaraoke != null || vue.palmaresFreestyle != null) return null;
	if (vue.transitionManche) {
		if (vue.classement.length === 0) return null;
		return { titre: 'Classement général', podium: false, lignes: vue.classement.slice(0, 3).map(decrireLigne) };
	}
	if (vue.mancheActive || (vue.soiree.etat !== 'EN_COURS' && vue.classement.length === 0)) return null;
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
