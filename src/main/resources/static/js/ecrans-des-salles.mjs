import { appeler, appelerAvecCsrf } from './api.js';
import { ouvrirDialogue } from './dialogue.mjs';

const SALLES = '/api/salles';
const FONCTIONNEMENT = 'Relance l’Écran avec le raccourci d’installation pour autoriser le son.';

export function lienAppairage(origine, cle) {
	return new URL('/ecran.html#appairage=' + encodeURIComponent(cle), origine).href;
}

export function etatDeLEcran({ installe, connecte, lecteur }) {
	return [
		installe ? 'Écran installé' : 'Écran non installé',
		connecte ? 'Connecté' : 'Non connecté',
		lecteur && (lecteur.sonAutorise ? 'Son autorisé' : 'Son bloqué'),
		lecteur && (lecteur.sourceMusique === 'DOSSIER_DU_LIEU' ? 'Dossier du Lieu' : 'Bibliothèque de base'),
		installe && !lecteur && 'Son et musique en attente du premier signal',
	].filter(Boolean).join(' · ');
}

function bouton(document, texte) {
	const element = document.createElement('button');
	element.type = 'button';
	element.className = 'bouton';
	element.textContent = texte;
	element.setAttribute('aria-haspopup', 'dialog');
	return element;
}

function creerDialogue(document, actualiser) {
	const dialogue = document.createElement('dialog');
	dialogue.className = 'dialogue';
	dialogue.setAttribute('aria-labelledby', 'titre-ecran-de-salle');
	dialogue.innerHTML = `
		<h2 id="titre-ecran-de-salle"></h2>
		<p data-consigne></p>
		<div class="champ" data-lien hidden>
			<label for="lien-ecran-de-salle">Lien d’appairage</label>
			<input id="lien-ecran-de-salle" type="text" readonly spellcheck="false">
			<button class="bouton" type="button" data-copier>Copier le lien</button>
		</div>
		<p class="envoi" role="status" data-message></p>
		<div class="salles__actions">
			<button class="bouton" type="button" data-fermer autofocus>Fermer</button>
			<button class="bouton bouton--retrait" type="button" data-confirmer hidden>Révoquer l’Écran</button>
		</div>`;
	document.body.append(dialogue);
	const titre = dialogue.querySelector('h2');
	const consigne = dialogue.querySelector('[data-consigne]');
	const lien = dialogue.querySelector('[data-lien]');
	const champ = lien.querySelector('input');
	const message = dialogue.querySelector('[data-message]');
	const confirmer = dialogue.querySelector('[data-confirmer]');
	let action;

	dialogue.querySelector('[data-fermer]').addEventListener('click', () => dialogue.close());
	dialogue.addEventListener('close', () => {
		if (!dialogue.open) {
			action = null;
			champ.value = '';
		}
	});
	champ.addEventListener('focus', () => champ.select());
	dialogue.querySelector('[data-copier]').addEventListener('click', async () => {
		try {
			await document.defaultView.navigator.clipboard.writeText(champ.value);
			message.textContent = 'Lien copié.';
		} catch {
			champ.focus();
			message.textContent = 'Sélectionne et copie le lien.';
		}
	});

	async function executer(courante) {
		const { salle, revoquer } = courante;
		const route = `${SALLES}/${encodeURIComponent(salle.id)}/ecran`;
		confirmer.disabled = true;
		message.textContent = revoquer ? 'Révocation en cours…' : 'Création du lien…';
		const resultat = await appelerAvecCsrf(revoquer ? 'DELETE' : 'POST', route + (revoquer ? '' : '/appairage'));
		if (resultat.ok && revoquer) void actualiser();
		if (action !== courante || !dialogue.open) return;
		confirmer.disabled = false;
		if (!resultat.ok || !revoquer && !resultat.corps?.cle) {
			message.textContent = resultat.detail ?? 'Impossible de confirmer cette opération.';
			return;
		}
		message.textContent = revoquer ? 'Écran révoqué.' : '';
		confirmer.hidden = true;
		if (!revoquer) {
			champ.value = lienAppairage(document.defaultView.location.origin, resultat.corps.cle);
			lien.hidden = false;
		}
	}

	confirmer.addEventListener('click', () => { if (action) void executer(action); });
	return (salle, declencheur, revoquer) => {
		action = { salle, revoquer };
		titre.textContent = revoquer ? `Révoquer l’Écran de « ${salle.nom} » ?` : `Installer l’Écran de « ${salle.nom} »`;
		consigne.textContent = revoquer
			? 'L’Écran sera déconnecté. Une nouvelle installation sera nécessaire.'
			: 'Ouvre ce lien sur la machine reliée à la télé. Il expire dans 15 minutes et sert une seule fois.';
		message.textContent = '';
		lien.hidden = true;
		confirmer.hidden = !revoquer;
		confirmer.disabled = false;
		ouvrirDialogue(dialogue, declencheur);
		if (!revoquer) void executer(action);
	};
}

export function monterEcransDesSalles(document, { liste, salleCourante } = {}) {
	const lignes = new Map();
	const navigateur = document.defaultView;
	const fin = new AbortController();
	let etats = new Map(), enCours = false, ouvrir;
	function ouvrirPour(...argumentsDialogue) {
		ouvrir ??= creerDialogue(document, actualiser);
		ouvrir(...argumentsDialogue);
	}
	const statut = liste?.querySelector('[data-etats-ecrans-statut]');

	function ajouterLigne(salle, zone) {
		const statut = document.createElement('p');
		statut.className = 'etat-ecran__statut';
		const aide = document.createElement('p');
		aide.className = 'etat-ecran__aide';
		aide.textContent = FONCTIONNEMENT;
		aide.hidden = true;
		const installer = bouton(document, 'Installer l’Écran de cette Salle');
		installer.addEventListener('click', () => ouvrirPour(salle, installer, false));
		installer.setAttribute('aria-label', `Installer l’Écran de « ${salle.nom} »`);
		const revoquer = bouton(document, 'Révoquer l’Écran');
		revoquer.addEventListener('click', () => ouvrirPour(salle, revoquer, true));
		revoquer.setAttribute('aria-label', `Révoquer l’Écran de « ${salle.nom} »`);
		revoquer.hidden = true;
		const actions = document.createElement('div');
		actions.className = 'salles__actions';
		actions.append(installer, revoquer);
		zone.append(statut, aide, actions);
		const actualiserLigne = () => {
			const etat = etats.get(salle.id);
			const texte = etat ? etatDeLEcran(etat) : 'État de l’Écran indisponible';
			if (statut.textContent !== texte) statut.textContent = texte;
			revoquer.hidden = !etat?.installe;
			aide.hidden = etat?.lecteur?.sonAutorise !== false;
		};
		lignes.set(salle.id, { zone, actualiserLigne });
		actualiserLigne();
	}

	function rendreListe() {
		if (!liste) return;
		const ul = liste.querySelector('ul');
		const ordre = [...etats.values()].sort((a, b) =>
			Number(b.salle.id === salleCourante) - Number(a.salle.id === salleCourante));
		const cle = JSON.stringify(ordre.map(({ salle }) => salle));
		if (ul.dataset.salles === cle) return;
		ul.dataset.salles = cle;
		lignes.clear();
		ul.replaceChildren(...ordre.map(({ salle }) => {
			const li = document.createElement('li');
			li.className = 'etat-ecran';
			const nom = document.createElement('strong');
			nom.textContent = salle.nom;
			li.append(nom);
			ajouterLigne(salle, li);
			return li;
		}));
	}

	async function actualiser() {
		if (fin.signal.aborted || enCours) return;
		enCours = true;
		const signal = AbortSignal.any([fin.signal, AbortSignal.timeout(10000)]);
		const resultat = await appeler('GET', SALLES + '/ecrans', { signal });
		enCours = false;
		if (fin.signal.aborted) return;
		if (resultat.ok && Array.isArray(resultat.corps?.ecrans)) {
			etats = new Map(resultat.corps.ecrans.map(etat => [etat.salle.id, etat]));
			if (statut) statut.hidden = true;
			rendreListe();
		} else if (statut) {
			statut.textContent = 'État des Écrans indisponible.';
			statut.hidden = false;
		}
		for (const [id, ligne] of lignes) {
			if (ligne.zone.isConnected) ligne.actualiserLigne();
			else lignes.delete(id);
		}
	}

	void actualiser();
	const minuterie = navigateur.setInterval(actualiser, 5000);
	return {
		ajouterLigne,
		actualiser,
		demonter() { fin.abort(); navigateur.clearInterval(minuterie); },
	};
}
