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

async function ouvrirAvec(b, morceaux) {
	b.selection.ouvrir('m', b.declencheur);
	assert.deepEqual(b.appels.at(-1).args.slice(0, 2), ['GET', '/api/soirees/s/manches/m/selection']);
	assert.equal(b.appels.at(-1).args[3].annoncer, false);
	b.appels.at(-1).resoudre({ statut: 200, corps: { morceaux } });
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
		{ idsDeezer: [3135556, 67238735] }]);
	assert.equal(b.q('[data-ajouter-morceau="3135553"]').disabled, true, 'un seul envoi à la fois');
	b.appels.at(-1).resoudre({ statut: 200, corps: { morceaux: [HALO, GET_LUCKY] } });
	await terminerMicrotaches();
	assert.equal(b.statut.textContent, 'Get Lucky ajouté.');
	assert.equal(b.q('[data-ajouter-morceau="67238735"]').disabled, true, 'déjà dans la Sélection');
	assert.equal(b.q('[data-ajouter-morceau="3135553"]').disabled, false);
});

test('déplace, retire et mélange en remplaçant la Sélection', async () => {
	const b = banc();
	await ouvrirAvec(b, [HALO, GET_LUCKY, ONE_MORE_TIME]);
	b.q('[data-action-selection="descendre"][data-morceau="3135556"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { idsDeezer: [67238735, 3135556, 3135553] });
	b.appels.at(-1).resoudre({ statut: 200, corps: { morceaux: [GET_LUCKY, HALO, ONE_MORE_TIME] } });
	await terminerMicrotaches();

	b.q('[data-action-selection="retirer"][data-morceau="3135556"]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { idsDeezer: [67238735, 3135553] });
	b.appels.at(-1).resoudre({ statut: 200, corps: { morceaux: [GET_LUCKY, ONE_MORE_TIME] } });
	await terminerMicrotaches();

	b.q('[data-melanger-selection]').click();
	assert.deepEqual(b.appels.at(-1).args[2], { idsDeezer: [3135553, 67238735] });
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
