import { nouvelleCle } from './api.js';

const MINUTE = 60_000;
const AVANT_FIN = 5 * MINUTE;
const DELAI_MAX = 2_147_483_647;
const MESSAGE = 'Fin de la Soirée dans 5 minutes';
const formatHeure = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'short' });

export function heurePourLeChamp(heureFin) {
	const date = new Date(heureFin);
	return new Date(date.getTime() - date.getTimezoneOffset() * MINUTE).toISOString().slice(0, 16);
}

export function convertirHeureLocale(saisie) {
	if (!saisie) return null;
	const date = new Date(saisie);
	if (!Number.isFinite(date.getTime()) || heurePourLeChamp(date) !== saisie) return null;
	return date.toISOString();
}

export function prolongerHeureDeFin(heureFin, minutes) {
	return new Date(Date.parse(heureFin) + minutes * MINUTE).toISOString();
}

export function monterAvertissementDeFin(zone, maintenantServeur,
	{ programmer = setTimeout, annuler = clearTimeout } = {}) {
	let echeance;
	let rappel;

	function actualiser() {
		annuler(rappel);
		const restant = echeance - maintenantServeur();
		const visible = restant > 0 && restant <= AVANT_FIN;
		const message = visible ? MESSAGE : '';
		if (zone.textContent !== message) zone.textContent = message;
		if (restant > 0) {
			const delai = visible ? restant : restant - AVANT_FIN;
			rappel = programmer(actualiser, Math.min(delai, DELAI_MAX));
		}
	}

	return {
		afficher({ soiree }) {
			echeance = soiree.etat === 'TERMINEE' ? NaN : Date.parse(soiree.heureFin);
			actualiser();
		},
		demonter() { annuler(rappel); },
	};
}

export function monterHeureDeFinConsole(panneau, contexte) {
	const element = nom => panneau.querySelector(`[data-${nom}]`);
	const boutons = [...panneau.querySelectorAll('[data-prolonger]')];
	const autreHeure = element('autre-heure');
	const formulaire = element('saisir-heure');
	const champ = formulaire.querySelector('input');
	const valider = formulaire.querySelector('[type="submit"]');
	const heure = element('heure-fixee');
	const nonFixee = element('heure-non-fixee');
	const commandes = element('commandes-heure');
	const statut = element('statut-heure');
	const ecouteurs = new AbortController();
	const options = { signal: ecouteurs.signal };
	let soiree;
	let synchronisee = false;
	let envoi;
	let rendreLeFocus = false;

	const peutModifier = () => soiree && soiree.etat !== 'TERMINEE' && synchronisee && !envoi;

	function actualiser() {
		if (!soiree) return;
		const { heureFin, etat } = soiree;
		const terminee = etat === 'TERMINEE';
		panneau.hidden = terminee && !heureFin;
		commandes.hidden = terminee;
		heure.hidden = !heureFin;
		nonFixee.hidden = Boolean(heureFin);
		if (heureFin) {
			heure.dateTime = heureFin;
			heure.textContent = formatHeure.format(new Date(heureFin));
		}
		autreHeure.textContent = heureFin ? 'Autre heure' : 'Fixer l’heure de fin';
		for (const bouton of boutons) bouton.hidden = !heureFin;
		for (const commande of [...boutons, autreHeure, champ, valider]) commande.disabled = !peutModifier();
		if (terminee && !formulaire.hidden) fermerLaSaisie();
		if (rendreLeFocus && peutModifier()) {
			rendreLeFocus = false;
			autreHeure.focus();
		}
	}

	function annoncer(message, resultat) {
		statut.textContent = message;
		statut.className = `envoi envoi--${resultat}`;
	}

	function fermerLaSaisie() {
		formulaire.hidden = true;
		autreHeure.setAttribute('aria-expanded', 'false');
	}

	async function modifier(heureFin) {
		if (!peutModifier()) return;
		const annulation = new AbortController();
		envoi = annulation;
		actualiser();
		annoncer('Enregistrement de l’heure de fin…', 'en-cours');
		try {
			const reponse = await contexte.envoyer('PUT', `/api/soirees/${contexte.soireeId}/heure-fin`, { heureFin },
				{ entetes: { 'Idempotency-Key': nouvelleCle() }, signal: annulation.signal, annoncer: false });
			if (annulation.signal.aborted) return;
			if (reponse.statut === 200) {
				rendreLeFocus = !formulaire.hidden;
				fermerLaSaisie();
				annoncer('Heure de fin enregistrée.', 'accepte');
			} else {
				annoncer(reponse.corps?.detail ?? 'La modification a été refusée.', 'refuse');
			}
			if (reponse.statut === 200 || reponse.statut === 409 || reponse.statut >= 500) contexte.resynchroniser();
		} catch {
			if (!annulation.signal.aborted) {
				annoncer('Impossible de confirmer l’heure de fin. Vérifie l’heure affichée.', 'inconnu');
				contexte.resynchroniser();
			}
		} finally {
			envoi = undefined;
			if (!annulation.signal.aborted) actualiser();
		}
	}

	for (const bouton of boutons) bouton.addEventListener('click', () => {
		if (peutModifier() && soiree.heureFin) void modifier(prolongerHeureDeFin(soiree.heureFin, Number(bouton.dataset.prolonger)));
	}, options);
	autreHeure.addEventListener('click', () => {
		if (!peutModifier()) return;
		if (!formulaire.hidden) { fermerLaSaisie(); return; }
		statut.textContent = '';
		champ.value = soiree.heureFin ? heurePourLeChamp(soiree.heureFin) : '';
		formulaire.hidden = false;
		autreHeure.setAttribute('aria-expanded', 'true');
		champ.focus();
	}, options);
	formulaire.addEventListener('submit', evenement => {
		evenement.preventDefault();
		const heureFin = convertirHeureLocale(champ.value);
		if (heureFin) void modifier(heureFin);
		else annoncer('Choisis une date et une heure valides.', 'refuse');
	}, options);

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		actualiser();
	});
	return {
		afficher(vue) { soiree = vue.soiree; actualiser(); },
		demonter() { envoi?.abort(); ecouteurs.abort(); desabonner(); },
	};
}
