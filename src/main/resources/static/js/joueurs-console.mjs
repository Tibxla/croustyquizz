import { ouvrirDialogue } from './dialogue.mjs';

// Liste des Joueurs de la Console, avec l'Exclusion (#11). L'Exclusion est définitive : elle passe par une
// confirmation, et reste possible tant que la Soirée est ouverte ou en cours. Les lignes sont gardées d'une vue à
// l'autre pour ne pas perdre le focus ; celui d'un Joueur qui disparaît passe à la ligne suivante, ou au titre.

const ETATS_AVEC_EXCLUSION = new Set(['OUVERTE', 'EN_COURS']);

export function monterJoueursConsole(liste, dialogue, contexte, { repli } = {}) {
	const document = liste.ownerDocument;
	const titre = dialogue.querySelector('[data-titre-exclusion]');
	const annuler = dialogue.querySelector('[data-annuler-exclusion]');
	const confirmer = dialogue.querySelector('[data-confirmer-exclusion]');
	const lignes = new Map();
	const vide = document.createElement('li');
	vide.textContent = 'Aucun Joueur pour le moment.';
	let vue;
	let synchronisee = false;
	let cible;
	let envoi;

	const exclusionOuverte = () => ETATS_AVEC_EXCLUSION.has(vue?.soiree?.etat);
	const peutExclure = () => synchronisee && !envoi && exclusionOuverte();

	function ligneDe(joueur) {
		let ligne = lignes.get(joueur.id);
		if (!ligne) {
			const li = document.createElement('li');
			li.className = 'joueurs-console__ligne';
			const texte = document.createElement('span');
			const bouton = document.createElement('button');
			bouton.type = 'button';
			bouton.className = 'bouton joueurs-console__exclure';
			bouton.textContent = 'Exclure';
			bouton.setAttribute('aria-haspopup', 'dialog');
			bouton.addEventListener('click', () => demander(joueur.id, bouton));
			li.append(texte, bouton);
			ligne = { li, texte, bouton };
			lignes.set(joueur.id, ligne);
		}
		ligne.pseudo = joueur.pseudo;
		ligne.texte.textContent = `${joueur.pseudo} · ${joueur.connecte ? 'connecté' : 'déconnecté'}`;
		ligne.bouton.setAttribute('aria-label', `Exclure ${joueur.pseudo}`);
		ligne.bouton.setAttribute('aria-disabled', String(!peutExclure()));
		ligne.bouton.hidden = !exclusionOuverte();
		return ligne;
	}

	function afficherListe() {
		const focus = document.activeElement;
		const avant = [...lignes.keys()];
		const rangDuFocus = avant.findIndex(id => lignes.get(id).bouton === focus);
		const presents = new Set(vue.joueurs.map(joueur => joueur.id));
		for (const id of avant) if (!presents.has(id)) lignes.delete(id);
		const affichees = vue.joueurs.map(ligneDe);
		liste.replaceChildren(...(affichees.length ? affichees.map(ligne => ligne.li) : [vide]));
		// replaceChildren détache puis rattache les lignes gardées : leur bouton retrouve le focus qu'il avait.
		if (rangDuFocus >= 0 && focus.isConnected && document.activeElement !== focus) focus.focus();
		// Le Joueur qui avait le focus vient d'être exclu : le focus passe au suivant, sinon au titre de la liste.
		if (rangDuFocus >= 0 && !focus.isConnected) {
			const suivante = affichees[Math.min(rangDuFocus, affichees.length - 1)];
			(suivante && !suivante.bouton.hidden ? suivante.bouton : repli)?.focus();
		}
		if (dialogue.open && (!cible || !presents.has(cible.id) || !exclusionOuverte())) dialogue.close();
	}

	function actualiserBoutons() {
		for (const ligne of lignes.values()) ligne.bouton.setAttribute('aria-disabled', String(!peutExclure()));
	}

	function demander(joueurId, bouton) {
		const ligne = lignes.get(joueurId);
		if (!ligne || !peutExclure()) return;
		cible = { id: joueurId, pseudo: ligne.pseudo };
		titre.textContent = `Exclure ${ligne.pseudo} ?`;
		ouvrirDialogue(dialogue, bouton);
	}

	async function exclure() {
		if (!dialogue.open || !cible) return;
		const { id, pseudo } = cible;
		dialogue.close();
		if (!peutExclure()) return;
		const annulation = new AbortController();
		envoi = annulation;
		actualiserBoutons();
		try {
			const { statut } = await contexte.envoyer('PUT',
				`/api/soirees/${encodeURIComponent(contexte.soireeId)}/exclusions/${encodeURIComponent(id)}`, null,
				{ signal: annulation.signal, recu: `Exclusion de ${pseudo} enregistrée.` });
			// La vue suit par joueurs-modifies ; un refus ou une issue inconnue redemande une capture.
			if (!annulation.signal.aborted && statut !== 204) contexte.resynchroniser();
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
		} finally {
			if (envoi === annulation) envoi = undefined;
			if (!annulation.signal.aborted) actualiserBoutons();
		}
	}

	const fermer = () => dialogue.close();
	annuler.addEventListener('click', fermer);
	confirmer.addEventListener('click', exclure);
	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		actualiserBoutons();
	});

	return {
		afficher(nouvelleVue) {
			vue = nouvelleVue;
			afficherListe();
		},
		demonter() {
			envoi?.abort();
			desabonner();
			annuler.removeEventListener('click', fermer);
			confirmer.removeEventListener('click', exclure);
			if (dialogue.open) fermer();
		},
	};
}
