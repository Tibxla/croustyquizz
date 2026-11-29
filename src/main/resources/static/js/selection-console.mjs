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
	const melange = bouton('Mélanger');
	melange.setAttribute('data-melanger-selection', '');
	const fermer = bouton('Fermer', 'bouton bouton--action');
	fermer.setAttribute('data-fermer-selection', '');
	actions.append(melange, fermer);
	dialogue.append(titre, formulaire, statut, resultats, titreSelection, morceauxChoisis, vide, actions);
	conteneur.append(dialogue);

	let route;
	let morceaux = [];
	let trouves = [];
	let rechercheCourante;
	let lecture;
	let envoi;

	const ids = () => morceaux.map(morceau => morceau.idDeezer);
	const annoncer = texte => { statut.textContent = texte; };
	const occupe = () => Boolean(envoi) || !route;

	function dessiner() {
		const choisis = new Set(ids());
		const plein = morceaux.length >= SELECTION_MAX;
		resultats.replaceChildren(...trouves.map(morceau => {
			const li = e('li', 'selection__ligne');
			li.append(e('span', '', decrire(morceau)));
			const ajouter = bouton(choisis.has(morceau.idDeezer) ? 'Ajouté' : 'Ajouter');
			ajouter.disabled = occupe() || plein || choisis.has(morceau.idDeezer);
			ajouter.setAttribute('aria-label', `Ajouter ${decrire(morceau)}`);
			ajouter.setAttribute('data-ajouter-morceau', String(morceau.idDeezer));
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
				action.setAttribute('aria-label', `${libelle} ${decrire(morceau)}`);
				action.setAttribute('data-action-selection', libelle.toLowerCase());
				action.setAttribute('data-morceau', String(morceau.idDeezer));
				const position = index + decalage;
				action.disabled = occupe() || position < 0 || position >= morceaux.length;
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
		vide.hidden = morceaux.length > 0;
		melange.disabled = occupe() || morceaux.length < 2;
		chercher.disabled = !route;
	}

	async function charger() {
		const annulation = new AbortController();
		lecture = annulation;
		annoncer('Chargement de la Sélection…');
		try {
			const { statut: code, corps } = await contexte.envoyer('GET', `${route}/selection`, undefined,
				{ signal: annulation.signal, annoncer: false });
			if (annulation.signal.aborted) return;
			if (code === 200) {
				morceaux = corps.morceaux;
				annoncer('');
			} else {
				annoncer(corps?.detail ?? 'La Sélection ne se charge pas.');
			}
		} catch {
			if (!annulation.signal.aborted) annoncer('La Sélection ne se charge pas : vérifie la connexion.');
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
		lecture?.abort();
		const annulation = new AbortController();
		lecture = annulation;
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
		}
		dessiner();
	}

	async function composer(idsDeezer, confirmation) {
		if (occupe()) return;
		const annulation = new AbortController();
		envoi = annulation;
		annoncer('Enregistrement…');
		dessiner();
		try {
			const { statut: code, corps } = await contexte.envoyer('PUT', `${route}/selection`, { idsDeezer },
				{ signal: annulation.signal, annoncer: false });
			if (annulation.signal.aborted) return;
			if (code === 200) {
				morceaux = corps.morceaux;
				annoncer(confirmation);
			} else {
				annoncer(corps?.detail ?? 'La Sélection n’a pas changé.');
			}
		} catch {
			if (annulation.signal.aborted) return;
			// Sans réponse, rien ne dit si la Sélection a changé : la relire, sans renvoyer la commande.
			annoncer('Confirmation inconnue : la Sélection est relue.');
			envoi = undefined;
			await charger();
			return;
		} finally {
			if (envoi === annulation) envoi = undefined;
		}
		dessiner();
	}

	function arreter() {
		lecture?.abort();
		envoi?.abort();
		lecture = undefined;
		envoi = undefined;
		route = undefined;
	}

	formulaire.addEventListener('submit', rechercher);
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
			dessiner();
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
