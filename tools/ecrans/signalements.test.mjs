import assert from 'node:assert/strict';
import test from 'node:test';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { monterSignalementsConsole } from '../../src/main/resources/static/js/signalements-console.mjs';
import { monterSignalementManette, monterAvertissementManette } from '../../src/main/resources/static/js/signalement-manette.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const LEA = { id: 'j-lea', pseudo: 'Léa', connecte: true };
const TOM = { id: 'j-tom', pseudo: 'Tom', connecte: true };

test('Console : affiche les Signalements regroupés et permet Avertir ou Classer sans suite', async () => {
	const document = creerDocument();
	const section = document.createElement('section');
	const titre = document.createElement('h2');
	titre.setAttribute('data-titre-signalements', '');
	const liste = document.createElement('ul');
	liste.setAttribute('data-liste-signalements', '');
	section.append(titre, liste);
	document.body.append(section);

	const appels = [];
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's-1',
		envoyer: (...args) => new Promise((resoudre) => appels.push({ args, resoudre })),
	});
	changerEtat('synchronisee');

	const module = monterSignalementsConsole(section, null, contexte);
	module.afficher({ soiree: { etat: 'OUVERTE' }, signalements: [] });
	assert.equal(section.hidden, true);

	module.afficher({
		soiree: { etat: 'EN_COURS' },
		signalements: [{ joueurId: 'j-tom', pseudo: 'Tom', nombre: 2, motifs: ['Pseudo déplacé'] }],
	});
	assert.equal(section.hidden, false);
	assert.equal(titre.textContent, 'Signalements (2)');
	assert.match(liste.textContent, /Tom \(2\) — Pseudo déplacé/);

	const boutons = liste.querySelectorAll('button');
	assert.equal(boutons.length, 3);
	boutons[0].click(); // Avertir
	assert.deepEqual(appels[0].args.slice(0, 3), ['PUT', '/api/soirees/s-1/avertissements/j-tom', null]);
	appels[0].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();

	boutons[2].click(); // Classer sans suite
	assert.deepEqual(appels[1].args.slice(0, 3), ['DELETE', '/api/soirees/s-1/signalements/j-tom', null]);
	appels[1].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();
	module.demonter();
});

test('Manette : permet de signaler un autre Joueur et bloque l’écran lors d’un Avertissement', async () => {
	const document = creerDocument();
	const zoneSignalement = document.createElement('div');
	const zoneAvertissement = document.createElement('section');
	const principale = document.createElement('section');
	principale.setAttribute('data-principale', '');
	document.body.append(zoneSignalement, zoneAvertissement, principale);

	const appels = [];
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's-1',
		envoyer: (...args) => new Promise((resoudre) => appels.push({ args, resoudre })),
	});
	changerEtat('synchronisee');

	const signalement = monterSignalementManette(zoneSignalement, contexte);
	const avertissement = monterAvertissementManette(zoneAvertissement, contexte);

	const vue = { soiree: { etat: 'EN_COURS' }, joueurId: 'j-lea', joueurs: [LEA, TOM], averti: false };
	signalement.afficher(vue);
	avertissement.afficher(vue);

	assert.equal(zoneSignalement.hidden, false);
	assert.equal(zoneAvertissement.hidden, true);
	assert.equal(document.body.classList.contains('manette--averti'), false);

	// Léa ne voit que Tom dans la liste des Joueurs à signaler
	const options = zoneSignalement.querySelectorAll('option');
	assert.deepEqual(options.map(o => o.value), ['', 'j-tom']);
	zoneSignalement.querySelector('select').value = 'j-tom'; // aucun Joueur n'est présélectionné

	const inputMotif = zoneSignalement.querySelector('#signalement-motif');
	inputMotif.value = 'Pseudo gênant';
	zoneSignalement.querySelector('form').dispatchEvent({ type: 'submit', preventDefault() {} });
	assert.deepEqual(appels[0].args.slice(0, 3), ['PUT', '/api/soirees/s-1/signalements/j-tom', { motif: 'Pseudo gênant' }]);
	appels[0].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();

	// Réception d'un Avertissement : l'écran « Change de pseudo » bloque la Manette
	avertissement.afficher({ ...vue, averti: true });
	assert.equal(zoneAvertissement.hidden, false);
	assert.equal(document.body.classList.contains('manette--averti'), true);

	const inputPseudo = zoneAvertissement.querySelector('#nouveau-pseudo-manette');
	inputPseudo.value = 'LéaSage';
	zoneAvertissement.querySelector('form').dispatchEvent({ type: 'submit', preventDefault() {} });
	assert.deepEqual(appels[1].args.slice(0, 3), ['PUT', '/api/soirees/s-1/pseudo', { pseudo: 'LéaSage' }]);
	appels[1].resoudre({ statut: 200, corps: { id: 'j-lea', pseudo: 'LéaSage', connecte: true } });
	await terminerMicrotaches();

	// Une fois le nouveau pseudo accepté, la Manette débloque le jeu
	avertissement.afficher({ ...vue, averti: false });
	assert.equal(zoneAvertissement.hidden, true);
	assert.equal(document.body.classList.contains('manette--averti'), false);

	signalement.demonter();
	avertissement.demonter();
});
