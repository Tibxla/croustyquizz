import assert from 'node:assert/strict';
import test from 'node:test';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { afficherExclusion, TITRE_EXCLUSION } from '../../src/main/resources/static/js/exclusion-manette.mjs';
import { monterJoueursConsole } from '../../src/main/resources/static/js/joueurs-console.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const LEA = { id: 'j-lea', pseudo: 'Léa', connecte: true };
const TOM = { id: 'j-tom', pseudo: 'Tom', connecte: false };
const NINA = { id: 'j-nina', pseudo: 'Nina', connecte: true };

function banc() {
	const document = creerDocument();
	const details = document.createElement('details');
	const titre = document.createElement('summary');
	const liste = document.createElement('ul');
	details.append(titre, liste);
	const dialogue = document.createElement('dialog');
	const creer = (attribut) => {
		const element = document.createElement(attribut === 'data-titre-exclusion' ? 'h2' : 'button');
		element.setAttribute(attribut, '');
		dialogue.append(element);
		return element;
	};
	const titreDialogue = creer('data-titre-exclusion');
	const annuler = creer('data-annuler-exclusion');
	annuler.setAttribute('autofocus', '');
	const confirmer = creer('data-confirmer-exclusion');
	document.body.append(details, dialogue);
	const appels = [];
	const annonces = [];
	let captures = 0;
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's-1',
		envoyer: (...args) => new Promise((resoudre, rejeter) => appels.push({ args, resoudre, rejeter })),
		surEnvoi: (etat, detail) => annonces.push({ etat, detail }),
		resynchroniser: () => { captures++; },
	});
	const module = monterJoueursConsole(liste, dialogue, contexte, { repli: titre });
	const afficher = (joueurs, etat = 'EN_COURS') => module.afficher({ soiree: { etat }, joueurs });
	const boutons = () => liste.querySelectorAll('button');
	return { document, titre, liste, dialogue, titreDialogue, annuler, confirmer, appels, annonces, module, afficher,
		boutons, changerEtat, captures: () => captures };
}

test('Console : en Format Équipe, les Joueurs se groupent sous leur Équipe, puis « Sans Équipe »', () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.module.afficher({ soiree: { etat: 'OUVERTE' }, equipes: [{ id: 'e-1', nom: 'Les Croustillants' }],
		joueurs: [{ ...LEA, equipeId: 'e-1' }, { ...TOM, equipeId: null }, { ...NINA, equipeId: 'e-1' }] });

	assert.deepEqual(b.liste.querySelectorAll('li').map(ligne => ligne.querySelector('span')?.textContent ?? ligne.textContent),
		['Les Croustillants (2)', 'Léa · connecté', 'Nina · connecté', 'Sans Équipe (1)', 'Tom · déconnecté']);
	assert.equal(b.boutons().length, 3, 'un bouton Exclure par Joueur, aucun sur les titres');
	b.module.demonter();
});

test('Console : chaque Joueur a son bouton Exclure, avec une confirmation avant l’envoi', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher([LEA, TOM]);
	assert.deepEqual(b.liste.querySelectorAll('span').map(texte => texte.textContent),
		['Léa · connecté', 'Tom · déconnecté']);
	const [, exclureTom] = b.boutons();
	assert.equal(exclureTom.getAttribute('aria-label'), 'Exclure Tom');

	exclureTom.click();
	assert.equal(b.dialogue.open, true);
	assert.equal(b.titreDialogue.textContent, 'Exclure Tom ?');
	assert.equal(b.appels.length, 0, 'rien ne part avant la confirmation');
	b.annuler.click();
	assert.equal(b.dialogue.open, false);
	assert.equal(b.appels.length, 0);

	exclureTom.click();
	b.confirmer.click();
	assert.equal(b.appels.length, 1);
	assert.deepEqual(b.appels[0].args.slice(0, 3), ['PUT', '/api/soirees/s-1/exclusions/j-tom', null]);
	assert.equal(b.annonces.at(-1).etat, 'en-cours');
	b.appels[0].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();
	assert.equal(b.captures(), 0, 'la vue suit par joueurs-modifies, sans capture');
	b.module.demonter();
});

test('Console : le Joueur exclu disparaît et le focus passe au suivant, puis au titre de la liste', () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher([LEA, TOM, NINA]);
	const [exclureLea, exclureTom, exclureNina] = b.boutons();

	exclureTom.focus();
	b.afficher([LEA, NINA]);
	assert.deepEqual(b.boutons(), [exclureLea, exclureNina], 'les lignes restantes ne sont pas recréées');
	assert.equal(b.document.activeElement, exclureNina);

	b.afficher([]);
	assert.equal(b.liste.querySelectorAll('li').map(ligne => ligne.textContent).join(), 'Aucun Joueur pour le moment.');
	assert.equal(b.document.activeElement, b.titre);
	b.module.demonter();
});

test('Console : un Joueur qui se connecte ou se déconnecte ne fait pas perdre le focus d’un bouton Exclure', () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher([LEA, TOM]);
	const [, exclureTom] = b.boutons();
	exclureTom.focus();

	b.afficher([{ ...LEA, connecte: false }, TOM]);

	assert.equal(b.document.activeElement, exclureTom);
	b.module.demonter();
});

test('Console : pas d’Exclusion hors Soirée ouverte ou en cours, ni sans vue synchronisée', () => {
	const b = banc();
	b.afficher([LEA]);
	const [exclureLea] = b.boutons();
	assert.equal(exclureLea.getAttribute('aria-disabled'), 'true');
	exclureLea.click();
	assert.equal(b.dialogue.open, false);

	b.changerEtat('synchronisee');
	assert.equal(exclureLea.getAttribute('aria-disabled'), 'false');
	exclureLea.click();
	assert.equal(b.dialogue.open, true);
	// La Soirée se termine pendant la confirmation : le dialogue se ferme, le bouton disparaît.
	b.afficher([LEA], 'TERMINEE');
	assert.equal(b.dialogue.open, false);
	assert.equal(exclureLea.hidden, true);
	b.module.demonter();
});

test('Console : un refus ou une panne redemande une capture', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher([LEA, TOM]);
	b.boutons()[1].click();
	b.confirmer.click();
	b.appels[0].resoudre({ statut: 409, corps: { code: 'ETAT_INCOMPATIBLE', detail: 'Soirée terminée.' } });
	await terminerMicrotaches();
	assert.equal(b.captures(), 1);

	b.boutons()[1].click();
	b.confirmer.click();
	b.appels[1].rejeter(new TypeError('Failed to fetch'));
	await terminerMicrotaches();
	assert.equal(b.captures(), 2);
	b.module.demonter();
});

test('Manette : l’écran d’Exclusion remplace la Manette, sans reprise, et prend le focus', () => {
	const document = creerDocument();
	const manette = document.createElement('main');
	const buzzer = document.createElement('button');
	buzzer.textContent = 'Buzzer';
	manette.append(buzzer);
	document.body.append(manette);

	const annonce = afficherExclusion(manette);

	assert.deepEqual(manette.children, [annonce]);
	assert.equal(annonce.getAttribute('role'), 'alert');
	const titre = annonce.querySelector('h1');
	assert.equal(titre.textContent, TITRE_EXCLUSION);
	assert.equal(document.activeElement, titre);
	assert.equal(annonce.querySelectorAll('button').length, 0, 'aucun bouton de reprise');
	assert.equal(annonce.querySelector('a').getAttribute('href'), '/rejoindre.html');
});

test('Console : une confirmation annulée ne vise jamais un autre Joueur, quel que soit le déclencheur', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher([LEA, TOM]);
	b.boutons()[0].click(); // Exclure Léa depuis la liste
	assert.equal(b.titreDialogue.textContent, 'Exclure Léa ?');
	b.annuler.click();
	assert.equal(b.dialogue.open, false);

	b.module.demanderExclusion(TOM.id, TOM.pseudo, b.boutons()[1]); // Exclure Tom depuis les Signalements
	assert.equal(b.titreDialogue.textContent, 'Exclure Tom ?');
	b.afficher([LEA, TOM]); // un événement de la Soirée n'efface pas une confirmation ouverte par les Signalements
	assert.equal(b.dialogue.open, true);
	b.confirmer.click();
	assert.equal(b.appels.length, 1);
	assert.deepEqual(b.appels[0].args.slice(0, 2), ['PUT', '/api/soirees/s-1/exclusions/j-tom']);
	b.appels[0].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();
	b.module.demonter();
});