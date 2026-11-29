import assert from 'node:assert/strict';
import test from 'node:test';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { monterEquipeManette } from '../../src/main/resources/static/js/equipe-manette.mjs';
import { monterEquipesConsole } from '../../src/main/resources/static/js/equipes-console.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const GOURMANDS = { id: 'e-1', nom: 'Les Gourmands' };
const FONDANTS = { id: 'e-2', nom: 'Les Fondants' };
const LEA = { id: 'j-lea', pseudo: 'Léa', connecte: true, equipeId: 'e-1' };

function contexteDeTest() {
	const appels = [];
	let captures = 0;
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's-1',
		envoyer: (...args) => new Promise((resoudre, rejeter) => appels.push({ args, resoudre, rejeter })),
		surEnvoi: () => {},
		resynchroniser: () => { captures++; },
	});
	return { contexte, changerEtat, appels, captures: () => captures };
}

function banc({ avecReglage = true, visible } = {}) {
	const document = creerDocument();
	const element = (balise, attribut, parent) => {
		const cree = document.createElement(balise);
		if (attribut) cree.setAttribute(attribut, '');
		parent?.append(cree);
		return cree;
	};
	const zone = element('section');
	const reglage = avecReglage ? element('select', 'data-reglage-equipes', zone) : null;
	const liste = element('ul', 'data-liste-equipes', zone);
	const formulaire = element('form', 'data-creer-equipe', zone);
	const nom = element('input', null, formulaire);
	element('button', null, formulaire).type = 'submit';
	const dialogue = element('dialog');
	const titre = element('h2', 'data-titre-suppression-equipe', dialogue);
	const annuler = element('button', 'data-annuler-suppression-equipe', dialogue);
	annuler.setAttribute('autofocus', '');
	const confirmer = element('button', 'data-confirmer-suppression-equipe', dialogue);
	document.body.append(zone, dialogue);
	const outils = contexteDeTest();
	const module = monterEquipesConsole(zone, dialogue, outils.contexte, visible ? { visible } : undefined);
	const afficher = ({ etat = 'OUVERTE', format = 'EQUIPE', creationEquipes = 'JOUEURS', equipes = [GOURMANDS, FONDANTS],
		joueurs = [LEA], delegation = null } = {}) =>
		module.afficher({ soiree: { etat, format, creationEquipes }, equipes: format === 'EQUIPE' ? equipes : undefined,
			joueurs, delegation });
	const boutons = libelle => liste.querySelectorAll('button').filter(bouton => bouton.textContent === libelle);
	return { ...outils, document, zone, reglage, liste, formulaire, nom, dialogue, titre, confirmer, module, afficher,
		boutons };
}

test('Console : le réglage de création se change en préparation ou Soirée ouverte, plus après le lancement', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher({ etat: 'PREPARATION' });
	assert.equal(b.zone.hidden, false);
	assert.equal(b.reglage.disabled, false);
	assert.equal(b.reglage.value, 'JOUEURS');

	b.reglage.value = 'ANIMATEUR';
	b.reglage.dispatchEvent({ type: 'change' });
	assert.deepEqual(b.appels[0].args.slice(0, 3), ['PUT', '/api/soirees/s-1/creation-equipes',
		{ creationEquipes: 'ANIMATEUR' }]);
	b.appels[0].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();

	b.afficher({ etat: 'EN_COURS', creationEquipes: 'ANIMATEUR' });
	assert.equal(b.reglage.disabled, true);
	b.module.demonter();
});

test('Console : l’Animateur crée, renomme et supprime une Équipe, la suppression après confirmation', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher();
	assert.deepEqual(b.liste.querySelectorAll('span').map(texte => texte.textContent),
		['Les Gourmands (1)', 'Les Fondants (0)']);

	b.nom.value = ' Les Gourmets ';
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.deepEqual(b.appels[0].args.slice(0, 3), ['POST', '/api/soirees/s-1/equipes', { nom: 'Les Gourmets' }]);
	b.appels[0].resoudre({ statut: 201, corps: { id: 'e-3', nom: 'Les Gourmets' } });
	await terminerMicrotaches();
	assert.equal(b.nom.value, '');

	const [renommerGourmands] = b.boutons('Renommer');
	renommerGourmands.click();
	const edition = b.liste.querySelectorAll('form')[0];
	assert.equal(edition.hidden, false);
	const champ = edition.querySelector('input');
	assert.equal(champ.value, 'Les Gourmands');
	champ.value = 'Les Gloutons';
	edition.dispatchEvent({ type: 'submit' });
	assert.deepEqual(b.appels[1].args.slice(0, 3), ['PUT', '/api/soirees/s-1/equipes/e-1', { nom: 'Les Gloutons' }]);
	b.appels[1].resoudre({ statut: 200, corps: { id: 'e-1', nom: 'Les Gloutons' } });
	await terminerMicrotaches();
	assert.equal(edition.hidden, true);

	const [, supprimerFondants] = b.boutons('Supprimer');
	supprimerFondants.click();
	assert.equal(b.dialogue.open, true);
	assert.equal(b.titre.textContent, 'Supprimer Les Fondants ?');
	assert.equal(b.appels.length, 2, 'rien ne part avant la confirmation');
	b.confirmer.click();
	assert.deepEqual(b.appels[2].args.slice(0, 2), ['DELETE', '/api/soirees/s-1/equipes/e-2']);
	b.module.demonter();
});

test('Console : rien en Solo ; un refus redemande une capture', async () => {
	const b = banc();
	b.changerEtat('synchronisee');
	b.afficher({ format: 'SOLO' });
	assert.equal(b.zone.hidden, true);

	b.afficher();
	b.boutons('Supprimer')[0].click();
	b.confirmer.click();
	b.appels[0].resoudre({ statut: 409, corps: { code: 'ETAT_INCOMPATIBLE', detail: 'Cette Équipe a des Points.' } });
	await terminerMicrotaches();
	assert.equal(b.captures(), 1);
	b.module.demonter();
});

test('Manette déléguée EQUIPES : le même panneau, sans réglage, pour le seul Joueur délégué', () => {
	const delegue = vue => Boolean(vue.delegation?.pouvoirs?.includes('EQUIPES'));
	const b = banc({ avecReglage: false, visible: delegue });
	b.changerEtat('synchronisee');
	b.afficher();
	assert.equal(b.zone.hidden, true, 'sans Délégation EQUIPES');

	b.afficher({ delegation: { pouvoirs: ['EQUIPES'] } });
	assert.equal(b.zone.hidden, false);
	assert.equal(b.boutons('Renommer').length, 2);
	b.module.demonter();
});

test('Manette : avec le réglage ANIMATEUR, le Joueur ne fait que rejoindre, sauf délégué EQUIPES', () => {
	const document = creerDocument();
	const zone = document.createElement('section');
	document.body.append(zone);
	const outils = contexteDeTest();
	outils.changerEtat('synchronisee');
	const module = monterEquipeManette(zone, outils.contexte);
	const afficher = (equipes, delegation = null) => module.afficher({ soiree: { etat: 'OUVERTE', format: 'EQUIPE',
		creationEquipes: 'ANIMATEUR' }, joueurId: 'j-tom', equipes, delegation,
		joueurs: [{ id: 'j-tom', pseudo: 'Tom', connecte: true, equipeId: null }] });

	afficher([]);
	assert.equal(zone.querySelector('form').hidden, true);
	assert.equal(zone.querySelector('p').textContent, 'L’Animateur prépare les Équipes. Patiente un instant.');

	afficher([GOURMANDS]);
	assert.equal(zone.querySelector('p').textContent, 'Choisis ton Équipe pour jouer.');
	assert.equal(zone.querySelector('form').hidden, true);

	afficher([GOURMANDS], { pouvoirs: ['EQUIPES'] });
	assert.equal(zone.querySelector('form').hidden, false);
	module.demonter();
});
