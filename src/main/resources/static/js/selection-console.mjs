import { ouvrirDialogue } from './dialogue.mjs';
import { creerUuid } from './uuid.mjs';

/** Une Sélection composée compte au plus 50 Morceaux (ADR 0009, point 1, #295). */
export const SELECTION_MAX = 50;

/** Échange deux Morceaux voisins ; rend une copie, ou la liste telle quelle si le déplacement sort des bornes. */
export function deplacer(ids, index, decalage) {
	const cible = index + decalage;
	if (cible < 0 || cible >= ids.length) return [...ids];
	const copie = [...ids];
	[copie[index], copie[cible]] = [copie[cible], copie[index]];
	return copie;
}

/** Mélange de Fisher-Yates : l'ordre affiché après l'envoi est celui qui sera joué. */
export function melanger(ids, aleatoire = Math.random) {
	const copie = [...ids];
	for (let i = copie.length - 1; i > 0; i--) {
		const j = Math.floor(aleatoire() * (i + 1));
		[copie[i], copie[j]] = [copie[j], copie[i]];
	}
	return copie;
}

const decrire = morceau => `${morceau.titre} — ${morceau.artiste}`;

/**
 * Dialogue « Composer la Sélection » d'une Manche de Blind test : recherche dans le catalogue, puis remplacement de la
 * Sélection d'un bloc à chaque ajout, retrait, déplacement ou mélange. Il annonce lui-même ses envois, près de l'action.
 */
export function monterSelection(conteneur, contexte, { aleatoire = Math.random } = {}) {
	const document = conteneur.ownerDocument;
	const e = (balise, classe = '', texte = '') => {
		const element = document.createElement(balise);
		if (classe) element.className = classe;
		if (texte) element.textContent = texte;
		return element;
	};
	const bouton = (texte, classe = 'bouton') => {
		const element = e('button', classe, texte);
		element.type = 'button';
		return element;
	};

	const dialogue = e('dialog', 'dialogue selection');
	dialogue.setAttribute('aria-labelledby', 'titre-selection');
	dialogue.setAttribute('data-dialogue-selection', '');
	const titre = e('h2', '', 'Composer la Sélection');
	titre.id = 'titre-selection';
	const formulaire = e('form', 'selection__recherche');
	formulaire.setAttribute('role', 'search');
	const champ = e('div', 'champ');
	const label = e('label', '', 'Titre ou artiste');
	label.setAttribute('for', 'recherche-morceau');
	const saisie = e('input');
	saisie.id = 'recherche-morceau';
	saisie.type = 'search';
	saisie.setAttribute('maxlength', '120');
	saisie.setAttribute('autocomplete', 'off');
	saisie.setAttribute('data-recherche-morceau', '');
	champ.append(label, saisie);
	const chercher = e('button', 'bouton', 'Chercher');
	chercher.type = 'submit';
	formulaire.append(champ, chercher);
	const statut = e('p', 'selection__statut');
	statut.setAttribute('role', 'status');
	statut.setAttribute('data-selection-statut', '');
	const resultats = e('ul', 'commun__liste selection__liste');
	resultats.setAttribute('aria-label', 'Résultats du catalogue');
	resultats.setAttribute('data-resultats-selection', '');
	const titreSelection = e('h3', '', 'Sélection');
	const morceauxChoisis = e('ol', 'commun__liste selection__liste');
	morceauxChoisis.setAttribute('role', 'list');
	morceauxChoisis.setAttribute('aria-label', 'Morceaux de la Sélection, dans l’ordre de jeu');
	morceauxChoisis.setAttribute('data-morceaux-selection', '');
	const vide = e('p', 'console__note', 'Aucun Morceau : cherche un titre ou un artiste, puis ajoute-le.');
	const actions = e('div', 'pilotage__confirmation');
	const relire = bouton('Relire la Sélection');
	relire.setAttribute('data-relire-selection', '');
	relire.hidden = true;
	const melange = bouton('Mélanger');
	melange.setAttribute('data-melanger-selection', '');
	const fermer = bouton('Fermer', 'bouton bouton--action');
	fermer.setAttribute('data-fermer-selection', '');
	actions.append(relire, melange, fermer);
	dialogue.append(titre, formulaire, statut, resultats, titreSelection, morceauxChoisis, vide, actions);
	conteneur.append(dialogue);

	let route;
	let morceaux = [];
	let trouves = [];
	let rechercheCourante;
	// La lecture de la Sélection et la recherche ont chacune leur annulation : l'une n'interrompt jamais l'autre.
	let chargement;
	let recherche;
	let envoi;
	// Version de la Sélection lue avec succès. Tant qu'elle manque, rien ne part : un remplacement depuis une liste vide
	// ou périmée effacerait les Morceaux déjà composés.
	let version = null;

	const ids = () => morceaux.map(morceau => morceau.idDeezer);
	const annoncer = texte => { statut.textContent = texte; };
	const occupe = () => Boolean(envoi) || !route || version === null;

	/**
	 * Un envoi en cours grise les boutons sans les désactiver, pour que celui qui a le focus le garde. Seul un geste
	 * impossible (hors bornes, déjà ajouté, Sélection pleine) désactive le bouton.
	 */
	function etat(element, impossible) {
		element.disabled = impossible;
		if (!impossible && occupe()) element.setAttribute('aria-disabled', 'true');
		else element.removeAttribute('aria-disabled');
	}

	/** Le bouton qui a le focus dans une des deux listes, avant qu'elles soient redessinées. */
	function memoriserFocus() {
		const actif = document.activeElement;
		for (const liste of [resultats, morceauxChoisis]) {
			if (!actif || !liste.contains(actif)) continue;
			return { liste, cle: actif.getAttribute('data-cle'), morceau: actif.getAttribute('data-morceau'),
				index: [...liste.querySelectorAll('button')].indexOf(actif) };
		}
		return null;
	}

	/** Rend le focus au même geste sur le même Morceau, sinon à un autre geste du Morceau, sinon au voisin le plus proche. */
	function rendreFocus(memoire) {
		if (!memoire) return;
		const boutons = [...memoire.liste.querySelectorAll('button')];
		const candidats = [
			boutons.find(b => b.getAttribute('data-cle') === memoire.cle),
			...boutons.filter(b => memoire.morceau && b.getAttribute('data-morceau') === memoire.morceau),
			...boutons.slice(Math.max(memoire.index, 0)), ...boutons.slice(0, Math.max(memoire.index, 0)).reverse(),
		];
		const cible = candidats.find(b => b && !b.disabled) ?? saisie;
		if (document.activeElement !== cible) cible.focus();
	}

	function dessiner() {
		const memoire = memoriserFocus();
		const choisis = new Set(ids());
		const plein = morceaux.length >= SELECTION_MAX;
		resultats.replaceChildren(...trouves.map(morceau => {
			const li = e('li', 'selection__ligne');
			li.append(e('span', '', decrire(morceau)));
			const ajouter = bouton(choisis.has(morceau.idDeezer) ? 'Ajouté' : 'Ajouter');
			etat(ajouter, plein || choisis.has(morceau.idDeezer));
			ajouter.setAttribute('aria-label', `Ajouter ${decrire(morceau)}`);
			ajouter.setAttribute('data-ajouter-morceau', String(morceau.idDeezer));
			ajouter.setAttribute('data-cle', `ajouter:${morceau.idDeezer}`);
			ajouter.addEventListener('click', () => composer([...ids(), morceau.idDeezer], `${morceau.titre} ajouté.`));
			li.append(ajouter);
			return li;
		}));
		morceauxChoisis.replaceChildren(...morceaux.map((morceau, index) => {
			const li = e('li', 'selection__ligne');
			li.append(e('span', '', `${index + 1}. ${decrire(morceau)}`));
			const commandes = e('div', 'programme__commandes');
			for (const [libelle, decalage] of [['Monter', -1], ['Descendre', 1], ['Retirer', 0]]) {
				const action = bouton(libelle);
				const geste = libelle.toLowerCase();
				action.setAttribute('aria-label', `${libelle} ${decrire(morceau)}`);
				action.setAttribute('data-action-selection', geste);
				action.setAttribute('data-morceau', String(morceau.idDeezer));
				action.setAttribute('data-cle', `${geste}:${morceau.idDeezer}`);
				const position = index + decalage;
				etat(action, position < 0 || position >= morceaux.length);
				action.addEventListener('click', () => {
					const suivants = decalage ? deplacer(ids(), index, decalage)
						: ids().filter(id => id !== morceau.idDeezer);
					composer(suivants, decalage ? 'Ordre enregistré.' : `${morceau.titre} retiré.`);
				});
				commandes.append(action);
			}
			li.append(commandes);
			return li;
		}));
		titreSelection.textContent = `Sélection · ${morceaux.length} / ${SELECTION_MAX}`;
		vide.hidden = morceaux.length > 0 || version === null;
		etat(melange, morceaux.length < 2);
		relire.hidden = !route || version !== null || Boolean(chargement);
		chercher.disabled = !route;
		rendreFocus(memoire);
	}

	async function charger() {
		chargement?.abort();
		const annulation = new AbortController();
		chargement = annulation;
		version = null;
		annoncer('Chargement de la Sélection…');
		dessiner();
		try {
			const { statut: code, corps } = await contexte.envoyer('GET', `${route}/selection`, undefined,
				{ signal: annulation.signal, annoncer: false });
			if (annulation.signal.aborted) return;
			if (code === 200) {
				morceaux = corps.morceaux;
				version = corps.version;
				annoncer('');
			} else {
				annoncer(corps?.detail ?? 'La Sélection ne se charge pas.');
			}
		} catch {
			if (annulation.signal.aborted) return;
			annoncer('La Sélection ne se charge pas : vérifie la connexion, puis relis-la.');
		} finally {
			if (chargement === annulation) chargement = undefined;
		}
		dessiner();
	}

	async function rechercher(evenement) {
		evenement.preventDefault();
		if (!route) return;
		const texte = saisie.value.trim();
		if (!texte) {
			annoncer('Tape un titre ou un artiste.');
			saisie.focus();
			return;
		}
		recherche?.abort();
		const annulation = new AbortController();
		recherche = annulation;
		const rechercheId = creerUuid();
		rechercheCourante = rechercheId;
		annoncer('Recherche en cours…');
		try {
			const { statut: code, corps } = await contexte.envoyer('GET', `${route}/catalogue?recherche=${encodeURIComponent(texte)}`
				+ `&rechercheId=${rechercheId}`, undefined, { signal: annulation.signal, annoncer: false });
			// Une réponse tardive d'une recherche remplacée est ignorée.
			if (annulation.signal.aborted || rechercheCourante !== rechercheId) return;
			if (code === 200 && corps.rechercheId === rechercheId) {
				trouves = corps.morceaux;
				annoncer(trouves.length ? `${trouves.length} Morceau${trouves.length > 1 ? 'x' : ''} trouvé${trouves.length > 1 ? 's' : ''}.`
					: 'Aucun Morceau avec un extrait ne correspond.');
			} else if (code !== 200) {
				annoncer(corps?.detail ?? 'La recherche n’a pas abouti.');
			}
		} catch {
			if (!annulation.signal.aborted) annoncer('La recherche n’a pas abouti : vérifie la connexion.');
		} finally {
			if (recherche === annulation) recherche = undefined;
		}
		dessiner();
	}

	async function composer(idsDeezer, confirmation) {
		if (occupe()) return;
		const annulation = new AbortController();
		envoi = annulation;
		annoncer('Enregistrement…');
		dessiner();
		let aRelire = false;
		try {
			const { statut: code, corps } = await contexte.envoyer('PUT', `${route}/selection`, { version, idsDeezer },
				{ signal: annulation.signal, annoncer: false });
			if (annulation.signal.aborted) return;
			if (code === 200) {
				morceaux = corps.morceaux;
				version = corps.version;
				annoncer(confirmation);
			} else if (corps?.code === 'COMMANDE_PERIMEE') {
				// La Sélection a changé ailleurs (autre onglet) : la relire avant tout nouveau geste.
				aRelire = true;
			} else {
				annoncer(corps?.detail ?? 'La Sélection n’a pas changé.');
			}
		} catch {
			if (annulation.signal.aborted) return;
			// Sans réponse, rien ne dit si la Sélection a changé : la relire, sans renvoyer la commande.
			aRelire = true;
		} finally {
			if (envoi === annulation) envoi = undefined;
		}
		if (!aRelire) {
			dessiner();
			return;
		}
		await charger();
		if (version !== null) annoncer('La Sélection a pu changer : la voici relue. Vérifie-la avant de continuer.');
	}

	function arreter() {
		chargement?.abort();
		recherche?.abort();
		envoi?.abort();
		chargement = undefined;
		recherche = undefined;
		envoi = undefined;
		route = undefined;
		version = null;
	}

	formulaire.addEventListener('submit', rechercher);
	relire.addEventListener('click', () => { if (route && !chargement) void charger(); });
	melange.addEventListener('click', () => composer(melanger(ids(), aleatoire), 'Sélection mélangée : voici l’ordre de jeu.'));
	fermer.addEventListener('click', () => dialogue.close());
	dialogue.addEventListener('close', arreter);

	return {
		ouvrir(mancheId, declencheur) {
			arreter();
			route = `/api/soirees/${contexte.soireeId}/manches/${mancheId}`;
			morceaux = [];
			trouves = [];
			saisie.value = '';
			annoncer('');
			ouvrirDialogue(dialogue, declencheur);
			void charger();
		},
		demonter() {
			arreter();
			if (dialogue.open) dialogue.close();
			dialogue.remove();
		},
	};
}
