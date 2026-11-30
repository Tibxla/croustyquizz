import { nouvelleCle } from './api.js';
import { ouvrirDialogue } from './dialogue.mjs';
import { limiterChoixDesModes, MODES_LIBRE_SERVICE } from './disponibilites.mjs';

const PASSAGE_ACTIF = ['APPELE', 'EN_COURS', 'EN_PAUSE'];
const CONFIRMATIONS = { PASSER_ETAPE: 'Passer ce Passage ?', TERMINER: 'Terminer la Manche ?' };

export function commandesLibreService(vue, racine) {
	const { soiree, libreService, mancheActive, modeEnCours } = vue;
	if (soiree?.pilotage !== 'LIBRE_SERVICE' || !libreService || !['OUVERTE', 'EN_COURS'].includes(soiree.etat)) return null;

	const etatAttendu = libreService.musiqueAttente;
	const commandes = {
		AJOUTER: { methode: 'POST', chemin: `${racine}/manches` },
		MUSIQUE: { methode: 'PUT', chemin: `${racine}/musique-attente`,
			corps: { etat: etatAttendu === 'JOUE' ? 'COUPEE' : 'JOUE', etatAttendu } },
	};
	if (!mancheActive) {
		if (libreService.prochaineMancheId) {
			const action = soiree.etat === 'OUVERTE' ? 'LANCER' : 'MANCHE_SUIVANTE';
			commandes[action] = { methode: 'POST', chemin: `${racine}/commandes`,
				corps: { action, mancheId: libreService.prochaineMancheId } };
		}
		return commandes;
	}

	const passage = modeEnCours === 'FREESTYLE' ? vue.freestyle?.courant : vue.karaoke?.courant;
	const passageActif = ['KARAOKE', 'FREESTYLE'].includes(modeEnCours) && PASSAGE_ACTIF.includes(passage?.etat);
	const etapeId = passageActif ? passage.etapeId : (vue.blindtest?.etapeId ?? vue.quiz?.question?.etapeId);
	const intervention = action => ({ methode: 'POST', chemin: `${racine}/manches/${mancheActive.id}/commandes`,
		corps: { action, ...(etapeId ? { etapeId } : {}) }, confirmation: CONFIRMATIONS[action] });
	const pause = mancheActive.etat === 'EN_PAUSE' ? 'REPRENDRE' : 'METTRE_EN_PAUSE';
	commandes[pause] = intervention(pause);
	commandes.TERMINER = intervention('TERMINER');
	if (passageActif && etapeId) commandes.PASSER_ETAPE = intervention('PASSER_ETAPE');
	return commandes;
}

export function texteAnnonce(vue, origine) {
	if (origine?.source !== 'evenement' || !vue.annoncePilotage) return '';
	const { pseudo, action } = vue.annoncePilotage;
	if (action === 'LANCER_MANCHE') return `${pseudo} lance la Manche`;
	if (action === 'PASSER_PASSAGE') return `${pseudo} passe le Passage`;
	return '';
}

export function monterAnnoncePilotage(zone) {
	let minuteur;
	function effacer() {
		clearTimeout(minuteur);
		zone.hidden = true;
		zone.textContent = '';
	}
	return {
		afficher(vue, origine) {
			if (origine.source === 'capture') effacer();
			const texte = texteAnnonce(vue, origine);
			if (!texte) return;
			clearTimeout(minuteur);
			zone.hidden = false;
			zone.textContent = texte;
			minuteur = setTimeout(effacer, 4000);
		},
		demonter: effacer,
	};
}

export function monterPilotageLibreService(panneau, contexte) {
	const fin = new AbortController();
	const racine = `/api/soirees/${encodeURIComponent(contexte.soireeId)}`;
	const boutons = [...panneau.querySelectorAll('[data-libre-action]')];
	const resume = panneau.querySelector('summary');
	const choixMode = panneau.querySelector('select');
	limiterChoixDesModes(choixMode, MODES_LIBRE_SERVICE);
	const ajouter = panneau.querySelector('[data-libre-action="AJOUTER"]');
	const limite = panneau.querySelector('[data-libre-limite]');
	const musique = panneau.querySelector('[data-libre-action="MUSIQUE"]');
	const dialogue = panneau.querySelector('dialog');
	const confirmer = dialogue.querySelector('[data-libre-confirmer]');
	const titreDialogue = dialogue.querySelector('h2');
	let commandes, confirmation, reessai, mancheId;
	let limiteAtteinte = false;
	let synchronisee = false, enCours = false;
	const options = { signal: fin.signal };
	const signature = commande => JSON.stringify(commande);

	function actualiser() {
		const focus = panneau.ownerDocument.activeElement;
		panneau.hidden = !commandes;
		const indisponible = !synchronisee || enCours;
		for (const bouton of boutons) {
			bouton.hidden = !commandes?.[bouton.dataset.libreAction];
			bouton.disabled = indisponible || bouton.hidden || (bouton === ajouter && limiteAtteinte);
		}
		choixMode.disabled = indisponible || limiteAtteinte;
		limite.hidden = !limiteAtteinte;
		const texteLimite = limiteAtteinte ? 'Deux Manches ajoutées par les Joueurs sont déjà en attente.' : '';
		if (limite.textContent !== texteLimite) limite.textContent = texteLimite;
		ajouter.classList.toggle('bouton--action', Boolean(commandes && !commandes.LANCER && !commandes.MANCHE_SUIVANTE && !commandes.TERMINER));
		if (commandes) musique.textContent = commandes.MUSIQUE.corps.etat === 'COUPEE' ? 'Couper la musique' : 'Relancer la musique';
		if (dialogue.open && (indisponible || signature(commandes?.[confirmation.action]) !== confirmation.cible)) {
			dialogue.close();
			if (commandes) resume.focus();
		}
		if (commandes && boutons.includes(focus) && (focus.hidden || !panneau.open)) resume.focus();
	}

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		actualiser();
	});

	async function envoyer(commande, recu = '') {
		if (!commande || !synchronisee || enCours) return;
		const { methode, chemin, corps } = commande;
		const cible = signature(commande);
		const cle = reessai?.cible === cible ? reessai.cle : nouvelleCle();
		reessai = { cible, cle };
		enCours = true;
		actualiser();
		try {
			const { statut } = await contexte.envoyer(methode, chemin, corps, { ...options, entetes: { 'Idempotency-Key': cle }, recu });
			if (fin.signal.aborted) return;
			if (statut < 500) reessai = undefined;
			if (statut < 300 || statut >= 500 || statut === 409) contexte.resynchroniser();
		} catch {
			if (!fin.signal.aborted) contexte.resynchroniser();
		} finally {
			enCours = false;
			if (!fin.signal.aborted) actualiser();
		}
	}

	for (const bouton of boutons) bouton.addEventListener('click', () => {
		if (bouton.disabled) return;
		const action = bouton.dataset.libreAction;
		const commande = commandes[action];
		if (commande.confirmation) {
			confirmation = { action, cible: signature(commande) };
			titreDialogue.textContent = commande.confirmation;
			confirmer.textContent = bouton.textContent;
			ouvrirDialogue(dialogue, bouton);
		} else if (action === 'AJOUTER') {
			void envoyer({ ...commande, corps: { mode: choixMode.value } }, 'Manche ajoutée.');
		} else {
			void envoyer(commande);
		}
	}, options);
	confirmer.addEventListener('click', () => {
		const commande = commandes?.[confirmation?.action];
		if (!dialogue.open || signature(commande) !== confirmation.cible) return;
		dialogue.close();
		void envoyer(commande);
	}, options);
	return {
		afficher(vue) {
			commandes = commandesLibreService(vue, racine);
			limiteAtteinte = Boolean(commandes) && !vue.libreService.peutAjouterManche;
			const mancheAffichee = vue.mancheActive?.id;
			if (commandes && mancheId !== mancheAffichee) panneau.open = !mancheAffichee;
			mancheId = mancheAffichee;
			actualiser();
		},
		demonter() { fin.abort(); desabonner(); if (dialogue.open) dialogue.close(); },
	};
}
