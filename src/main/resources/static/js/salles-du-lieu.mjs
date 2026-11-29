import { appeler, appelerAvecCsrf } from './api.js';
import { consulterSession, renvoyerVersConnexion } from './compte.mjs';
import { monterEcransDesSalles } from './ecrans-des-salles.mjs';
import { ouvrirDialogue } from './dialogue.mjs';
import { monterMenuCompte } from './menu-compte.mjs';

const ROUTE = '/api/salles';
const routeDeSalle = ({ id }) => `${ROUTE}/${encodeURIComponent(id)}`;

function boutonDeSalle(document, verbe, salle, action) {
	const bouton = document.createElement('button');
	bouton.type = 'button';
	bouton.className = 'bouton';
	bouton.textContent = verbe;
	bouton.setAttribute('aria-label', `${verbe} la Salle « ${salle.nom} »`);
	bouton.addEventListener('click', () => action(bouton));
	return bouton;
}

export async function monterSalles(document) {
	const element = id => document.getElementById(id);
	const liste = element('liste-salles');
	const statut = element('salles-statut');
	const ajouter = element('ajouter-salle');
	const formulaire = element('formulaire-salle');
	const champ = element('nom-salle');
	const erreurSaisie = element('saisie-erreur');
	const validerSaisie = element('valider-salle');
	const annulerSaisie = element('annuler-saisie');
	const dialogue = element('confirmation-retrait');
	const erreurRetrait = element('retrait-erreur');
	const validerRetrait = element('valider-retrait');
	const annulerRetrait = element('annuler-retrait');

	let salles = [];
	let aRenommer;
	let aRetirer;
	let declencheurSaisie;
	let enCours = false;
	let ecrans;

	function afficher(confirmation, idAFocaliser) {
		const boutonsRenommer = new Map();
		liste.replaceChildren(...salles.map((salle, index) => {
			const ligne = document.createElement('li');
			ligne.className = 'salles__ligne';
			const texte = document.createElement('div');
			const nom = document.createElement('strong');
			nom.textContent = salle.nom;
			texte.append(nom);
			if (index === 0) {
				const defaut = document.createElement('small');
				defaut.textContent = 'Salle par défaut';
				texte.append(defaut);
			}
			const actions = document.createElement('div');
			actions.className = 'salles__actions';
			const renommer = boutonDeSalle(document, 'Renommer', salle, bouton => saisir(salle, bouton));
			const retirer = boutonDeSalle(document, 'Retirer', salle, bouton => confirmerRetrait(salle, bouton));
			boutonsRenommer.set(salle.id, renommer);
			actions.append(renommer, retirer);
			const ecran = document.createElement('div');
			ecran.className = 'etat-ecran';
			ecrans?.ajouterLigne(salle, ecran);
			ligne.append(texte, actions, ecran);
			return ligne;
		}));
		liste.hidden = false;
		statut.textContent = confirmation ?? '';
		statut.className = 'envoi envoi--accepte';
		statut.hidden = !confirmation;
		if (confirmation) {
			(boutonsRenommer.get(idAFocaliser) ?? ajouter).focus();
			void ecrans?.actualiser();
		}
	}

	function saisir(salle, bouton) {
		if (enCours) return;
		aRenommer = salle;
		declencheurSaisie = bouton;
		element('saisie-titre').textContent = salle ? 'Renommer la Salle' : 'Déclarer une Salle';
		champ.value = salle?.nom ?? '';
		erreurSaisie.hidden = true;
		statut.hidden = true;
		formulaire.hidden = false;
		champ.focus();
	}

	function confirmerRetrait(salle, bouton) {
		if (enCours) return;
		aRetirer = salle;
		element('retrait-consigne').textContent =
			`Retirer « ${salle.nom} » ? Le retrait est possible si aucune Soirée n’y est en préparation, ouverte ou en cours.`;
		erreurRetrait.hidden = true;
		statut.hidden = true;
		ouvrirDialogue(dialogue, bouton);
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

	ajouter.addEventListener('click', () => saisir(null, ajouter));
	annulerSaisie.addEventListener('click', () => {
		formulaire.hidden = true;
		declencheurSaisie.focus();
	});

	formulaire.addEventListener('submit', async evenement => {
		evenement.preventDefault();
		if (enCours) return;
		enCours = validerSaisie.disabled = annulerSaisie.disabled = true;
		erreurSaisie.hidden = true;
		const resultat = await appelerAvecCsrf(aRenommer ? 'PATCH' : 'POST',
			aRenommer ? routeDeSalle(aRenommer) : ROUTE, { corps: { nom: champ.value.trim() } });
		enCours = validerSaisie.disabled = annulerSaisie.disabled = false;
		if (!resultat.ok || !resultat.corps?.id) {
			signaler(erreurSaisie, resultat, 'Impossible d’enregistrer la Salle.');
			return;
		}
		const salle = resultat.corps;
		salles = aRenommer ? salles.map(actuelle => actuelle.id === salle.id ? salle : actuelle) : [...salles, salle];
		formulaire.hidden = true;
		afficher(aRenommer ? 'Salle renommée.' : 'Salle déclarée.', salle.id);
	});

	annulerRetrait.addEventListener('click', () => dialogue.close());
	dialogue.addEventListener('cancel', evenement => {
		if (enCours) evenement.preventDefault();
	});
	validerRetrait.addEventListener('click', async () => {
		if (enCours) return;
		enCours = validerRetrait.disabled = annulerRetrait.disabled = true;
		erreurRetrait.hidden = true;
		const resultat = await appelerAvecCsrf('DELETE', routeDeSalle(aRetirer));
		enCours = validerRetrait.disabled = annulerRetrait.disabled = false;
		if (!resultat.ok) {
			signaler(erreurRetrait, resultat, 'Impossible de retirer la Salle.');
			return;
		}
		salles = salles.filter(salle => salle.id !== aRetirer.id);
		liste.replaceChildren();
		dialogue.close();
		formulaire.hidden = true;
		afficher('Salle retirée.');
	});

	const session = await consulterSession();
	if (session.statut === 401) return;
	if (session.ok) monterMenuCompte(document.querySelector('[data-menu-compte]'), { nom: session.corps.nom });
	const resultat = session.ok ? await appeler('GET', ROUTE) : session;
	if (!resultat.ok || !Array.isArray(resultat.corps?.salles)) {
		statut.className = 'envoi envoi--refuse';
		signaler(statut, resultat, 'Impossible de charger les Salles. Recharge la page.');
		return;
	}
	salles = resultat.corps.salles;
	ecrans = monterEcransDesSalles(document);
	document.defaultView.addEventListener('pagehide', evenement => {
		if (!evenement.persisted) ecrans.demonter();
	});
	ajouter.hidden = false;
	afficher();
}

if (globalThis.document?.getElementById('liste-salles')) void monterSalles(globalThis.document);
