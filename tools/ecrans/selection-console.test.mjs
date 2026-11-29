import assert from 'node:assert/strict';
import test from 'node:test';
import { deplacer, melanger, monterSelection } from '../../src/main/resources/static/js/selection-console.mjs';
import { creerDocument, terminerMicrotaches } from './karaoke-dom-factice.mjs';

const ONE_MORE_TIME = { idDeezer: 3135553, titre: 'One More Time', artiste: 'Daft Punk', pochette: null };
const GET_LUCKY = { idDeezer: 67238735, titre: 'Get Lucky', artiste: 'Daft Punk', pochette: null };
const HALO = { idDeezer: 3135556, titre: 'Halo', artiste: 'Beyoncé', pochette: null };

function banc() {
	const document = creerDocument();
	const conteneur = document.createElement('section');
	document.body.append(conteneur);
	const declencheur = document.createElement('button');
	conteneur.append(declencheur);
	const appels = [];
	const contexte = {
		soireeId: 's',
		envoyer: (...args) => new Promise((resoudre, rejeter) => appels.push({ args, resoudre, rejeter })),
	};
	const selection = monterSelection(conteneur, contexte, { aleatoire: () => 0 });
	const q = s => conteneur.querySelector(s);
	return {
		appels, conteneur, declencheur, document, selection, q,
		dialogue: q('[data-dialogue-selection]'),
		statut: q('[data-selection-statut]'),
		resultats: q('[data-resultats-selection]'),
		choisis: q('[data-morceaux-selection]'),
		saisie: q('[data-recherche-morceau]'),
		formulaire: q('form'),
	};
}

async function ouvrirAvec(b, morceaux, version = 4) {
	b.selection.ouvrir('m', b.declencheur);
	assert.deepEqual(b.appels.at(-1).args.slice(0, 2), ['GET', '/api/soirees/s/manches/m/selection']);
	assert.equal(b.appels.at(-1).args[3].annoncer, false);
	b.appels.at(-1).resoudre({ statut: 200, corps: { version, morceaux } });
	await terminerMicrotaches();
}

async function chercher(b, texte, morceaux) {
	b.saisie.value = texte;
	b.formulaire.dispatchEvent({ type: 'submit' });
	const recherche = b.appels.at(-1);
	recherche.resoudre({ statut: 200, corps: { rechercheId: rechercheIdDe(recherche), morceaux } });
	await terminerMicrotaches();
}

function rechercheIdDe(appel) {
	return new URL(appel.args[1], 'http://x').searchParams.get('rechercheId');
}

test('déplace et mélange sans modifier la liste d’origine', () => {
	const ids = [1, 2, 3];
	assert.deepEqual(deplacer(ids, 0, 1), [2, 1, 3]);
	assert.deepEqual(deplacer(ids, 0, -1), [1, 2, 3]);
	assert.deepEqual(melanger(ids, () => 0), [2, 3, 1]);
	assert.deepEqual(ids, [1, 2, 3]);
});

test('ouvre le dialogue sur la Sélection relue, dans l’ordre de jeu', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO, GET_LUCKY]);
	assert.equal(b.dialogue.open, true);
	assert.match(b.choisis.textContent, /1\. Halo — Beyoncé.*2\. Get Lucky — Daft Punk/);
	assert.match(b.conteneur.textContent, /Sélection · 2 \/ 50/);
});

test('cherche dans le catalogue, ignore une réponse périmée et ajoute un Morceau d’un seul PUT', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO]);
	b.saisie.value = 'daft';
	b.formulaire.dispatchEvent({ type: 'submit' });
	const ancienne = b.appels.at(-1);
	b.saisie.value = 'daft punk';
	b.formulaire.dispatchEvent({ type: 'submit' });
	const courante = b.appels.at(-1);
	assert.match(courante.args[1], /^\/api\/soirees\/s\/manches\/m\/catalogue\?recherche=daft%20punk&rechercheId=/);
	courante.resoudre({ statut: 200, corps: { rechercheId: rechercheIdDe(courante), morceaux: [ONE_MORE_TIME, GET_LUCKY] } });
	ancienne.resoudre({ statut: 200, corps: { rechercheId: rechercheIdDe(ancienne), morceaux: [HALO] } });
	await terminerMicrotaches();
	assert.match(b.resultats.textContent, /One More Time.*Get Lucky/);
	assert.equal(b.statut.textContent, '2 Morceaux trouvés.');

	b.q('[data-ajouter-morceau="67238735"]').click();
	assert.deepEqual(b.appels.at(-1).args.slice(0, 3), ['PUT', '/api/soirees/s/manches/m/selection',
		{ version: 4, idsDeezer: [3135556, 67238735] }]);
	const envois = b.appels.length;
	b.q('[data-ajouter-morceau="3135553"]').click();
	assert.equal(b.appels.length, envois, 'un seul envoi à la fois');
	assert.equal(b.q('[data-ajouter-morceau="3135553"]').getAttribute('aria-disabled'), 'true');
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 5, morceaux: [HALO, GET_LUCKY] } });
	await terminerMicrotaches();
	assert.equal(b.statut.textContent, 'Get Lucky ajouté.');
	assert.equal(b.q('[data-ajouter-morceau="67238735"]').disabled, true, 'déjà dans la Sélection');
	assert.equal(b.q('[data-ajouter-morceau="3135553"]').disabled, false);
	assert.equal(b.q('[data-ajouter-morceau="3135553"]').getAttribute('aria-disabled'), null);
	b.q('[data-ajouter-morceau="3135553"]').click();
	assert.equal(b.appels.at(-1).args[2].version, 5, 'chaque envoi part de la dernière version reçue');
});

test('déplace, retire et mélange en remplaçant la Sélection', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO, GET_LUCKY, ONE_MORE_TIME]);
	b.q('[data-action-selection="descendre"][data-morceau="3135556"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { version: 4, idsDeezer: [67238735, 3135556, 3135553] });
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 5, morceaux: [GET_LUCKY, HALO, ONE_MORE_TIME] } });
	await terminerMicrotaches();

	b.q('[data-action-selection="retirer"][data-morceau="3135556"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { version: 5, idsDeezer: [67238735, 3135553] });
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 6, morceaux: [GET_LUCKY, ONE_MORE_TIME] } });
	await terminerMicrotaches();

	b.q('[data-melanger-selection]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { version: 6, idsDeezer: [3135553, 67238735] });
});

test('un refus garde la Sélection affichée et montre son detail près de l’action', async () => {
	const b = banc();
	await ouvrirAvec(b, [GET_LUCKY]);
	b.saisie.value = 'daft';
	b.formulaire.dispatchEvent({ type: 'submit' });
	const recherche = b.appels.at(-1);
	recherche.resoudre({ statut: 200, corps: { rechercheId: rechercheIdDe(recherche), morceaux: [GET_LUCKY, ONE_MORE_TIME] } });
	await terminerMicrotaches();
	b.q('[data-ajouter-morceau="3135553"]').click();
	const detail = '« One More Time » de Daft Punk se confond avec « Get Lucky » : garde l’un des deux.';
	b.appels.at(-1).resoudre({ statut: 422, corps: { code: 'SELECTION_INVALIDE', detail } });
	await terminerMicrotaches();
	assert.equal(b.statut.textContent, detail);
	assert.match(b.choisis.textContent, /1\. Get Lucky/);
	assert.doesNotMatch(b.choisis.textContent, /One More Time/);
});

test('une panne réseau relit la Sélection sans renvoyer la commande, et la fermeture annule tout', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO, GET_LUCKY]);
	b.q('[data-action-selection="retirer"][data-morceau="3135556"]').click();
	const envois = b.appels.length;
	b.appels.at(-1).rejeter(new TypeError('réseau'));
	await terminerMicrotaches();
	assert.equal(b.appels.length, envois + 1);
	assert.deepEqual(b.appels.at(-1).args.slice(0, 2), ['GET', '/api/soirees/s/manches/m/selection']);

	const signal = b.appels.at(-1).args[3].signal;
	b.q('[data-fermer-selection]').click();
	assert.equal(b.dialogue.open, false);
	assert.equal(signal.aborted, true);
	assert.equal(b.document.activeElement, b.declencheur);
	b.selection.demonter();
	assert.equal(b.q('[data-dialogue-selection]'), null);
});

test('une recherche pendant le chargement n’annule pas la lecture, et rien ne part avant elle (#324)', async () => {
	const b = banc();
	b.selection.ouvrir('m', b.declencheur);
	const lecture = b.appels.at(-1);
	await chercher(b, 'daft', [ONE_MORE_TIME]);
	assert.equal(lecture.args[3].signal.aborted, false, 'la recherche a sa propre annulation');
	const envois = b.appels.length;
	b.q('[data-ajouter-morceau="3135553"]').click();
	assert.equal(b.appels.length, envois, 'aucun remplacement depuis une Sélection pas encore lue');

	lecture.resoudre({ statut: 200, corps: { version: 2, morceaux: [HALO, GET_LUCKY] } });
	await terminerMicrotaches();
	b.q('[data-ajouter-morceau="3135553"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { version: 2, idsDeezer: [3135556, 67238735, 3135553] });
});

test('une lecture en échec bloque tout remplacement jusqu’à une relecture réussie (#324)', async () => {
	const b = banc();
	b.selection.ouvrir('m', b.declencheur);
	b.appels.at(-1).rejeter(new TypeError('réseau'));
	await terminerMicrotaches();
	assert.match(b.statut.textContent, /ne se charge pas/);
	const relire = b.q('[data-relire-selection]');
	assert.equal(relire.hidden, false);
	await chercher(b, 'daft', [ONE_MORE_TIME]);
	const envois = b.appels.length;
	b.q('[data-ajouter-morceau="3135553"]').click();
	assert.equal(b.appels.length, envois);

	relire.click();
	assert.deepEqual(b.appels.at(-1).args.slice(0, 2), ['GET', '/api/soirees/s/manches/m/selection']);
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 3, morceaux: [HALO] } });
	await terminerMicrotaches();
	assert.equal(relire.hidden, true);
	b.q('[data-ajouter-morceau="3135553"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { version: 3, idsDeezer: [3135556, 3135553] });
});

test('après une confirmation inconnue, rien ne part tant que la relecture n’a pas abouti (#324)', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO, GET_LUCKY]);
	b.q('[data-action-selection="retirer"][data-morceau="3135556"]').click();
	b.appels.at(-1).rejeter(new TypeError('réseau'));
	await terminerMicrotaches();
	b.appels.at(-1).rejeter(new TypeError('réseau'));
	await terminerMicrotaches();
	const envois = b.appels.length;
	b.q('[data-action-selection="retirer"][data-morceau="67238735"]').click();
	assert.equal(b.appels.length, envois);
	assert.equal(b.q('[data-relire-selection]').hidden, false);
});

test('une Sélection changée ailleurs est relue, sans écraser l’autre changement (#324)', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO]);
	await chercher(b, 'daft', [GET_LUCKY]);
	b.q('[data-ajouter-morceau="67238735"]').click();
	b.appels.at(-1).resoudre({ statut: 409, corps: { code: 'COMMANDE_PERIMEE', detail: 'La Sélection a changé.' } });
	await terminerMicrotaches();
	assert.deepEqual(b.appels.at(-1).args.slice(0, 2), ['GET', '/api/soirees/s/manches/m/selection']);
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 5, morceaux: [HALO, ONE_MORE_TIME] } });
	await terminerMicrotaches();
	assert.match(b.statut.textContent, /la voici relue/);
	assert.match(b.choisis.textContent, /One More Time/);
	b.q('[data-ajouter-morceau="67238735"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { version: 5, idsDeezer: [3135556, 3135553, 67238735] });
});

test('au clavier, le focus suit le Morceau déplacé et reste dans la liste après un retrait (#324)', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO, GET_LUCKY, ONE_MORE_TIME]);
	const descendre = b.q('[data-action-selection="descendre"][data-morceau="3135556"]');
	descendre.focus();
	descendre.click();
	const pendant = b.document.activeElement;
	assert.equal(pendant.getAttribute('data-cle'), 'descendre:3135556', 'le focus reste sur le geste pendant l’envoi');
	assert.ok(b.choisis.contains(pendant));
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 5, morceaux: [GET_LUCKY, HALO, ONE_MORE_TIME] } });
	await terminerMicrotaches();
	assert.equal(b.document.activeElement.getAttribute('data-cle'), 'descendre:3135556');
	assert.ok(b.choisis.contains(b.document.activeElement));

	b.document.activeElement.click();
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 6, morceaux: [GET_LUCKY, ONE_MORE_TIME, HALO] } });
	await terminerMicrotaches();
	assert.equal(b.document.activeElement.getAttribute('data-cle'), 'monter:3135556',
		'en bas de liste, le focus passe à un autre geste du même Morceau');

	const retirer = b.q('[data-action-selection="retirer"][data-morceau="3135553"]');
	retirer.focus();
	retirer.click();
	b.appels.at(-1).resoudre({ statut: 200, corps: { version: 7, morceaux: [GET_LUCKY, HALO] } });
	await terminerMicrotaches();
	assert.ok(b.choisis.contains(b.document.activeElement), 'le focus reste dans la Sélection');
});
