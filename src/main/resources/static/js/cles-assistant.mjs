// Clés d'Assistant du Lieu (#363, ADR 0016) : générer une Clé nommée, la montrer une seule fois, lister et révoquer.
import { appeler, appelerAvecCsrf } from './api.js';
import { consulterSession, renvoyerVersConnexion } from './compte.mjs';
import { ouvrirDialogue } from './dialogue.mjs';
import { monterMenuCompte } from './menu-compte.mjs';

const ROUTE = '/api/assistant/cles';
const routeDeCle = ({ id }) => `${ROUTE}/${encodeURIComponent(id)}`;
const calendrier = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeZone: 'Europe/Paris' });
const horodatage = new Intl.DateTimeFormat('fr-FR', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Europe/Paris' });

/** Ligne secondaire d'une Clé : préfixe, créateur, date et dernière utilisation. */
export function decrireCle(cle) {
	const utilisation = cle.derniereUtilisation
		? `utilisée le ${horodatage.format(new Date(cle.derniereUtilisation))}` : 'jamais utilisée';
	return `${cle.prefixe}… · créée par ${cle.creePar} le ${calendrier.format(new Date(cle.creeeLe))} · ${utilisation}`;
}

export async function monterClesAssistant(document, {
	copier = texte => navigator.clipboard.writeText(texte), origine = globalThis.location?.origin,
} = {}) {
	const element = id => document.getElementById(id);
	// L'Assistant se connecte à cette adresse, avec la Clé en Bearer (docs/assistant.md).
	element('adresse-mcp').textContent = `${origine}/mcp`;
	const liste = element('liste-cles');
	const statut = element('cles-statut');
	const generer = element('generer-cle');
	const formulaire = element('formulaire-cle');
	const champ = element('nom-cle');
	const erreurSaisie = element('saisie-erreur');
	const validerSaisie = element('valider-cle');
	const annulerSaisie = element('annuler-saisie');
	const generee = element('cle-generee');
	const secret = element('secret-cle');
	const copieStatut = element('copie-statut');
	const dialogue = element('confirmation-revocation');
	const erreurRevocation = element('revocation-erreur');
	const validerRevocation = element('valider-revocation');
	const annulerRevocation = element('annuler-revocation');

	let cles = [];
	let aRevoquer;
	let enCours = false;

	function annoncer(message) {
		statut.textContent = message ?? '';
		statut.className = 'envoi envoi--accepte';
		statut.hidden = !message;
	}

	function afficher(message) {
		liste.replaceChildren(...cles.map(cle => {
			const ligne = document.createElement('li');
			ligne.className = 'salles__ligne';
			const texte = document.createElement('div');
			const nom = document.createElement('strong');
			nom.textContent = cle.nom;
			const details = document.createElement('small');
			details.textContent = decrireCle(cle);
			texte.append(nom, details);
			const actions = document.createElement('div');
			actions.className = 'salles__actions';
			const revoquer = document.createElement('button');
			revoquer.type = 'button';
			revoquer.className = 'bouton';
			revoquer.textContent = 'Révoquer';
			revoquer.setAttribute('aria-label', `Révoquer la Clé « ${cle.nom} »`);
			revoquer.addEventListener('click', () => confirmerRevocation(cle, revoquer));
			actions.append(revoquer);
			ligne.append(texte, actions);
			return ligne;
		}));
		liste.hidden = cles.length === 0;
		annoncer(message ?? (cles.length === 0 ? 'Aucune Clé : ton Lieu n’est relié à aucun Assistant.' : ''));
	}

	function signaler(erreur, resultat, message) {
		if (resultat.statut === 401) {
			renvoyerVersConnexion();
			return;
		}
		erreur.textContent = resultat.detail ?? (resultat.code === 'RESEAU_INDISPONIBLE'
			? 'Confirmation indisponible. Recharge la page pour vérifier.' : message);
		erreur.hidden = false;
	}

	function confirmerRevocation(cle, bouton) {
		if (enCours) return;
		aRevoquer = cle;
		element('revocation-consigne').textContent =
			`Révoquer « ${cle.nom} » ? L’Assistant qui l’utilise ne pourra plus agir pour le Lieu.`;
		erreurRevocation.hidden = true;
		ouvrirDialogue(dialogue, bouton);
	}

	generer.addEventListener('click', () => {
		if (enCours) return;
		champ.value = '';
		erreurSaisie.hidden = true;
		generee.hidden = true;
		secret.value = '';
		formulaire.hidden = false;
		champ.focus();
	});
	annulerSaisie.addEventListener('click', () => {
		formulaire.hidden = true;
		generer.focus();
	});

	formulaire.addEventListener('submit', async evenement => {
		evenement.preventDefault();
		if (enCours) return;
		enCours = validerSaisie.disabled = annulerSaisie.disabled = true;
		erreurSaisie.hidden = true;
		const resultat = await appelerAvecCsrf('POST', ROUTE, { corps: { nom: champ.value.trim() } });
		enCours = validerSaisie.disabled = annulerSaisie.disabled = false;
		if (!resultat.ok || typeof resultat.corps?.cle !== 'string' || !resultat.corps.fiche?.id) {
			signaler(erreurSaisie, resultat, 'Impossible de générer la Clé.');
			return;
		}
		cles = [resultat.corps.fiche, ...cles];
		formulaire.hidden = true;
		afficher('Clé générée.');
		secret.value = resultat.corps.cle;
		copieStatut.hidden = true;
		generee.hidden = false;
		element('cle-generee-titre').focus();
	});

	element('copier-cle').addEventListener('click', async () => {
		try {
			await copier(secret.value);
			copieStatut.textContent = 'Clé copiée.';
			copieStatut.className = 'envoi envoi--accepte';
		} catch {
			secret.select?.();
			copieStatut.textContent = 'Copie impossible : sélectionne la Clé et copie-la à la main.';
			copieStatut.className = 'envoi envoi--refuse';
		}
		copieStatut.hidden = false;
	});
	function oublierSecret() {
		secret.value = '';
		generee.hidden = true;
	}
	element('fermer-cle').addEventListener('click', () => {
		oublierSecret();
		generer.focus();
	});

	annulerRevocation.addEventListener('click', () => dialogue.close());
	dialogue.addEventListener('cancel', evenement => {
		if (enCours) evenement.preventDefault();
	});
	validerRevocation.addEventListener('click', async () => {
		if (enCours) return;
		enCours = validerRevocation.disabled = annulerRevocation.disabled = true;
		erreurRevocation.hidden = true;
		const resultat = await appelerAvecCsrf('DELETE', routeDeCle(aRevoquer));
		enCours = validerRevocation.disabled = annulerRevocation.disabled = false;
		if (resultat.statut === 404) {
			// Déjà révoquée, ou hors du Lieu de la session (autre onglet) : seule la liste rechargée dit ce qui reste actif.
			dialogue.close();
			await charger('Révocation non confirmée : voici les Clés encore actives du Lieu.');
			generer.focus();
			return;
		}
		if (!resultat.ok) {
			signaler(erreurRevocation, resultat, 'Impossible de révoquer la Clé.');
			return;
		}
		cles = cles.filter(cle => cle.id !== aRevoquer.id);
		dialogue.close();
		afficher('Clé révoquée.');
		generer.focus();
	});

	async function charger(message) {
		const resultat = await appeler('GET', ROUTE);
		if (resultat.statut === 404) {
			generer.hidden = true;
			liste.hidden = true;
			annoncer('L’Assistant n’est pas encore disponible sur ce serveur.');
			return;
		}
		if (!resultat.ok || !Array.isArray(resultat.corps?.cles)) {
			liste.hidden = true;
			statut.className = 'envoi envoi--refuse';
			signaler(statut, resultat, 'Impossible de charger les Clés. Recharge la page.');
			return;
		}
		cles = resultat.corps.cles;
		generer.hidden = false;
		afficher(message);
	}

	// Une Console peut être partagée : le secret ne survit pas à la page, même dans le cache de navigation, et un
	// retour arrière revalide la session et la liste.
	document.defaultView?.addEventListener('pagehide', oublierSecret);
	document.defaultView?.addEventListener('pageshow', async evenement => {
		if (!evenement.persisted) return;
		oublierSecret();
		formulaire.hidden = true;
		const session = await consulterSession();
		if (session.ok) await charger();
	});

	const session = await consulterSession();
	if (session.statut === 401) return;
	if (!session.ok) {
		statut.className = 'envoi envoi--refuse';
		signaler(statut, session, 'Impossible de charger les Clés. Recharge la page.');
		return;
	}
	monterMenuCompte(document.querySelector('[data-menu-compte]'), { nom: session.corps.nom });
	await charger();
}

if (globalThis.document?.getElementById('liste-cles')) void monterClesAssistant(globalThis.document);
