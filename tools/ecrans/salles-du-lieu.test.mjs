import assert from 'node:assert/strict';
import { test } from 'node:test';
import { monterSalles } from '../../src/main/resources/static/js/salles-du-lieu.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const COMMUNE = { id: 'a', nom: 'Salle commune' };
const BOX = { id: 'b', nom: 'Box 1' };

function pageSalles() {
	const document = creerDocument();
	document.defaultView = { addEventListener() {}, setInterval() {}, clearInterval() {} };
	const balises = {
		'liste-salles': 'ul', 'salles-statut': 'p', 'ajouter-salle': 'button',
		'formulaire-salle': 'form', 'nom-salle': 'input', 'saisie-erreur': 'p', 'saisie-titre': 'h2',
		'valider-salle': 'button', 'annuler-saisie': 'button', 'confirmation-retrait': 'dialog',
		'retrait-erreur': 'p', 'retrait-consigne': 'p', 'valider-retrait': 'button', 'annuler-retrait': 'button',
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
	element('confirmation-retrait').append(element('annuler-retrait'), element('valider-retrait'));
	return { document, element, liste: element('liste-salles') };
}

function simulerRequetes(t, salles, mutation) {
	t.mock.method(globalThis, 'fetch', async (route, options) => {
		if (route === '/api/animateurs/session') return Response.json({ nom: 'Camille' });
		if (route === '/api/salles/ecrans') return Response.json({ ecrans: [] });
		if (route === '/api/csrf') return Response.json({ token: 'jeton-de-session' });
		if (options.method === 'GET') {
			assert.equal(route, '/api/salles');
			return Response.json({ salles });
		}
		assert.equal(options.headers['X-CSRF-TOKEN'], 'jeton-de-session');
		return mutation(route, options);
	});
}

test('déclarer puis renommer la Salle met la liste à jour avec les noms confirmés', async t => {
	const { document, element, liste } = pageSalles();
	const requetes = [];
	const nomConfirme = '<Box du fond>';
	simulerRequetes(t, [COMMUNE], (route, { method, body }) => {
		requetes.push([method, route, JSON.parse(body)]);
		return Response.json(method === 'POST' ? BOX : { ...BOX, nom: nomConfirme });
	});
	await monterSalles(document);
	assert.match(liste.textContent, /Salle communeSalle par défaut/);

	element('ajouter-salle').click();
	assert.equal(document.activeElement, element('nom-salle'));
	element('nom-salle').value = '  Box 1 ';
	element('formulaire-salle').dispatchEvent({ type: 'submit' });
	await terminerMicrotaches();
	assert.equal(element('salles-statut').textContent, 'Salle déclarée.');
	assert.deepEqual(liste.querySelectorAll('strong').map(noeud => noeud.textContent), [COMMUNE.nom, BOX.nom]);

	document.querySelector('[aria-label="Renommer la Salle « Box 1 »"]').click();
	assert.equal(element('nom-salle').value, 'Box 1');
	element('nom-salle').value = nomConfirme;
	element('formulaire-salle').dispatchEvent({ type: 'submit' });
	await terminerMicrotaches();
	assert.equal(element('salles-statut').textContent, 'Salle renommée.');
	assert.deepEqual(liste.querySelectorAll('strong').map(noeud => noeud.textContent), [COMMUNE.nom, nomConfirme]);
	assert.deepEqual(requetes, [
		['POST', '/api/salles', { nom: BOX.nom }],
		['PATCH', '/api/salles/b', { nom: nomConfirme }],
	]);
});

test('un retrait refusé laisse le dialogue et la Salle en place, un retrait confirmé les ferme', async t => {
	const { document, element, liste } = pageSalles();
	let occupee = true;
	simulerRequetes(t, [COMMUNE, BOX], (route, { method }) => {
		assert.equal(route, '/api/salles/b');
		assert.equal(method, 'DELETE');
		return occupee ? Response.json({
			code: 'SALLE_OCCUPEE', detail: '2 Soirées sont en préparation dans cette Salle.',
		}, { status: 409 })
			: new Response(null, { status: 204 });
	});
	await monterSalles(document);
	document.querySelector('[aria-label="Retirer la Salle « Box 1 »"]').click();
	assert.equal(document.activeElement, element('annuler-retrait'));
	assert.match(element('retrait-consigne').textContent,
		/Le retrait est possible si aucune Soirée n’y est en préparation, ouverte ou en cours\./);
	element('valider-retrait').click();
	await terminerMicrotaches();
	assert.equal(element('confirmation-retrait').open, true);
	assert.equal(element('retrait-erreur').textContent, '2 Soirées sont en préparation dans cette Salle.');
	assert.equal(liste.children.length, 2);

	occupee = false;
	element('valider-retrait').click();
	await terminerMicrotaches();
	assert.equal(element('confirmation-retrait').open, false);
	assert.equal(element('salles-statut').textContent, 'Salle retirée.');
	assert.equal(liste.children.length, 1);
	assert.equal(document.activeElement, element('ajouter-salle'));
});
