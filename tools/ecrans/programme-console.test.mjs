import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import test from 'node:test';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { monterProgramme, REGLAGES_DES_MODES } from '../../src/main/resources/static/js/programme-console.mjs';
import { creerTransport } from '../../src/main/resources/static/js/transport.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const pageConsole = readFileSync(new URL('../../src/main/resources/static/console.html', import.meta.url), 'utf8');

function banc({ envoyer, surEnvoi, avecFreestyle = false } = {}) {
	const document = creerDocument();
	const panneau = document.createElement('section');
	document.body.append(panneau);
	const creer = (nom, balise, parent = panneau) => {
		const element = document.createElement(balise);
		element.setAttribute('data-' + nom, '');
		parent.append(element);
		return element;
	};
	const formulaire = creer('ajout-manche', 'form');
	const mode = creer('mode-manche', 'select', formulaire);
	const selecteur = pageConsole.match(/<select id="mode-manche"[\s\S]*?<\/select>/)[0];
	for (const [, valeur, libelle] of selecteur.matchAll(/<option value="([A-Z_]+)">([^<]+)<\/option>/g)) {
		const option = document.createElement('option');
		option.value = valeur;
		option.textContent = libelle;
		mode.append(option);
	}
	mode.value = mode.querySelector('option').value;
	const communs = creer('reglages-communs', 'fieldset', formulaire);
	const nombre = creer('nombre-etapes', 'input', communs);
	const temps = creer('temps-par-etape', 'input', communs);
	const blindTest = creer('reglages-blindtest', 'fieldset', formulaire);
	const source = creer('source-blindtest', 'select', blindTest);
	const idDeezer = creer('id-deezer', 'input', blindTest);
	const nombreMorceaux = creer('nombre-morceaux', 'input', blindTest);
	const erreurs = {};
	for (const [nom, champ] of [['mode-manche', mode], ['nombre-etapes', nombre], ['temps-par-etape', temps]]) {
		const zone = creer(`${nom}-erreur`, 'p', champ.parentNode);
		zone.id = `${nom}-erreur`;
		zone.hidden = true;
		champ.setAttribute('aria-describedby', zone.id);
		erreurs[nom] = zone;
	}
	nombre.setAttribute('min', '1');
	nombre.setAttribute('max', '100');
	temps.setAttribute('min', '1');
	temps.setAttribute('max', '3600');
	const erreurAjout = creer('ajout-manche-erreur', 'p', formulaire);
	erreurAjout.id = 'ajout-manche-erreur';
	erreurAjout.hidden = true;
	const ajout = creer('soumettre-manche', 'button', formulaire);
	ajout.setAttribute('aria-describedby', erreurAjout.id);
	const ailleurs = creer('ailleurs', 'button', document.body);
	const liste = creer('programme', 'ol');
	const programmeFige = creer('programme-fige', 'p');
	creer('programme-vide', 'p');
	const zone = avecFreestyle ? creer('reglages-freestyle', 'fieldset', formulaire) : null;
	if (zone) {
		for (const [nom, balise, valeur] of [
			['instrumentales', 'div', ''], ['catalogue-etat', 'p', ''], ['catalogue-actualiser', 'button', ''],
			['theme-rimes', 'select', 'VILLE'], ['schema-rimes', 'select', 'ABAB'],
			['difficulte-rimes', 'select', 'PREMIER'], ['nombre-mesures', 'select', '16'], ['mesures-couplet', 'select', '2'],
		]) {
			const element = creer(nom, balise, zone);
			element.value = valeur;
		}
	}
	const appels = [];
	const annonces = [];
	let captures = 0;
	const { contexte, changerEtat } = creerContexte({
		soireeId: 's',
		envoyer: envoyer ?? ((...args) => new Promise((resoudre, rejeter) => appels.push({ args, resoudre, rejeter }))),
		resynchroniser: () => captures++,
		surEnvoi: surEnvoi ?? (etat => annonces.push(etat)),
	});
	const programme = monterProgramme(panneau, contexte);
	return {
		ailleurs, ajout, annonces, appels, communs, contexte, document, erreurAjout, erreurs, formulaire, liste, mode, nombre,
		programmeFige, temps, programme, zone, blindTest, source, idDeezer, nombreMorceaux,
		captures: () => captures, connecter: changerEtat,
		afficher: (manches, etat = 'PREPARATION') => programme.afficher({ soiree: { etat }, programme: manches }),
	};
}

const manche = (id, ordre, mode = 'QUIZ') => ({ id, ordre, mode, etat: 'EN_ATTENTE', reglages: {} });

test('la Console propose les quatre Modes de jeu, le Quiz par défaut avec ses réglages', () => {
	const b = banc();
	b.afficher([]);
	assert.deepEqual(b.mode.children.map(option => option.value), ['QUIZ', 'BLIND_TEST', 'KARAOKE', 'FREESTYLE']);
	assert.equal(b.mode.value, 'QUIZ');
	assert.equal(b.blindTest.hidden, true);
	assert.equal(b.blindTest.disabled, true);
	assert.equal(b.communs.hidden, false);
	assert.equal(b.communs.disabled, false);
});

test('une Manche de Quiz déjà au programme garde son libellé et peut être retirée', () => {
	const b = banc();
	b.afficher([manche('ancien-quiz', 0)]);
	b.connecter('synchronisee');
	assert.match(b.liste.textContent, /1\. Quiz · En attente/);
	b.liste.querySelector('[data-action-programme="retirer"]').click();
	assert.deepEqual(b.appels[0].args.slice(0, 2), ['DELETE', '/api/soirees/s/manches/ancien-quiz']);
});

test('pendant le Libre-service, seul le retrait des Manches désignées est proposé', () => {
	const b = banc();
	const vue = { soiree: { etat: 'EN_COURS', pilotage: 'LIBRE_SERVICE' },
		programme: [{ ...manche('en-cours', 0), etat: 'EN_COURS' }, manche('animateur', 1), manche('joueur', 2)],
		manchesRetirables: ['joueur'] };
	b.programme.afficher(vue);
	const bouton = b.liste.querySelector('[data-action-programme="retirer"]');
	assert.equal(b.liste.querySelectorAll('[data-action-programme]').length, 1);
	assert.equal(bouton.getAttribute('data-manche'), 'joueur');
	assert.equal(bouton.getAttribute('aria-disabled'), 'true');
	bouton.click();
	assert.equal(b.appels.length, 0);

	b.connecter('synchronisee');
	bouton.click();
	assert.deepEqual(b.appels[0].args.slice(0, 2), ['DELETE', '/api/soirees/s/manches/joueur']);
	b.programme.afficher({ ...vue, manchesRetirables: [] });
	assert.equal(b.liste.querySelectorAll('[data-action-programme]').length, 0);
});

test('guide la correction des réglages du Quiz avant tout envoi', () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'QUIZ';
	b.mode.dispatchEvent({ type: 'change' });
	b.nombre.value = '0';
	b.temps.value = '2.5';

	b.formulaire.dispatchEvent({ type: 'submit' });
	const erreurNombre = b.erreurs['nombre-etapes'];
	assert.equal(b.appels.length, 0);
	assert.equal(erreurNombre.hidden, false);
	assert.equal(erreurNombre.textContent, 'Indique un nombre entier d’étapes entre 1 et 100.');
	assert.equal(b.nombre.getAttribute('aria-describedby'), erreurNombre.id);
	assert.equal(b.nombre.getAttribute('aria-invalid'), 'true');
	assert.equal(b.document.activeElement === b.nombre, true);

	b.nombre.value = '100';
	b.formulaire.dispatchEvent({ type: 'submit' });
	const erreurTemps = b.erreurs['temps-par-etape'];
	assert.equal(b.appels.length, 0);
	assert.equal(erreurNombre.hidden, true);
	assert.equal(b.nombre.getAttribute('aria-invalid'), null);
	assert.equal(erreurTemps.hidden, false);
	assert.equal(erreurTemps.textContent, 'Indique une durée entière entre 1 et 3600 secondes.');
	assert.equal(b.temps.getAttribute('aria-describedby'), erreurTemps.id);
	assert.equal(b.temps.getAttribute('aria-invalid'), 'true');
	assert.equal(b.document.activeElement === b.temps, true);

	b.temps.value = '3600';
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 1);
	assert.equal(erreurTemps.hidden, true);
	assert.equal(b.temps.getAttribute('aria-invalid'), null);
});

test('affiche un refus HTTP 400 de l’ajout sous le formulaire, sans marquer de champ', async () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'QUIZ';
	b.mode.dispatchEvent({ type: 'change' });
	b.nombre.value = '5';
	b.temps.value = '25';
	const detail = 'Le Mode de jeu ou les réglages de la Manche sont invalides.';

	b.ajout.focus();
	b.formulaire.dispatchEvent({ type: 'submit' });
	b.appels[0].resoudre({ statut: 400, corps: { code: 'REQUETE_INVALIDE', detail } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.hidden, false);
	assert.equal(b.erreurAjout.textContent, detail);
	assert.equal(b.ajout.getAttribute('aria-describedby'), b.erreurAjout.id);
	for (const [nom, champ] of [['mode-manche', b.mode], ['nombre-etapes', b.nombre], ['temps-par-etape', b.temps]]) {
		assert.equal(b.erreurs[nom].hidden, true, nom);
		assert.equal(champ.getAttribute('aria-invalid'), null, nom);
	}
	assert.equal(b.document.activeElement === b.ajout, true, 'le focus reste sur le bouton d’ajout');
	assert.deepEqual(b.annonces, ['en-cours', null]);
	assert.equal(b.captures(), 0);

	b.mode.value = 'KARAOKE';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.erreurAjout.hidden, true);
	assert.equal(b.erreurAjout.textContent, '');
	b.formulaire.dispatchEvent({ type: 'submit' });
	b.appels[1].resoudre({ statut: 400, corps: { code: 'REQUETE_INVALIDE' } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.hidden, false);
	assert.equal(b.erreurAjout.textContent, 'Vérifie le Mode de jeu et les réglages de la Manche.');
	assert.equal(b.mode.getAttribute('aria-invalid'), null);
});

test('un refus HTTP 400 tardif ne ramène pas le focus dans le formulaire', async () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'KARAOKE';
	b.mode.dispatchEvent({ type: 'change' });
	b.ajout.focus();
	b.formulaire.dispatchEvent({ type: 'submit' });
	b.ailleurs.focus();
	b.appels[0].resoudre({ statut: 400, corps: { code: 'REQUETE_INVALIDE', detail: 'Refusé.' } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.textContent, 'Refusé.');
	assert.equal(b.document.activeElement === b.ailleurs, true);
});

test('une saisie refusée avant l’envoi efface le bandeau laissé par l’envoi précédent', async () => {
	const b = banc();
	const a = manche('a', 0);
	const c = manche('c', 1);
	b.afficher([a, c]);
	b.connecter('synchronisee');
	b.liste.querySelectorAll('[data-action-programme="monter"]')[1].click();
	b.appels[0].resoudre({ statut: 409, corps: { code: 'ETAT_INCOMPATIBLE', detail: 'Envoi refusé.' } });
	await terminerMicrotaches();
	assert.deepEqual(b.annonces, ['en-cours', 'refuse']);

	b.mode.value = 'QUIZ';
	b.mode.dispatchEvent({ type: 'change' });
	b.nombre.value = '0';
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 1);
	assert.equal(b.erreurs['nombre-etapes'].hidden, false);
	assert.deepEqual(b.annonces, ['en-cours', 'refuse', null]);
});

test('ajoute les réglages communs du Quiz, puis laisse la vue synchronisée afficher la Manche', async () => {
	const b = banc();
	b.afficher([]);
	b.mode.value = 'QUIZ';
	b.mode.dispatchEvent({ type: 'change' });
	b.nombre.value = '5';
	b.temps.value = '25';
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 0);

	b.connecter('synchronisee');
	b.formulaire.dispatchEvent({ type: 'submit' });
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 1);
	assert.deepEqual(b.appels[0].args.slice(0, 3), [
		'POST', '/api/soirees/s/manches', { mode: 'QUIZ', reglages: { nombreEtapes: 5, tempsParEtapeSecondes: 25 } },
	]);
	b.appels[0].resoudre({ statut: 201, corps: manche('a', 0) });
	await terminerMicrotaches();
	assert.equal(b.captures(), 1);
	assert.equal(b.liste.childElementCount, 0);
	b.afficher([manche('a', 0)]);
	assert.match(b.liste.textContent, /Quiz/);
});

test('le Blind test envoie sa source Deezer et son nombre de Morceaux, puis les décrit dans le programme', async () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'BLIND_TEST';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.communs.hidden, true);
	assert.equal(b.blindTest.hidden, false);
	assert.equal(b.blindTest.disabled, false);
	b.source.value = 'GENRE';
	b.idDeezer.value = '132';
	b.nombreMorceaux.value = '12';
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.deepEqual(b.appels[0].args.slice(0, 3), ['POST', '/api/soirees/s/manches',
		{ mode: 'BLIND_TEST', reglages: { source: { type: 'GENRE', idDeezer: 132 }, nombreMorceaux: 12 } }]);
	b.appels[0].resoudre({ statut: 201 });
	await terminerMicrotaches();
	b.afficher([{ ...manche('b', 0, 'BLIND_TEST'), reglages: { source: { type: 'GENRE', idDeezer: 132 }, nombreMorceaux: 12 } }]);
	assert.match(b.liste.textContent, /12 Morceaux · genre Deezer 132/);

	b.mode.value = 'QUIZ';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.blindTest.hidden, true);
	assert.equal(b.blindTest.disabled, true, 'Les champs cachés ne bloquent pas la validation du formulaire.');
	b.programme.demonter();
});

test('une Sélection composée part sans identifiant ni nombre, puis se compose depuis sa ligne du programme', async () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'BLIND_TEST';
	b.mode.dispatchEvent({ type: 'change' });
	b.source.value = 'SELECTION';
	b.source.dispatchEvent({ type: 'change' });
	assert.equal(b.idDeezer.hidden, true);
	assert.equal(b.nombreMorceaux.hidden, true);
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.deepEqual(b.appels[0].args.slice(0, 3), ['POST', '/api/soirees/s/manches',
		{ mode: 'BLIND_TEST', reglages: { source: { type: 'SELECTION' } } }]);
	b.appels[0].resoudre({ statut: 201 });
	await terminerMicrotaches();

	const composee = nombreMorceaux => ({ ...manche('c', 0, 'BLIND_TEST'),
		reglages: { source: { type: 'SELECTION' }, nombreMorceaux } });
	b.afficher([composee(0)]);
	assert.match(b.liste.textContent, /Sélection à composer/);
	b.afficher([composee(7)]);
	assert.match(b.liste.textContent, /7 Morceaux · Sélection composée/);
	b.liste.querySelector('[data-action-programme="composer"]').click();
	assert.equal(b.document.body.querySelector('[data-dialogue-selection]').open, true);
	assert.deepEqual(b.appels.at(-1).args.slice(0, 2), ['GET', '/api/soirees/s/manches/c/selection']);

	b.source.value = 'PLAYLIST';
	b.source.dispatchEvent({ type: 'change' });
	assert.equal(b.idDeezer.hidden, false);
	b.programme.demonter();
	assert.equal(b.document.body.querySelector('[data-dialogue-selection]'), null);
});

test('une source Deezer refusée en 422 s’affiche sous le formulaire, pas dans le bandeau', async () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'BLIND_TEST';
	b.mode.dispatchEvent({ type: 'change' });
	b.source.value = 'PLAYLIST';
	b.idDeezer.value = '0';
	b.nombreMorceaux.value = '10';
	const detail = 'Deezer ne connaît aucune playlist 0 : vérifie l’identifiant et le type (playlist ou genre).';

	b.formulaire.dispatchEvent({ type: 'submit' });
	b.appels[0].resoudre({ statut: 422, corps: { code: 'SOURCE_MUSICALE_INVALIDE', detail } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.hidden, false);
	assert.equal(b.erreurAjout.textContent, detail);
	assert.deepEqual(b.annonces, ['en-cours', null]);
	assert.equal(b.captures(), 0);

	b.idDeezer.value = '1306931615';
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.erreurAjout.hidden, true, 'un nouvel envoi efface le refus précédent');
	b.appels[1].resoudre({ statut: 503, corps: { code: 'SOURCE_MUSICALE_INDISPONIBLE', detail: 'Le catalogue musical ne répond pas.' } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.hidden, true, 'une panne reste annoncée par la coquille');
	assert.deepEqual(b.annonces, ['en-cours', null, 'en-cours', 'inconnu']);
	b.programme.demonter();
});

test('un refus tardif d’une saisie déjà modifiée passe par le bandeau, pas sous le formulaire', async () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'BLIND_TEST';
	b.mode.dispatchEvent({ type: 'change' });
	b.source.value = 'PLAYLIST';
	b.idDeezer.value = '0';
	b.nombreMorceaux.value = '10';
	b.formulaire.dispatchEvent({ type: 'submit' });

	b.idDeezer.value = '1306931615';
	const detail = 'Deezer ne connaît aucune playlist 0 : vérifie l’identifiant et le type (playlist ou genre).';
	b.appels[0].resoudre({ statut: 422, corps: { code: 'SOURCE_MUSICALE_INVALIDE', detail } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.hidden, true, 'Le formulaire ne montre plus la source refusée.');
	assert.deepEqual(b.annonces, ['en-cours', 'refuse'], 'La coquille annonce le refus avec son détail.');
	b.programme.demonter();
});

test('le Karaoké envoie un objet de réglages vide et le démontage annule l’envoi', async () => {
	const b = banc();
	b.afficher([], 'OUVERTE');
	b.connecter('synchronisee');
	b.mode.value = 'KARAOKE';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.communs.hidden, true);
	assert.equal(b.communs.disabled, true);
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.deepEqual(b.appels[0].args[2], { mode: 'KARAOKE', reglages: {} });
	const signal = b.appels[0].args[3].signal;
	b.programme.demonter();
	assert.equal(signal.aborted, true);
	b.appels[0].rejeter(new DOMException('Annulation', 'AbortError'));
	await terminerMicrotaches();
	assert.equal(b.captures(), 0);
});

test('un mode proposé sans réglages dans la Console se signale au lieu d’un bouton inerte', () => {
	const b = banc();
	b.afficher([]);
	b.connecter('synchronisee');
	b.mode.value = 'NOUVEAU_MODE';
	b.mode.dispatchEvent({ type: 'change' });
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 0);
	assert.equal(b.erreurAjout.hidden, false);
	assert.match(b.erreurAjout.textContent, /pas encore ses réglages dans la Console/);

	b.mode.value = 'KARAOKE';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.erreurAjout.hidden, true);
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 1);
});

test('déplace avec une permutation complète, retire avec DELETE et affiche le programme figé', async () => {
	const b = banc();
	b.connecter('synchronisee');
	const a = manche('a', 0);
	const c = manche('c', 1, 'KARAOKE');
	b.afficher([a, c], 'OUVERTE');
	const monter = b.liste.querySelectorAll('[data-action-programme="monter"]');
	assert.equal(monter[0].disabled, true);
	monter[1].click();
	assert.deepEqual(b.appels[0].args.slice(0, 3), [
		'PUT', '/api/soirees/s/ordre-des-manches', { mancheIds: ['c', 'a'] },
	]);
	b.appels[0].resoudre({ statut: 200, corps: {} });
	await terminerMicrotaches();
	b.afficher([{ ...c, ordre: 0 }, { ...a, ordre: 1 }], 'OUVERTE');
	b.liste.querySelector('[data-action-programme="retirer"]').click();
	assert.deepEqual(b.appels[1].args.slice(0, 3), ['DELETE', '/api/soirees/s/manches/c', undefined]);
	b.appels[1].resoudre({ statut: 204, corps: null });
	await terminerMicrotaches();
	b.afficher([a], 'EN_COURS');
	assert.equal(b.formulaire.hidden, true);
	assert.equal(b.programmeFige.hidden, false);
	assert.equal(b.liste.querySelectorAll('button').length, 0);
});

test('les trois mutations de la Console passent par le transport de la session et son CSRF', async () => {
	const requetes = [];
	const etats = [];
	const reponses = [
		{ status: 201, texte: '{"id":"b"}' },
		{ status: 200, texte: '{"vue":{"programme":[]}}' },
		{ status: 204, texte: '' },
	];
	const transport = creerTransport({ sessionAnimateur: true }, {
		adresse: 'https://exemple.test/console.html?soiree=s',
		requete: async (url, options) => {
			const headers = new Headers({ 'Content-Type': 'application/json' });
			if (url.pathname === '/api/csrf') {
				return { status: 200, headers, text: async () => '{"token":"csrf-session"}' };
			}
			requetes.push({
				chemin: url.pathname, methode: options.method, credentials: options.credentials,
				csrf: options.headers['X-CSRF-TOKEN'], autorisation: options.headers.Authorization,
				corps: options.body === undefined ? undefined : JSON.parse(options.body),
			});
			const { status, texte } = reponses.shift();
			return { status, headers, text: async () => texte };
		},
	});
	const b = banc({ envoyer: transport.envoyer, surEnvoi: etat => etats.push(etat) });
	const quiz = manche('a', 0);
	const karaoke = manche('b', 1, 'KARAOKE');

	b.connecter('synchronisee');
	b.afficher([quiz]);
	b.mode.value = 'KARAOKE';
	b.formulaire.dispatchEvent({ type: 'submit' });
	await terminerMicrotaches();

	b.afficher([quiz, karaoke]);
	b.liste.querySelectorAll('[data-action-programme="monter"]')[1].click();
	await terminerMicrotaches();

	b.afficher([{ ...karaoke, ordre: 0 }, { ...quiz, ordre: 1 }]);
	b.liste.querySelector('[data-action-programme="retirer"]').click();
	await terminerMicrotaches();

	assert.deepEqual(requetes.map(({ methode, chemin, corps }) => [methode, chemin, corps]), [
		['POST', '/api/soirees/s/manches', { mode: 'KARAOKE', reglages: {} }],
		['PUT', '/api/soirees/s/ordre-des-manches', { mancheIds: ['b', 'a'] }],
		['DELETE', '/api/soirees/s/manches/b', undefined],
	]);
	for (const requete of requetes) {
		assert.equal(requete.credentials, 'same-origin');
		assert.equal(requete.csrf, 'csrf-session');
		assert.equal(requete.autorisation, undefined);
	}
	assert.deepEqual(etats, ['en-cours', null, 'en-cours', null, 'en-cours', null]);
	assert.equal(b.captures(), 3);
});

test('chaque Mode de jeu proposé par la Console remplit son emplacement de réglages', () => {
	const selecteur = pageConsole.match(/<select id="mode-manche"[\s\S]*?<\/select>/)[0];
	const modes = [...selecteur.matchAll(/<option value="([A-Z_]+)"/g)].map(([, mode]) => mode);
	assert.deepEqual(modes, ['QUIZ', 'BLIND_TEST', 'KARAOKE', 'FREESTYLE']);
	assert.deepEqual(Object.keys(REGLAGES_DES_MODES).sort(), [...modes].sort());
	for (const { zone } of Object.values(REGLAGES_DES_MODES)) {
		if (zone) assert.match(pageConsole, new RegExp(`<fieldset[^>]* data-${zone}[ >]`));
	}
	assert.equal(REGLAGES_DES_MODES.QUIZ.decrire({ nombreEtapes: 1, tempsParEtapeSecondes: 20 }), '1 étape · 20 s par étape');
	assert.equal(REGLAGES_DES_MODES.KARAOKE.decrire({ limitePassagesEnAttente: 2 }), '2 Passages en attente au plus par Joueur');
	assert.equal(REGLAGES_DES_MODES.QUIZ.decrire({}), '');
});

test('le programme ajoute et décrit une Manche de Freestyle avec les Instrumentales cochées après synchronisation', async () => {
	const b = banc({ avecFreestyle: true });
	b.afficher([]);
	b.mode.value = 'FREESTYLE';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.appels.length, 0);
	b.connecter('synchronisee');
	assert.deepEqual(b.appels[0].args.slice(0, 2), ['GET', '/api/soirees/s/freestyle/instrumentales']);
	assert.equal(b.zone.hidden, false);
	assert.equal(b.communs.hidden, true);
	assert.equal(b.ajout.disabled, true);
	b.appels[0].resoudre({ statut: 200, corps: { instrumentales: [{ instrumentaleId: 'i', titre: 'À la lueur', tempoBpm: 120 }] } });
	await terminerMicrotaches();
	b.formulaire.dispatchEvent({ type: 'submit' });
	assert.equal(b.appels.length, 1);
	const choix = b.zone.querySelector('input');
	choix.checked = true;
	b.zone.querySelector('[data-instrumentales]').dispatchEvent({ type: 'change' });
	assert.equal(b.ajout.disabled, false);
	b.formulaire.dispatchEvent({ type: 'submit' });
	const reglages = { theme: 'VILLE', schemaDeRimes: 'ABAB', difficulte: 'PREMIER', nombreMesures: 16, mesuresParCouplet: 2, instrumentaleIds: ['i'] };
	assert.deepEqual(b.appels[1].args.slice(0, 3), ['POST', '/api/soirees/s/manches', { mode: 'FREESTYLE', reglages }]);
	b.appels[1].resoudre({ statut: 201 });
	await terminerMicrotaches();
	assert.equal(b.liste.childElementCount, 0);
	b.afficher([{ ...manche('f', 0, 'FREESTYLE'), reglages }]);
	assert.match(b.liste.textContent, /16 mesures · ABAB/);
	b.mode.value = 'QUIZ';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.zone.hidden, true);
	assert.equal(b.zone.disabled, true);
	assert.equal(b.ajout.disabled, false);
	b.programme.demonter();
});

test('un refus tardif de Freestyle passe par le bandeau si le nombre de mesures a changé', async () => {
	const b = banc({ avecFreestyle: true });
	b.connecter('synchronisee');
	b.mode.value = 'FREESTYLE';
	b.mode.dispatchEvent({ type: 'change' });
	assert.equal(b.appels.length, 0);
	b.afficher([]);
	b.appels[0].resoudre({ statut: 200, corps: { instrumentales: [{ instrumentaleId: 'i', titre: 'À la lueur', tempoBpm: 120 }] } });
	await terminerMicrotaches();
	b.zone.querySelector('input').checked = true;
	b.zone.querySelector('[data-instrumentales]').dispatchEvent({ type: 'change' });
	b.formulaire.dispatchEvent({ type: 'submit' });

	b.zone.querySelector('[data-nombre-mesures]').value = '32';
	b.appels[1].resoudre({ statut: 422, corps: { code: 'INSTRUMENTALE_TROP_COURTE', detail: 'L’Instrumentale est trop courte.' } });
	await terminerMicrotaches();
	assert.equal(b.erreurAjout.hidden, true);
	assert.deepEqual(b.annonces, ['en-cours', 'refuse']);
	b.programme.demonter();
});

test('les réglages d’une Manche se lisent sans jargon (#279)', () => {
	const b = banc();
	b.afficher([{ ...manche('k', 0, 'KARAOKE'), reglages: { limitePassagesEnAttente: 1 } },
		{ ...manche('l', 1, 'KARAOKE'), reglages: { limitePassagesEnAttente: 3 } }]);
	assert.match(b.liste.textContent, /1 Passage en attente au plus par Joueur/);
	assert.match(b.liste.textContent, /3 Passages en attente au plus par Joueur/);
	assert.doesNotMatch(b.liste.textContent, /Jusqu’à/);
});

test('« Ajouter une Manche » n’est l’action citron que tant que le programme est vide (#282)', () => {
	const b = banc();
	b.connecter('synchronisee');
	b.afficher([]);
	assert.match(b.ajout.className, /bouton--action/);
	b.afficher([manche('a', 0)]);
	assert.doesNotMatch(b.ajout.className, /bouton--action/);
	assert.match(b.ajout.className, /\bbouton\b/);
});
