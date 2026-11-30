// Modération sur la Manette (#31) :
// 1. Signalement d'un autre Joueur de la Soirée depuis le menu Joueurs, avec un motif court facultatif.
// 2. Avertissement : bloque la Manette sur un écran « Change de pseudo » jusqu'à ce que le nouveau pseudo soit accepté.

const ETATS_ACTIFS = new Set(['OUVERTE', 'EN_COURS']);

export function monterSignalementManette(zone, contexte) {
	if (!zone) return { afficher() {}, demonter() {} };
	const document = zone.ownerDocument;
	const route = `/api/soirees/${encodeURIComponent(contexte.soireeId)}`;
	const cycle = new AbortController();

	const formulaire = document.createElement('form');
	formulaire.className = 'signalement-manette';

	const champCible = document.createElement('div');
	champCible.className = 'champ';
	const labelCible = document.createElement('label');
	labelCible.textContent = 'Signaler un Joueur';
	labelCible.setAttribute('for', 'signalement-joueur-cible');
	const selectCible = document.createElement('select');
	selectCible.id = 'signalement-joueur-cible';
	champCible.append(labelCible, selectCible);

	const champMotif = document.createElement('div');
	champMotif.className = 'champ';
	const labelMotif = document.createElement('label');
	labelMotif.textContent = 'Motif (facultatif)';
	labelMotif.setAttribute('for', 'signalement-motif');
	const inputMotif = document.createElement('input');
	inputMotif.id = 'signalement-motif';
	inputMotif.setAttribute('maxlength', '120');
	inputMotif.setAttribute('autocomplete', 'off');
	champMotif.append(labelMotif, inputMotif);

	const bouton = document.createElement('button');
	bouton.type = 'submit';
	bouton.className = 'bouton';
	bouton.textContent = 'Signaler';

	formulaire.append(champCible, champMotif, bouton);
	zone.replaceChildren(formulaire);
	zone.hidden = true;

	let vue;
	let synchronisee = false;
	let envoi;

	const peutSignaler = () => synchronisee && !envoi && ETATS_ACTIFS.has(vue?.soiree?.etat);

	function afficher() {
		const autres = Array.isArray(vue?.joueurs)
			? vue.joueurs.filter(j => j.id !== vue.joueurId)
			: [];
		const visible = ETATS_ACTIFS.has(vue?.soiree?.etat) && autres.length > 0;
		zone.hidden = !visible;
		if (!visible) return;
		const precedent = selectCible.value;
		selectCible.replaceChildren(...autres.map(joueur => {
			const opt = document.createElement('option');
			opt.value = joueur.id;
			opt.textContent = joueur.pseudo;
			return opt;
		}));
		if (autres.some(j => j.id === precedent)) {
			selectCible.value = precedent;
		} else {
			selectCible.value = autres[0].id;
		}
		bouton.setAttribute('aria-disabled', String(!peutSignaler()));
	}

	formulaire.addEventListener('submit', async evenement => {
		evenement.preventDefault();
		if (!peutSignaler() || !selectCible.value) return;
		const cibleId = selectCible.value;
		const motif = inputMotif.value.trim();
		const corps = motif ? { motif } : {};
		const annulation = new AbortController();
		envoi = annulation;
		bouton.setAttribute('aria-disabled', 'true');
		try {
			const reponse = await contexte.envoyer('PUT',
				`${route}/signalements/${encodeURIComponent(cibleId)}`, corps,
				{ signal: annulation.signal, recu: 'Signalement envoyé à l’Animateur.' });
			if (!annulation.signal.aborted && reponse.statut === 204) {
				inputMotif.value = '';
			}
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
		} finally {
			if (envoi === annulation) envoi = undefined;
			if (!annulation.signal.aborted) afficher();
		}
	}, { signal: cycle.signal });

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		afficher();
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
			zone.replaceChildren();
			zone.hidden = true;
		},
	};
}

export function monterAvertissementManette(zone, contexte) {
	if (!zone) return { afficher() {}, demonter() {} };
	const document = zone.ownerDocument;
	const route = `/api/soirees/${encodeURIComponent(contexte.soireeId)}/pseudo`;
	const cycle = new AbortController();

	const titre = document.createElement('h2');
	titre.textContent = 'Change de pseudo';
	titre.tabIndex = -1;

	const explication = document.createElement('p');
	explication.textContent = 'L’Animateur te demande de choisir un nouveau pseudo pour continuer à jouer.';

	const formulaire = document.createElement('form');
	formulaire.className = 'avertissement-manette__formulaire';

	const champ = document.createElement('div');
	champ.className = 'champ';
	const label = document.createElement('label');
	label.textContent = 'Nouveau pseudo';
	label.setAttribute('for', 'nouveau-pseudo-manette');
	const input = document.createElement('input');
	input.id = 'nouveau-pseudo-manette';
	input.setAttribute('name', 'pseudo');
	input.setAttribute('maxlength', '30');
	input.setAttribute('autocomplete', 'off');
	input.setAttribute('required', '');
	champ.append(label, input);

	const bouton = document.createElement('button');
	bouton.type = 'submit';
	bouton.className = 'bouton bouton--action';
	bouton.textContent = 'Valider mon nouveau pseudo';

	formulaire.append(champ, bouton);
	zone.replaceChildren(titre, explication, formulaire);
	zone.hidden = true;

	let vue;
	let synchronisee = false;
	let envoi;

	const peutEnvoyer = () => synchronisee && !envoi && Boolean(vue?.averti);

	function afficher() {
		const averti = Boolean(vue?.averti) && vue?.soiree?.etat !== 'TERMINEE';
		const etaitCache = zone.hidden;
		zone.hidden = !averti;
		const principale = document.querySelector('[data-principale]');
		const actions = document.querySelector('.manette__actions');
		if (principale) principale.hidden = averti;
		if (actions) actions.hidden = averti;
		if (!averti) return;
		bouton.setAttribute('aria-disabled', String(!peutEnvoyer()));
		if (etaitCache) {
			input.focus();
		}
	}

	formulaire.addEventListener('submit', async evenement => {
		evenement.preventDefault();
		if (!peutEnvoyer()) return;
		const pseudo = input.value.trim();
		if (!pseudo) {
			input.focus();
			return;
		}
		const annulation = new AbortController();
		envoi = annulation;
		bouton.setAttribute('aria-disabled', 'true');
		try {
			const reponse = await contexte.envoyer('PUT', route, { pseudo },
				{ signal: annulation.signal, recu: `Ton nouveau pseudo est ${pseudo}.` });
			if (!annulation.signal.aborted && reponse.statut === 200) {
				input.value = '';
			} else if (!annulation.signal.aborted && reponse.statut >= 400) {
				input.focus();
			}
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
		} finally {
			if (envoi === annulation) envoi = undefined;
			if (!annulation.signal.aborted) afficher();
		}
	}, { signal: cycle.signal });

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		afficher();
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
			zone.replaceChildren();
			zone.hidden = true;
		},
	};
}
