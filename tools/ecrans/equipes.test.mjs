import assert from 'node:assert/strict';
import test from 'node:test';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { monterEquipeManette } from '../../src/main/resources/static/js/equipe-manette.mjs';
import { decrireJoueurs, joueursAvecEquipe } from '../../src/main/resources/static/js/vue-commune.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const CROUSTILLANTS = { id: 'e-1', nom: 'Les Croustillants' };
const FONDANTS = { id: 'e-2', nom: 'Les Fondants' };
const lea = (equipeId = 'e-1') => ({ id: 'j-lea', pseudo: 'Léa', connecte: true, equipeId });
const tom = { id: 'j-tom', pseudo: 'Tom', connecte: false, equipeId: 'e-1' };
const sam = { id: 'j-sam', pseudo: 'Sam', connecte: true, equipeId: null };

test('Liste des Joueurs : groupée par Équipe en Format Équipe, puis « Sans Équipe »', () => {
	const vue = { equipes: [CROUSTILLANTS, FONDANTS], joueurs: [lea(), tom, sam] };
	assert.deepEqual(decrireJoueurs(vue), ['Les Croustillants (2) : Léa, Tom', 'Les Fondants (0)', 'Sans Équipe (1) : Sam']);
	assert.deepEqual(decrireJoueurs(vue, { animateur: true }),
		['Les Croustillants (2) : Léa, Tom (déconnecté)', 'Les Fondants (0)', 'Sans Équipe (1) : Sam']);
	// En Solo, la vue n'a pas d'Équipes : une ligne par Joueur, comme avant.
	assert.deepEqual(decrireJoueurs({ joueurs: [lea(undefined), tom] }), ['Léa', 'Tom']);
});

const rejoindre = b => b.zone.querySelectorAll('button').filter(bouton => bouton.type === 'button');

function banc() {
	const document = creerDocument();
	const zone = document.createElement('section');
	document.body.append(zone);
	const appels = [];
	let captures = 0;
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's-1',
		envoyer: (...args) => new Promise((resoudre, rejeter) => appels.push({ args, resoudre, rejeter })),
		surEnvoi: () => {},
		resynchroniser: () => { captures++; },
	});
	const module = monterEquipeManette(zone, contexte);
	const afficher = ({ etat = 'OUVERTE', format = 'EQUIPE', equipes = [CROUSTILLANTS, FONDANTS], joueurs } = {}) =>
		module.afficher({ soiree: { etat, format }, joueurId: 'j-lea', equipes: format === 'EQUIPE' ? equipes : undefined,
			joueurs });
	return { document, zone, appels, module, afficher, changerEtat, captures: () => captures };
}

test('Manette : sans Équipe, le Joueur rejoint une Équipe de la liste ou en crée une', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher({ joueurs: [lea(null), tom] });
	assert.equal(b.zone.hidden, false);
	assert.equal(b.zone.querySelector('p').textContent, 'Choisis ton Équipe pour jouer.');
	const [rejoindreCroustillants] = rejoindre(b);
	assert.equal(rejoindreCroustillants.textContent, 'Rejoindre Les Croustillants (1)');

	rejoindreCroustillants.click();
	assert.deepEqual(b.appels[0].args.slice(0, 3), ['PUT', '/api/soirees/s-1/equipe', { equipeId: 'e-1' }]);
	b.appels[0].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();

	b.zone.querySelector('input').value = '  Les Gourmands ';
	b.zone.querySelector('form').dispatchEvent({ type: 'submit' });
	assert.deepEqual(b.appels[1].args.slice(0, 3), ['POST', '/api/soirees/s-1/equipes', { nom: 'Les Gourmands' }]);
	b.appels[1].resoudre({ statut: 201, corps: { id: 'e-3', nom: 'Les Gourmands' } });
	await terminerMicrotaches();
	assert.equal(b.zone.querySelector('input').value, '');
	assert.equal(b.captures(), 0, 'la vue suit par joueurs-modifies');
	b.module.demonter();
});

test('Manette : l’Équipe choisie est nommée, et figée une fois la Soirée lancée', () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher({ joueurs: [lea(), tom] });
	assert.equal(b.zone.querySelector('p').textContent, 'Tu joues avec Les Croustillants.');
	assert.deepEqual(rejoindre(b).map(bouton => bouton.textContent), ['Rejoindre Les Fondants (0)']);

	b.afficher({ etat: 'EN_COURS', joueurs: [lea(), tom] });
	assert.equal(b.zone.querySelector('ul').hidden, true);
	assert.equal(b.zone.querySelector('form').hidden, true);

	// Un retardataire sans Équipe choisit encore la sienne pendant la Soirée.
	b.afficher({ etat: 'EN_COURS', joueurs: [lea(null), tom] });
	assert.equal(b.zone.querySelector('form').hidden, false);
	b.module.demonter();
});

test('Manette : rien en Solo, rien avant la synchronisation, et un refus redemande une capture', async () => {
	const b = banc();
	b.afficher({ format: 'SOLO', joueurs: [lea(undefined)] });
	assert.equal(b.zone.hidden, true);

	b.afficher({ joueurs: [lea(null)] });
	rejoindre(b)[0].click();
	assert.equal(b.appels.length, 0, 'vue non synchronisée');

	b.changerEtat('synchronisee');
	b.zone.querySelector('input').value = 'Les Croustillants';
	b.zone.querySelector('form').dispatchEvent({ type: 'submit' });
	b.appels[0].resoudre({ statut: 409, corps: { code: 'NOM_DEJA_PRIS', detail: 'Ce nom d’Équipe est déjà pris.' } });
	await terminerMicrotaches();
	assert.equal(b.captures(), 1);
	assert.equal(b.zone.querySelector('input').value, 'Les Croustillants', 'la saisie reste pour la corriger');
	b.module.demonter();
});

test('Écran de salle : « Sans Équipe » en tête des quatre lignes, et l’Équipe de chaque arrivée à l’accueil', () => {
	const vue = { equipes: [CROUSTILLANTS, FONDANTS], joueurs: [lea(), tom, sam] };
	assert.deepEqual(decrireJoueurs(vue, { sansEquipeEnTete: true }),
		['Sans Équipe (1) : Sam', 'Les Croustillants (2) : Léa, Tom', 'Les Fondants (0)']);
	assert.deepEqual(joueursAvecEquipe(vue).map(joueur => joueur.pseudo),
		['Léa · Les Croustillants', 'Tom · Les Croustillants', 'Sam']);
	assert.equal(joueursAvecEquipe({ joueurs: [tom] })[0].pseudo, 'Tom', 'en Solo, le pseudo seul');
});

test('Manette : quand l’Équipe d’une retardataire se fige, le focus passe au statut, jamais à la page', () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher({ etat: 'EN_COURS', joueurs: [lea(null), tom] });
	const [rejoindreCroustillants] = rejoindre(b);
	rejoindreCroustillants.focus();

	b.afficher({ etat: 'EN_COURS', joueurs: [lea(), tom] });

	assert.equal(b.zone.querySelector('form').hidden, true);
	assert.equal(b.document.activeElement, b.zone.querySelector('p'));
	b.module.demonter();
});
