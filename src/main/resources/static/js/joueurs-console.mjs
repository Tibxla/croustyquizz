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
		const blocs = groupes();
		const affichees = blocs.flatMap(bloc => bloc.joueurs).map(ligneDe);
		const enfants = blocs.flatMap(bloc => {
			const lignesDuBloc = bloc.joueurs.map(joueur => lignes.get(joueur.id).li);
			if (bloc.titre === null) return lignesDuBloc;
			const titreDuBloc = document.createElement('li');
			titreDuBloc.className = 'joueurs-console__equipe';
			titreDuBloc.textContent = `${bloc.titre} (${bloc.joueurs.length})`;
			return [titreDuBloc, ...lignesDuBloc];
		});
		liste.replaceChildren(...(vue.joueurs.length || blocs.some(bloc => bloc.titre !== null) ? enfants : [vide]));
		// replaceChildren détache puis rattache les lignes gardées : leur bouton retrouve le focus qu'il avait.
		if (rangDuFocus >= 0 && focus.isConnected && document.activeElement !== focus) focus.focus();
		// Le Joueur qui avait le focus vient d'être exclu : le focus passe au suivant, sinon au titre de la liste.
		if (rangDuFocus >= 0 && !focus.isConnected) {
			const suivante = affichees[Math.min(rangDuFocus, affichees.length - 1)];
			(suivante && !suivante.bouton.hidden ? suivante.bouton : repli)?.focus();
		}
		if (dialogue.open && (!cible || !presents.has(cible.id) || !exclusionOuverte())) dialogue.close();
	}

	/**
	 * En Format Équipe (#342, ADR 0015), les Joueurs se groupent sous le nom de leur Équipe, dans l'ordre de création,
	 * puis « Sans Équipe » ; en Solo, un seul bloc sans titre.
	 */
	function groupes() {
		if (!Array.isArray(vue.equipes)) return [{ titre: null, joueurs: vue.joueurs }];
		const connues = new Set(vue.equipes.map(equipe => equipe.id));
		const blocs = vue.equipes.map(equipe => ({
			titre: equipe.nom, joueurs: vue.joueurs.filter(joueur => joueur.equipeId === equipe.id),
		}));
		const sans = vue.joueurs.filter(joueur => !connues.has(joueur.equipeId));
		if (sans.length) blocs.push({ titre: 'Sans Équipe', joueurs: sans });
		return blocs;
	}

	function actualiserBoutons() {
		for (const ligne of lignes.values()) ligne.bouton.setAttribute('aria-disabled', String(!peutExclure()));
	}

	// Seul propriétaire du dialogue : la liste des Joueurs et le panneau des Signalements passent par ici.
	function demanderExclusion(joueurId, pseudo, declencheur) {
		if (!peutExclure() || !vue?.joueurs?.some(joueur => joueur.id === joueurId)) return;
		cible = { id: joueurId, pseudo };
		titre.textContent = `Exclure ${pseudo} ?`;
		ouvrirDialogue(dialogue, declencheur);
	}

	function demander(joueurId, bouton) {
		const ligne = lignes.get(joueurId);
		if (ligne) demanderExclusion(joueurId, ligne.pseudo, bouton);
	}

	async function exclure() {
		if (!dialogue.open || !cible) return;
		const { id, pseudo } = cible;
		cible = undefined;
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
	// Toute fermeture (annulation, Échap, vue) oublie la cible : une confirmation ne vise jamais un ancien Joueur.
	const oublierLaCible = () => { cible = undefined; };
	dialogue.addEventListener('close', oublierLaCible);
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
		demanderExclusion,
		demonter() {
			envoi?.abort();
			desabonner();
			dialogue.removeEventListener('close', oublierLaCible);
			annuler.removeEventListener('click', fermer);
			confirmer.removeEventListener('click', exclure);
			if (dialogue.open) fermer();
		},
	};
}
