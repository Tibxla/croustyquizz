import { monterSelection } from './selection-console.mjs';
import { decrireManche } from './vue-commune.mjs';
import { monterReglagesFreestyle } from './modes/freestyle/reglages-console.mjs';
import { limiterChoixDesModes } from './disponibilites.mjs';

const estComposee = manche => manche.mode === 'BLIND_TEST' && manche.reglages?.source?.type === 'SELECTION';

/**
 * Emplacement des réglages propres à chaque Mode de jeu (#9). Pour proposer un mode dans la Console, lui
 * ajouter une entrée ici, puis son option dans « Mode de jeu » de console.html et, s'il a des champs, un
 * fieldset `data-<zone>` dans le formulaire d'ajout. `lire` rend l'objet `reglages` de CreationManche
 * (docs/api/schemas.yaml) ou `undefined` si la saisie est invalide. `decrire` résume les réglages
 * d'une Manche du programme.
 */
export const REGLAGES_DES_MODES = {
	QUIZ: {
		zone: 'reglages-communs',
		lire: reglagesQuiz,
		decrire: ({ nombreEtapes, tempsParEtapeSecondes }) => nombreEtapes === undefined ? ''
			: `${nombreEtapes} étape${nombreEtapes === 1 ? '' : 's'} · ${tempsParEtapeSecondes} s par étape`,
	},
	BLIND_TEST: {
		zone: 'reglages-blindtest',
		lire: reglagesBlindTest,
		decrire: decrireBlindTest,
	},
	KARAOKE: {
		// Sans champ : le serveur applique sa limite de Passages en attente.
		lire: () => ({}),
		decrire: ({ limitePassagesEnAttente: limite }) => limite === undefined ? ''
			: `${limite} Passage${limite === 1 ? '' : 's'} en attente au plus par Joueur`,
	},
	FREESTYLE: {
		zone: 'reglages-freestyle',
		lire: ({ freestyle }) => freestyle?.valeurs(),
		decrire: ({ nombreMesures, schemaDeRimes }) => nombreMesures === undefined ? ''
			: `${nombreMesures} mesures · ${schemaDeRimes}`,
	},
};

function decrireBlindTest({ nombreMorceaux, source }) {
	if (nombreMorceaux === undefined) return '';
	const morceaux = `${nombreMorceaux} Morceau${nombreMorceaux === 1 ? '' : 'x'}`;
	if (source.type === 'SELECTION') return nombreMorceaux ? `${morceaux} · Sélection composée` : 'Sélection à composer';
	return `${morceaux} · ${source.type === 'GENRE' ? 'genre' : 'playlist'} Deezer ${source.idDeezer}`;
}

function decrireReglages({ mode, reglages }) {
	return REGLAGES_DES_MODES[mode]?.decrire(reglages) ?? '';
}

function reglagesQuiz({ lireEntier }) {
	const nombreEtapes = lireEntier('nombre-etapes', (min, max) => `Indique un nombre entier d’étapes entre ${min} et ${max}.`);
	if (nombreEtapes === undefined) return;
	const tempsParEtapeSecondes = lireEntier('temps-par-etape', (min, max) => `Indique une durée entière entre ${min} et ${max} secondes.`);
	if (tempsParEtapeSecondes === undefined) return;
	return { nombreEtapes, tempsParEtapeSecondes };
}

/** Une Sélection composée n'a ni identifiant Deezer ni nombre : le serveur le déduit de la Sélection (#295). */
function reglagesBlindTest({ element }) {
	if (element('source-blindtest').value === 'SELECTION') return { source: { type: 'SELECTION' } };
	return {
		source: { type: element('source-blindtest').value, idDeezer: Number(element('id-deezer').value) },
		nombreMorceaux: Number(element('nombre-morceaux').value),
	};
}

/** Les mutations passent par HTTP et le programme affiché vient de la vue synchronisée. */
export function monterProgramme(panneau, contexte) {
	const document = panneau.ownerDocument;
	const element = nom => panneau.querySelector(`[data-${nom}]`);
	const formulaire = element('ajout-manche');
	const mode = element('mode-manche');
	limiterChoixDesModes(mode);
	const zonesDeReglages = Object.entries(REGLAGES_DES_MODES).filter(([, { zone }]) => zone)
		.map(([modeDeJeu, { zone }]) => [modeDeJeu, element(zone)]);
	const champAvecErreur = nom => ({ champ: element(nom), erreur: element(`${nom}-erreur`) });
	const champsAvecErreur = ['mode-manche', 'nombre-etapes', 'temps-par-etape'].map(champAvecErreur);
	const erreurAjout = element('ajout-manche-erreur');
	const source = element('source-blindtest');
	// Une Sélection composée n'a ni identifiant Deezer ni nombre : le serveur le déduit de la Sélection (#295).
	const champsDeezer = ['id-deezer', 'nombre-morceaux'].map(element).filter(Boolean)
		.map(champ => (champ.parentNode?.classList?.contains('champ') ? champ.parentNode : champ));
	const selection = monterSelection(panneau, contexte);
	const ajout = element('soumettre-manche');
	const liste = element('programme');
	const zoneFreestyle = element(REGLAGES_DES_MODES.FREESTYLE.zone);
	const freestyle = zoneFreestyle ? monterReglagesFreestyle(zoneFreestyle, contexte, actualiserCommandes) : null;
	const route = `/api/soirees/${contexte.soireeId}`;
	let modifiable = false;
	let ajoutAutorise = false;
	let manchesRetirables = new Set();
	let synchronisee = false;
	let envoi;
	let dernierProgramme;

	const commandes = () => [...liste.querySelectorAll('[data-action-programme]')];
	const peutRetirer = id => modifiable || manchesRetirables.has(id);
	const peutEnvoyer = autorise => autorise && synchronisee && !envoi;
	function actualiserCommandes() {
		ajout.disabled = mode.value === 'FREESTYLE' && !freestyle?.peutAjouter();
		for (const bouton of [ajout, ...commandes()]) {
			const autorise = bouton === ajout ? ajoutAutorise : bouton.getAttribute('data-action-programme') === 'retirer'
				? peutRetirer(bouton.getAttribute('data-manche')) : modifiable;
			bouton.setAttribute('aria-disabled', String(!peutEnvoyer(autorise) || bouton.disabled));
		}
	}

	// 400 : réglages hors contrat ; 422 : réglages à corriger, comme une source Deezer inconnue ou trop courte.
	const aCorriger = statut => statut === 400 || statut === 422;

	/**
	 * surRequeteInvalide affiche un 400 ou un 422 sous le formulaire ; encoreAffiche dit si le formulaire montre
	 * toujours ce qui a été envoyé. Sinon, un refus tardif passe par le bandeau de la coquille.
	 */
	async function modifier(methode, chemin, corps, surRequeteInvalide, encoreAffiche = () => true) {
		const annulation = new AbortController();
		envoi = annulation;
		actualiserCommandes();
		try {
			const { statut, corps: reponse } = await contexte.envoyer(methode, route + chemin, corps, {
				signal: annulation.signal, recu: '',
				annoncer: ({ statut }) => !aCorriger(statut) || !surRequeteInvalide || !ajoutAutorise || !encoreAffiche(),
			});
			if (annulation.signal.aborted) return;
			if (statut === 400 || (statut === 422 && surRequeteInvalide)) {
				if (ajoutAutorise && encoreAffiche()) surRequeteInvalide?.(reponse);
				return;
			}
			// Récupère l’état courant avant une autre édition, même si la Console a manqué l’événement.
			contexte.resynchroniser();
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
		} finally {
			envoi = undefined;
			if (!annulation.signal.aborted) actualiserCommandes();
		}
	}

	function actualiserReglages() {
		for (const [modeDeJeu, zone] of zonesDeReglages) {
			if (!zone || zone === zoneFreestyle) continue;
			zone.hidden = mode.value !== modeDeJeu;
			zone.disabled = zone.hidden;
		}
		for (const champ of champsDeezer) {
			champ.hidden = source?.value === 'SELECTION';
		}
		freestyle?.afficher(mode.value === 'FREESTYLE' && ajoutAutorise, synchronisee);
		actualiserCommandes();
	}

	function changerMode() {
		effacerErreurs();
		actualiserReglages();
	}

	function effacerErreurs() {
		for (const { champ, erreur } of champsAvecErreur) {
			erreur.hidden = true;
			erreur.textContent = '';
			champ.removeAttribute('aria-invalid');
		}
		erreurAjout.hidden = true;
		erreurAjout.textContent = '';
	}

	function signalerChamp({ champ, erreur }, message) {
		erreur.textContent = message;
		erreur.hidden = false;
		champ.setAttribute('aria-invalid', 'true');
		champ.focus();
	}

	function lireEntier(nom, consigne) {
		const saisie = champAvecErreur(nom);
		const { champ } = saisie;
		const valeur = Number(champ.value);
		const min = Number(champ.getAttribute('min'));
		const max = Number(champ.getAttribute('max'));
		if (Number.isInteger(valeur) && valeur >= min && valeur <= max) return valeur;
		signalerChamp(saisie, consigne(min, max));
		// Rien ne part : le bandeau d'un envoi précédent ne doit pas rester à côté de cette erreur.
		contexte.effacerAnnonce();
	}

	/** Saisie brute du formulaire, pour savoir si un refus tardif vise encore ce qui est affiché. */
	function saisieCourante() {
		return JSON.stringify([mode.value, element('nombre-etapes').value, element('temps-par-etape').value,
			mode.value === 'BLIND_TEST' ? reglagesBlindTest({ element }) : null,
			mode.value === 'FREESTYLE' ? freestyle?.valeurs() : null]);
	}

	function ajouter(evenement) {
		evenement.preventDefault();
		if (!peutEnvoyer(ajoutAutorise) || ajout.disabled) return;
		effacerErreurs();
		const modeDemande = mode.value;
		const reglagesDuMode = REGLAGES_DES_MODES[modeDemande];
		if (!reglagesDuMode) {
			erreurAjout.textContent = 'Ce Mode de jeu n’a pas encore ses réglages dans la Console : il ne peut pas être ajouté.';
			erreurAjout.hidden = false;
			return;
		}
		const reglages = reglagesDuMode.lire({ element, lireEntier, freestyle });
		if (reglages === undefined) return;
		const envoyee = saisieCourante();
		void modifier('POST', '/manches', { mode: modeDemande, reglages }, reponse => {
			// Le Probleme ne désigne aucun champ : le refus s'affiche sous le formulaire, sans en marquer un,
			// et s'annonce par son rôle alert. Le focus reste où l'Animateur l'a laissé.
			erreurAjout.textContent = reponse?.detail || 'Vérifie le Mode de jeu et les réglages de la Manche.';
			erreurAjout.hidden = false;
		}, () => saisieCourante() === envoyee);
	}

	function ligne(manche, index, programme) {
		const li = document.createElement('li');
		li.className = 'programme__ligne';
		const texte = document.createElement('div');
		const titre = document.createElement('strong');
		titre.textContent = decrireManche(manche);
		texte.append(titre);
		const reglages = decrireReglages(manche);
		if (reglages) {
			const detail = document.createElement('small');
			detail.textContent = reglages;
			texte.append(detail);
		}
		li.append(texte);
		if (!peutRetirer(manche.id)) return li;

		const actions = document.createElement('div');
		actions.className = 'programme__commandes';
		if (modifiable && estComposee(manche)) {
			const composer = document.createElement('button');
			composer.type = 'button';
			composer.className = 'bouton';
			composer.textContent = 'Composer';
			composer.setAttribute('aria-label', `Composer la Sélection de la Manche ${manche.ordre + 1}`);
			composer.setAttribute('aria-haspopup', 'dialog');
			composer.setAttribute('data-action-programme', 'composer');
			composer.setAttribute('data-manche', manche.id);
			composer.addEventListener('click', () => {
				if (peutEnvoyer(modifiable)) selection.ouvrir(manche.id, composer);
			});
			actions.append(composer);
		}
		const gestes = modifiable ? [['monter', 'Monter', -1], ['descendre', 'Descendre', 1]] : [];
		gestes.push(['retirer', 'Retirer', 0]);
		for (const [action, libelle, decalage] of gestes) {
			const bouton = document.createElement('button');
			bouton.type = 'button';
			bouton.className = 'bouton';
			bouton.textContent = libelle;
			bouton.setAttribute('aria-label', `${libelle} la Manche ${manche.ordre + 1}`);
			bouton.setAttribute('data-action-programme', action);
			bouton.setAttribute('data-manche', manche.id);
			const position = index + decalage;
			bouton.disabled = position < 0 || position >= programme.length;
			bouton.addEventListener('click', () => {
				if (bouton.disabled || !peutEnvoyer(decalage ? modifiable : peutRetirer(manche.id))) return;
				if (!decalage) {
					void modifier('DELETE', `/manches/${manche.id}`);
					return;
				}
				const mancheIds = programme.map(m => m.id);
				[mancheIds[index], mancheIds[position]] = [mancheIds[position], mancheIds[index]];
				void modifier('PUT', '/ordre-des-manches', { mancheIds });
			});
			actions.append(bouton);
		}
		li.append(actions);
		return li;
	}

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		actualiserReglages();
	});
	formulaire.addEventListener('submit', ajouter);
	mode.addEventListener('change', changerMode);
	source?.addEventListener('change', actualiserReglages);
	changerMode();

	return {
		afficher(vue) {
			const programme = vue.programme ?? [];
			modifiable = ['PREPARATION', 'OUVERTE'].includes(vue.soiree.etat)
				&& programme.every(manche => manche.etat === 'EN_ATTENTE');
			ajoutAutorise = modifiable || (vue.soiree.pilotage === 'LIBRE_SERVICE' && vue.soiree.etat === 'EN_COURS');
			manchesRetirables = new Set(vue.manchesRetirables);
			const signature = JSON.stringify([modifiable, ajoutAutorise, vue.manchesRetirables, programme]);
			if (signature === dernierProgramme) return;
			dernierProgramme = signature;
			const focus = document.activeElement;
			const focusListe = liste.contains(focus);
			const focusFormulaire = formulaire.contains(focus);
			formulaire.hidden = !ajoutAutorise;
			element('programme-fige').hidden = ajoutAutorise;
			element('programme-vide').hidden = programme.length > 0;
			liste.replaceChildren(...programme.map((manche, index) => ligne(manche, index, programme)));
			// Programme vide : ajouter une Manche est l'action du moment ; ensuite, c'est le lancement (#282).
			ajout.classList.toggle('bouton--action', programme.length === 0);
			if (!ajout.classList.contains('bouton')) ajout.classList.add('bouton');
			actualiserReglages();

			if (!ajoutAutorise && (focusListe || focusFormulaire)) {
				panneau.querySelector('h2').focus();
			} else if (focusListe) {
				const equivalents = commandes().filter(bouton => !bouton.disabled
					&& bouton.getAttribute('data-manche') === focus.getAttribute('data-manche'));
				const suivant = equivalents.find(bouton => bouton.getAttribute('data-action-programme')
					=== focus.getAttribute('data-action-programme'));
				(suivant ?? equivalents[0] ?? ajout).focus();
			}
		},
		demonter() {
			envoi?.abort();
			freestyle?.demonter();
			desabonner();
			formulaire.removeEventListener('submit', ajouter);
			mode.removeEventListener('change', changerMode);
			source?.removeEventListener('change', actualiserReglages);
			selection.demonter();
			liste.replaceChildren();
		},
	};
}
