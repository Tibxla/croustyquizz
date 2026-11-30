import assert from 'node:assert/strict';
import { test } from 'node:test';
import { decrireCle, monterClesAssistant } from '../../src/main/resources/static/js/cles-assistant.mjs';
import { retourApresConnexion } from '../../src/main/resources/static/js/compte.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const SECRET = 'AbCdEf0000000000000000000000000000000000000';
const CLAUDE = {
	id: '36300000-0000-4000-8000-000000000001', nom: 'Claude de Rayen', prefixe: 'AbCdEf', creePar: 'Rayen',
	creeeLe: '2026-11-30T18:00:00Z', derniereUtilisation: null,
};
const CHATGPT = { ...CLAUDE, id: '36300000-0000-4000-8000-000000000002', nom: '<ChatGPT de Tom>', prefixe: 'XyZ123',
	creePar: 'Tom', derniereUtilisation: '2026-11-30T18:12:00Z' };

function page() {
	const document = creerDocument();
	document.defaultView = { addEventListener() {} };
	const balises = {
		'liste-cles': 'ul', 'cles-statut': 'p', 'generer-cle': 'button', 'formulaire-cle': 'form', 'nom-cle': 'input',
		'saisie-erreur': 'p', 'valider-cle': 'button', 'annuler-saisie': 'button', 'cle-generee': 'div',
		'cle-generee-titre': 'h2', 'secret-cle': 'input', 'copie-statut': 'p', 'copier-cle': 'button',
		'fermer-cle': 'button', 'confirmation-revocation': 'dialog', 'revocation-consigne': 'p',
		'revocation-erreur': 'p', 'valider-revocation': 'button', 'annuler-revocation': 'button',
	};
	for (const [id, balise] of Object.entries(balises)) {
		const noeud = document.createElement(balise);
		noeud.id = id;
		document.body.append(noeud);
	}
	const menu = document.createElement('div');
	menu.setAttribute('data-menu-compte', '');
	document.body.append(menu);
	const element = id => document.querySelector(`#${id}`);
	document.getElementById = element;
	element('confirmation-revocation').append(element('annuler-revocation'), element('valider-revocation'));
	return { document, element, liste: element('liste-cles') };
}

function simulerRequetes(t, { liste = { statut: 200, corps: { cles: [] } }, mutation } = {}) {
	t.mock.method(globalThis, 'fetch', async (route, options) => {
		if (route === '/api/animateurs/session') return Response.json({ nom: 'Camille' });
		if (route === '/api/csrf') return Response.json({ token: 'jeton-de-session' });
		if (options.method === 'GET') {
			assert.equal(route, '/api/assistant/cles');
			return Response.json(liste.corps, { status: liste.statut });
		}
		assert.equal(options.headers['X-CSRF-TOKEN'], 'jeton-de-session');
		return mutation(route, options);
	});
}

test('une Clé se décrit par son préfixe, son créateur, sa date et sa dernière utilisation', () => {
	assert.equal(decrireCle(CLAUDE), 'AbCdEf… · créée par Rayen le 30 nov. 2026 · jamais utilisée');
	assert.match(decrireCle(CHATGPT), /^XyZ123… · créée par Tom le 30 nov\. 2026 · utilisée le 30 nov\. 2026, 19:12$/);
});

test('générer une Clé la montre une seule fois, la copie, puis l’efface de la page', async t => {
	const { document, element, liste } = pageAvecSecret();
	const requetes = [];
	simulerRequetes(t, {
		liste: { statut: 200, corps: { cles: [CHATGPT] } },
		mutation: (route, { method, body }) => {
			requetes.push([method, route, JSON.parse(body)]);
			return Response.json({ cle: SECRET, fiche: CLAUDE }, { status: 201 });
		},
	});
	const copies = [];
	await monterClesAssistant(document, { copier: async texte => copies.push(texte) });
	assert.equal(element('generer-cle').hidden, false);
	assert.deepEqual(liste.querySelectorAll('strong').map(noeud => noeud.textContent), ['<ChatGPT de Tom>']);

	element('generer-cle').click();
	assert.equal(document.activeElement, element('nom-cle'));
	element('nom-cle').value = '  Claude de Rayen ';
	element('formulaire-cle').dispatchEvent({ type: 'submit' });
	await terminerMicrotaches();
	assert.deepEqual(requetes, [['POST', '/api/assistant/cles', { nom: 'Claude de Rayen' }]]);
	assert.equal(element('formulaire-cle').hidden, true);
	assert.equal(element('cle-generee').hidden, false);
	assert.equal(element('secret-cle').value, SECRET);
	assert.equal(document.activeElement, element('cle-generee-titre'));
	assert.deepEqual(liste.querySelectorAll('strong').map(noeud => noeud.textContent), ['Claude de Rayen', '<ChatGPT de Tom>']);
	assert.ok(!liste.textContent.includes(SECRET), 'la liste ne montre jamais le secret');

	element('copier-cle').click();
	await terminerMicrotaches();
	assert.deepEqual(copies, [SECRET]);
	assert.equal(element('copie-statut').textContent, 'Clé copiée.');
	element('fermer-cle').click();
	assert.equal(element('cle-generee').hidden, true);
	assert.equal(element('secret-cle').value, '');
});

test('un nom refusé par le serveur reste dans le formulaire avec son détail', async t => {
	const { document, element } = pageAvecSecret();
	simulerRequetes(t, {
		mutation: () => Response.json({ code: 'LIMITE_ATTEINTE', detail: 'Ce Lieu a déjà 20 Clés d’Assistant.' },
			{ status: 409, headers: { 'Content-Type': 'application/problem+json' } }),
	});
	await monterClesAssistant(document);
	assert.equal(element('cles-statut').textContent, 'Aucune Clé : ton Lieu n’est relié à aucun Assistant.');
	element('generer-cle').click();
	element('nom-cle').value = 'Claude';
	element('formulaire-cle').dispatchEvent({ type: 'submit' });
	await terminerMicrotaches();
	assert.equal(element('formulaire-cle').hidden, false);
	assert.equal(element('cle-generee').hidden, true);
	assert.equal(element('saisie-erreur').hidden, false);
	assert.equal(element('saisie-erreur').textContent, 'Ce Lieu a déjà 20 Clés d’Assistant.');
});

test('révoquer une Clé, même déjà révoquée par un autre Animateur, la retire de la liste', async t => {
	const { document, element, liste } = pageAvecSecret();
	const routes = [];
	simulerRequetes(t, {
		liste: { statut: 200, corps: { cles: [CLAUDE, CHATGPT] } },
		mutation: route => {
			routes.push(route);
			return routes.length === 1 ? new Response(null, { status: 204 })
				: Response.json({ code: 'RESSOURCE_INTROUVABLE' }, { status: 404, headers: { 'Content-Type': 'application/problem+json' } });
		},
	});
	await monterClesAssistant(document);
	document.querySelector('[aria-label="Révoquer la Clé « Claude de Rayen »"]').click();
	assert.match(element('revocation-consigne').textContent, /« Claude de Rayen »/);
	element('valider-revocation').click();
	await terminerMicrotaches();
	document.querySelector('[aria-label="Révoquer la Clé « <ChatGPT de Tom> »"]').click();
	element('valider-revocation').click();
	await terminerMicrotaches();
	assert.deepEqual(routes, [`/api/assistant/cles/${CLAUDE.id}`, `/api/assistant/cles/${CHATGPT.id}`]);
	assert.equal(liste.hidden, true);
	assert.equal(element('cles-statut').textContent, 'Clé révoquée.');
});

test('sans Assistant sur le serveur, la page le dit et ne propose pas de Clé', async t => {
	const { document, element } = pageAvecSecret();
	simulerRequetes(t, { liste: { statut: 404, corps: { code: 'RESSOURCE_INTROUVABLE' } } });
	await monterClesAssistant(document);
	assert.equal(element('generer-cle').hidden, true);
	assert.equal(element('cles-statut').textContent, 'L’Assistant n’est pas encore disponible sur ce serveur.');
	assert.equal(retourApresConnexion('?retour=%2Fassistant.html'), '/assistant.html');
});

function pageAvecSecret() {
	const ui = page();
	ui.element('generer-cle').hidden = true;
	ui.element('cle-generee').hidden = true;
	return ui;
}
