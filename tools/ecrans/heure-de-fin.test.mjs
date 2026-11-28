import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { convertirHeureLocale, heurePourLeChamp, monterAvertissementDeFin, monterHeureDeFinConsole, prolongerHeureDeFin }
	from '../../src/main/resources/static/js/heure-de-fin.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const echeance = '2026-11-29T00:30:00Z';

test('le champ facultatif convertit l’heure locale et la prolongation franchit minuit', () => {
	assert.equal(convertirHeureLocale(''), null);
	assert.equal(convertirHeureLocale(heurePourLeChamp(echeance)), echeance.replace('Z', '.000Z'));
	assert.equal(prolongerHeureDeFin('2026-11-28T23:50:00Z', 15), '2026-11-29T00:05:00.000Z');
	assert.equal(prolongerHeureDeFin('2026-11-28T23:50:00Z', 30), '2026-11-29T00:20:00.000Z');
});

test('l’avertissement s’affiche à cinq minutes et suit une prolongation, une capture et la fin', () => {
	let maintenant = Date.parse(echeance) - 300_001;
	let rappel;
	const zone = { textContent: '' };
	const module = monterAvertissementDeFin(zone, () => maintenant, {
		programmer(action, delai) { rappel = { action, delai }; return 1; },
		annuler() { rappel = null; },
	});
	const afficher = (heureFin = echeance, etat = 'EN_COURS') => module.afficher({ soiree: { heureFin, etat } });
	afficher();
	assert.equal(zone.textContent, '');
	assert.equal(rappel.delai, 1);
	maintenant += 1;
	rappel.action();
	assert.equal(zone.textContent, 'Fin de la Soirée dans 5 minutes');
	assert.equal(rappel.delai, 300_000);
	afficher('2026-11-29T00:45:00Z');
	assert.equal(zone.textContent, '');
	assert.equal(rappel.delai, 900_000);
	afficher();
	assert.equal(zone.textContent, 'Fin de la Soirée dans 5 minutes');
	afficher(echeance, 'TERMINEE');
	assert.equal(zone.textContent, '');
	assert.equal(rappel, null);
	afficher();
	maintenant = Date.parse(echeance);
	rappel.action();
	assert.equal(zone.textContent, '');
	module.demonter();
	assert.equal(rappel, null);
});

test('seule la Console présente des commandes d’Heure de fin', () => {
	const lire = nom => readFileSync(new URL(`../../src/main/resources/static/${nom}.html`, import.meta.url), 'utf8');
	assert.match(lire('preparer-soiree'), /name="heureFin" type="datetime-local"/);
	assert.match(lire('console'), /data-prolonger="15"/);
	assert.match(lire('console'), /data-prolonger="30"/);
	assert.match(lire('console'), /data-autre-heure/);
	for (const ecran of ['ecran', 'manette']) {
		assert.match(lire(ecran), /role="status" data-avertissement-fin/);
		assert.doesNotMatch(lire(ecran), /data-prolonger|data-autre-heure/);
	}
});

test('la Console attend le reçu puis affiche l’heure de la vue synchronisée', async () => {
	const document = creerDocument();
	const panneau = document.createElement('section');
	const ajouter = (parent, balise, attribut, valeur = '') => {
		const element = document.createElement(balise);
		element.setAttribute(attribut, valeur);
		parent.append(element);
		return element;
	};
	const commandes = ajouter(panneau, 'div', 'data-commandes-heure');
	const prolonger = ajouter(commandes, 'button', 'data-prolonger', '15');
	prolonger.dataset = { prolonger: '15' };
	const autreHeure = ajouter(commandes, 'button', 'data-autre-heure');
	const formulaire = ajouter(panneau, 'form', 'data-saisir-heure');
	formulaire.hidden = true;
	const champ = document.createElement('input');
	formulaire.append(champ);
	ajouter(formulaire, 'button', 'type', 'submit');
	const heure = ajouter(panneau, 'time', 'data-heure-fixee');
	const statut = ajouter(panneau, 'p', 'data-statut-heure');
	ajouter(panneau, 'span', 'data-heure-non-fixee');
	let appel;
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's',
		envoyer: (...args) => new Promise(resoudre => { appel = { args, resoudre }; }),
		resynchroniser: () => changerEtat('synchronisation'),
	});
	const console = monterHeureDeFinConsole(panneau, contexte);
	console.afficher({ soiree: { etat: 'EN_COURS', heureFin: echeance } });
	prolonger.click();
	assert.equal(appel, undefined);
	changerEtat('synchronisee');
	prolonger.click();
	const prolongee = '2026-11-29T00:45:00.000Z';
	assert.deepEqual(appel.args.slice(0, 3), ['PUT', '/api/soirees/s/heure-fin', { heureFin: prolongee }]);
	assert.match(appel.args[3].entetes['Idempotency-Key'], /^[0-9a-f-]{36}$/i);
	assert.equal(prolonger.disabled, true);
	assert.match(statut.textContent, /Enregistrement/);
	appel.resoudre({ statut: 200, corps: {} });
	await terminerMicrotaches();
	assert.equal(heure.dateTime, echeance);
	assert.equal(prolonger.disabled, true);
	console.afficher({ soiree: { etat: 'EN_COURS', heureFin: prolongee } });
	changerEtat('synchronisee');
	assert.equal(heure.dateTime, prolongee);
	autreHeure.click();
	assert.equal(formulaire.hidden, false);
	assert.equal(statut.textContent, '');
	assert.ok(document.activeElement === champ);
	console.afficher({ soiree: { etat: 'TERMINEE', heureFin: prolongee } });
	assert.equal(formulaire.hidden, true);
	assert.equal(commandes.hidden, true);
	console.demonter();
});
