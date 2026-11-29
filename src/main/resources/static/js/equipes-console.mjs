import { nouvelleCle } from './api.js';
import { ouvrirDialogue } from './dialogue.mjs';

// Équipes de la Console, en Format Équipe (#343, ADR 0015) : le réglage « qui crée les Équipes », la création par
// l'Animateur et la modération de chaque Équipe (renommer, supprimer après confirmation). La liste vient de la vue :
// un envoi accepté n'anticipe rien, la vue joueurs-modifies suit. Sur la Manette d'un Joueur délégué EQUIPES, le
// même panneau sert sans réglage (réservé à l'Animateur) : visible(vue) dit quand il apparaît.

const REGLAGE_MODIFIABLE = new Set(['PREPARATION', 'OUVERTE']);

export function monterEquipesConsole(zone, dialogue, contexte, { visible = () => true } = {}) {
	const document = zone.ownerDocument;
	const route = `/api/soirees/${encodeURIComponent(contexte.soireeId)}`;
	const cycle = new AbortController();
	const { signal } = cycle;
	const reglage = zone.querySelector('[data-reglage-equipes]');
	const liste = zone.querySelector('[data-liste-equipes]');
	const formulaire = zone.querySelector('[data-creer-equipe]');
	const nom = formulaire.querySelector('input');
	const titreSuppression = dialogue.querySelector('[data-titre-suppression-equipe]');
	const confirmer = dialogue.querySelector('[data-confirmer-suppression-equipe]');
	const annuler = dialogue.querySelector('[data-annuler-suppression-equipe]');
	const lignes = new Map();
	let vue;
	let synchronisee = false;
	let envoi;
	let aSupprimer;
	// Préparation dédupliquée par Idempotency-Key : la même clé repart tant que le même nom n'a pas abouti.
	let preparation;
	zone.hidden = true;

	const enEquipe = () => vue?.soiree?.format === 'EQUIPE' && Array.isArray(vue.equipes) && visible(vue);
	const gerable = () => enEquipe() && vue.soiree.etat !== 'TERMINEE';
	const peutEnvoyer = () => synchronisee && !envoi && gerable();

	async function envoyer(methode, chemin, corps, recu, entetes) {
		if (!peutEnvoyer()) return null;
		const annulation = new AbortController();
		envoi = annulation;
		actualiser();
		try {
			const reponse = await contexte.envoyer(methode, chemin, corps,
				{ signal: annulation.signal, recu, ...(entetes ? { entetes } : {}) });
			if (!annulation.signal.aborted && reponse.statut >= 400) contexte.resynchroniser();
			return reponse;
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
			return null;
		} finally {
			if (envoi === annulation) envoi = undefined;
			if (!annulation.signal.aborted) actualiser();
		}
	}

	function ligneDe(equipe) {
		let ligne = lignes.get(equipe.id);
		if (!ligne) {
			const li = document.createElement('li');
			li.className = 'equipes-console__ligne';
			const texte = document.createElement('span');
			const renommer = document.createElement('button');
			renommer.type = 'button';
			renommer.className = 'bouton';
			renommer.textContent = 'Renommer';
			const supprimer = document.createElement('button');
			supprimer.type = 'button';
			supprimer.className = 'bouton';
			supprimer.textContent = 'Supprimer';
			supprimer.setAttribute('aria-haspopup', 'dialog');
			const edition = document.createElement('form');
			edition.className = 'equipes-console__edition';
			edition.hidden = true;
			const champ = document.createElement('input');
			champ.setAttribute('maxlength', '30');
			champ.setAttribute('autocomplete', 'off');
			const enregistrer = document.createElement('button');
			enregistrer.type = 'submit';
			enregistrer.className = 'bouton';
			enregistrer.textContent = 'Enregistrer';
			const abandonner = document.createElement('button');
			abandonner.type = 'button';
			abandonner.className = 'bouton';
			abandonner.textContent = 'Annuler';
			edition.append(champ, enregistrer, abandonner);
			li.append(texte, renommer, supprimer, edition);
			ligne = { id: equipe.id, li, texte, renommer, supprimer, edition, champ };
			const fermerEdition = () => {
				edition.hidden = true;
				renommer.hidden = false;
				renommer.focus();
			};
			renommer.addEventListener('click', () => {
				if (!peutEnvoyer()) return;
				champ.value = ligne.nom;
				champ.setAttribute('aria-label', `Nouveau nom de ${ligne.nom}`);
				edition.hidden = false;
				renommer.hidden = true;
				champ.focus();
			}, { signal });
			abandonner.addEventListener('click', fermerEdition, { signal });
			edition.addEventListener('submit', async evenement => {
				evenement.preventDefault();
				const saisi = champ.value.trim();
				if (!saisi) {
					champ.focus();
					return;
				}
				const reponse = await envoyer('PUT', `${route}/equipes/${encodeURIComponent(equipe.id)}`, { nom: saisi },
					`Équipe renommée ${saisi}.`);
				if (reponse && reponse.statut < 300) fermerEdition();
			}, { signal });
			supprimer.addEventListener('click', () => {
				if (!peutEnvoyer()) return;
				aSupprimer = { id: equipe.id, nom: ligne.nom };
				titreSuppression.textContent = `Supprimer ${ligne.nom} ?`;
				ouvrirDialogue(dialogue, supprimer);
			}, { signal });
			lignes.set(equipe.id, ligne);
		}
		const membres = vue.joueurs.filter(joueur => joueur.equipeId === equipe.id).length;
		// Renommée pendant la confirmation : celle-ci ne vaut plus, elle se redemande.
		if (dialogue.open && aSupprimer?.id === equipe.id && aSupprimer.nom !== equipe.nom) dialogue.close();
		ligne.nom = equipe.nom;
		ligne.texte.textContent = `${equipe.nom} (${membres})`;
		ligne.renommer.setAttribute('aria-label', `Renommer ${equipe.nom}`);
		ligne.supprimer.setAttribute('aria-label', `Supprimer ${equipe.nom}`);
		return ligne;
	}

	function actualiser() {
		const desactive = String(!peutEnvoyer());
		for (const ligne of lignes.values()) {
			ligne.renommer.setAttribute('aria-disabled', desactive);
			ligne.supprimer.setAttribute('aria-disabled', desactive);
		}
		formulaire.querySelector('button').setAttribute('aria-disabled', desactive);
		const modifiable = synchronisee && !envoi && enEquipe() && REGLAGE_MODIFIABLE.has(vue.soiree.etat);
		if (reglage) reglage.disabled = !modifiable;
	}

	function afficher() {
		zone.hidden = !enEquipe();
		if (!enEquipe()) {
			if (dialogue.open) dialogue.close();
			return;
		}
		if (reglage && reglage.value !== vue.soiree.creationEquipes) reglage.value = vue.soiree.creationEquipes ?? 'JOUEURS';
		// Préparer une Équipe n'a de sens qu'avec le réglage ANIMATEUR : sinon, les Joueurs créent les leurs (#343).
		formulaire.hidden = !gerable() || vue.soiree.creationEquipes !== 'ANIMATEUR';
		// Sur sa Manette, un délégué EQUIPES ne supprime pas sa propre Équipe : l'Animateur en décide.
		const maPropreEquipe = vue.joueurId ? vue.joueurs.find(joueur => joueur.id === vue.joueurId)?.equipeId : undefined;
		const focus = document.activeElement;
		const presentes = new Set(vue.equipes.map(equipe => equipe.id));
		const avant = [...lignes.keys()];
		const rangDuFocus = avant.findIndex(id => lignes.get(id).li.contains(focus));
		for (const id of avant) if (!presentes.has(id)) lignes.delete(id);
		const affichees = vue.equipes.map(ligneDe);
		for (const ligne of affichees) {
			ligne.renommer.hidden = !gerable() || !ligne.edition.hidden;
			ligne.supprimer.hidden = !gerable() || (maPropreEquipe !== undefined && ligne.id === maPropreEquipe);
		}
		if (affichees.length) {
			liste.replaceChildren(...affichees.map(ligne => ligne.li));
		} else {
			const vide = document.createElement('li');
			vide.textContent = 'Aucune Équipe pour le moment.';
			liste.replaceChildren(vide);
		}
		// Une ligne gardée garde son focus ; celle d'une Équipe supprimée le passe à la suivante, ou au nom à créer.
		if (rangDuFocus >= 0 && focus.isConnected && document.activeElement !== focus) focus.focus();
		else if (rangDuFocus >= 0 && !focus.isConnected) {
			const suivante = affichees[Math.min(rangDuFocus, affichees.length - 1)];
			(suivante && !suivante.supprimer.hidden ? suivante.supprimer : nom).focus();
		}
		if (dialogue.open && (!aSupprimer || !presentes.has(aSupprimer.id) || !gerable())) dialogue.close();
		actualiser();
	}

	reglage?.addEventListener('change', async () => {
		const choisi = reglage.value;
		const reponse = await envoyer('PUT', `${route}/creation-equipes`, { creationEquipes: choisi },
			choisi === 'ANIMATEUR' ? 'Tu crées les Équipes de cette Soirée.' : 'Les Joueurs créent leurs Équipes.');
		if (!reponse || reponse.statut >= 300) reglage.value = vue?.soiree?.creationEquipes ?? 'JOUEURS';
	}, { signal });

	formulaire.addEventListener('submit', async evenement => {
		evenement.preventDefault();
		const saisi = nom.value.trim();
		if (!saisi) {
			nom.focus();
			return;
		}
		if (preparation?.nom !== saisi) preparation = { nom: saisi, cle: nouvelleCle() };
		const reponse = await envoyer('POST', `${route}/equipes/preparees`, { nom: saisi }, `Équipe ${saisi} préparée.`,
			{ 'Idempotency-Key': preparation.cle });
		// Une issue inconnue garde la clé pour un nouvel essai ; une réponse, même un refus, la libère.
		if (reponse) preparation = undefined;
		if (reponse && reponse.statut < 300) nom.value = '';
	}, { signal });

	annuler.addEventListener('click', () => dialogue.close(), { signal });
	confirmer.addEventListener('click', async () => {
		if (!dialogue.open || !aSupprimer) return;
		const { id, nom: nomSupprime } = aSupprimer;
		dialogue.close();
		await envoyer('DELETE', `${route}/equipes/${encodeURIComponent(id)}`, null, `Équipe ${nomSupprime} supprimée.`);
	}, { signal });

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		actualiser();
	});

	return {
		afficher(nouvelleVue) {
			vue = nouvelleVue;
			afficher();
		},
		demonter() {
			envoi?.abort();
			cycle.abort();
			desabonner();
			if (dialogue.open) dialogue.close();
		},
	};
}
