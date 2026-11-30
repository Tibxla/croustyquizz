import test from 'node:test';
import assert from 'node:assert/strict';

import {
	calculerRepartition,
	formaterSecondesRestantes,
	routePilotageManche,
	routeReponseQuiz,
} from '../../src/main/resources/static/js/modes/quiz/commun.mjs';

function creerElement(tag) {
	const ecouteurs = new Map();
	return {
		tagName: tag.toUpperCase(),
		className: '',
		textContent: '',
		disabled: false,
		children: [],
		attrs: new Map(),
		setAttribute(k, v) { this.attrs.set(k, v); },
		getAttribute(k) { return this.attrs.get(k); },
		addEventListener(type, fn) {
			if (!ecouteurs.has(type)) ecouteurs.set(type, []);
			ecouteurs.get(type).push(fn);
		},
		click() {
			for (const fn of ecouteurs.get('click') || []) fn();
		},
		replaceChildren(...enfants) {
			this.children = enfants;
		},
	};
}

function creerZone() {
	const doc = { createElement: (tag) => creerElement(tag) };
	return {
		ownerDocument: doc,
		children: [],
		replaceChildren(...enfants) {
			this.children = enfants;
		},
	};
}

test('commun.mjs formate les secondes et calcule la répartition exacte', () => {
	assert.equal(formaterSecondesRestantes(19900), 19);
	assert.equal(formaterSecondesRestantes(-500), 0);
	assert.equal(routeReponseQuiz('s1', 'm1', 'e1'), '/api/soirees/s1/manches/m1/questions/e1/reponses');
	assert.equal(routePilotageManche('s1', 'm1'), '/api/soirees/s1/manches/m1/commandes');

	const props = [
		{ id: 'p1', texte: 'Paris' },
		{ id: 'p2', texte: 'Lyon' },
	];
	const correction = {
		propositionJusteId: 'p1',
		repartition: [
			{ propositionId: 'p1', nombreReponses: 3 },
			{ propositionId: 'p2', nombreReponses: 1 },
		],
	};
	const rep = calculerRepartition(props, correction);
	assert.equal(rep[0].pourcentage, 75);
	assert.equal(rep[0].estJuste, true);
	assert.equal(rep[1].pourcentage, 25);
	assert.equal(rep[1].estJuste, false);
});

test('manette.mjs affiche la question, envoie une réponse avec Idempotency-Key et démonte proprement', async () => {
	const { monter } = await import('../../src/main/resources/static/js/modes/quiz/manette.mjs');
	const zones = { principale: creerZone() };
	const envois = [];
	const contexte = {
		soireeId: 'soiree-1',
		surEtatConnexion(cb) {
			cb('synchronisee');
			return () => {};
		},
		async envoyer(methode, chemin, corps, opts) {
			envois.push({ methode, chemin, corps, opts });
			return { statut: 200, corps: { envoiId: corps.envoiId } };
		},
	};

	const module = monter(zones, contexte);
	const vue = {
		modeEnCours: 'QUIZ',
		mancheActive: { id: 'manche-1' },
		quiz: {
			phase: 'QUESTION_OUVERTE',
			tempsRestantMs: 15000,
			question: {
				etapeId: 'etape-1',
				numero: 1,
				total: 3,
				enonce: 'Capitale de la France ?',
				propositions: [
					{ id: 'p1', texte: 'Paris' },
					{ id: 'p2', texte: 'Lyon' },
				],
			},
		},
	};
	module.afficher(vue, { source: 'capture', type: 'capture' });

	const conteneur = zones.principale.children[0];
	const enonceEl = conteneur.children[1];
	const listeProps = conteneur.children[2];
	assert.equal(enonceEl.textContent, 'Capitale de la France ?');
	assert.equal(listeProps.children.length, 2);
	assert.equal(listeProps.children[0].textContent, 'A. Paris');
	assert.equal(listeProps.children[0].disabled, false);

	listeProps.children[0].click();
	await new Promise((r) => setTimeout(r, 10));

	assert.equal(envois.length, 1);
	assert.equal(envois[0].methode, 'POST');
	assert.equal(envois[0].chemin, '/api/soirees/soiree-1/manches/manche-1/questions/etape-1/reponses');
	assert.ok(envois[0].opts.entetes['Idempotency-Key']);
	assert.equal(envois[0].corps.propositionId, 'p1');

	module.demonter();
	assert.deepEqual(zones.principale.children, []);
});

test('ecran.mjs affiche la question puis la répartition des votes en correction', async () => {
	const { monter } = await import('../../src/main/resources/static/js/modes/quiz/ecran.mjs');
	const zones = { principale: creerZone(), laterale: creerZone() };
	const module = monter(zones, {});

	module.afficher({
		modeEnCours: 'QUIZ',
		classement: [{ nom: 'Alice', points: 100 }],
		quiz: {
			phase: 'CORRECTION',
			question: {
				numero: 1,
				total: 3,
				enonce: 'Capitale ?',
				propositions: [
					{ id: 'p1', texte: 'Paris' },
					{ id: 'p2', texte: 'Lyon' },
				],
			},
			correction: {
				propositionJusteId: 'p1',
				repartition: [
					{ propositionId: 'p1', nombreReponses: 2 },
					{ propositionId: 'p2', nombreReponses: 0 },
				],
			},
		},
	});

	const conteneur = zones.principale.children[0];
	const listeProps = conteneur.children[2];
	assert.equal(listeProps.children[0].textContent, 'A. Paris ✓ (2 — 100%)');
	assert.equal(listeProps.children[1].textContent, 'B. Lyon (0 — 0%)');
	assert.equal(zones.laterale.children[1].children[0].textContent, 'Alice — 100 pts');

	module.demonter();
	assert.deepEqual(zones.principale.children, []);
	assert.deepEqual(zones.laterale.children, []);
});

test('console.mjs pilote la manche et démonte ses zones', async () => {
	const { monter } = await import('../../src/main/resources/static/js/modes/quiz/console.mjs');
	const zones = { principale: creerZone(), laterale: creerZone() };
	const envois = [];
	const contexte = {
		soireeId: 'soiree-1',
		surEtatConnexion: (cb) => { cb('synchronisee'); return () => {}; },
		async envoyer(methode, chemin, corps, opts) {
			envois.push({ methode, chemin, corps, opts });
			return { statut: 200, corps: {} };
		},
	};

	const module = monter(zones, contexte);
	module.afficher({
		modeEnCours: 'QUIZ',
		mancheActive: { id: 'manche-1' },
		quiz: {
			phase: 'QUESTION_OUVERTE',
			tempsRestantMs: 10000,
			question: { etapeId: 'e1', numero: 1, total: 3, enonce: 'Q1', propositions: [] },
		},
	});

	const conteneur = zones.principale.children[0];
	const actions = conteneur.children[4];
	const btnPasser = actions.children[0];
	assert.equal(btnPasser.textContent, 'Clôturer la question');
	btnPasser.click();
	await new Promise((r) => setTimeout(r, 10));

	assert.equal(envois.length, 1);
	assert.equal(envois[0].corps.action, 'PASSER_ETAPE');
	assert.equal(envois[0].corps.etapeId, 'e1');

	module.demonter();
	assert.deepEqual(zones.principale.children, []);
	assert.deepEqual(zones.laterale.children, []);
});
