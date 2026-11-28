import assert from 'node:assert/strict';
import { test } from 'node:test';
import { commandesLibreService, texteAnnonce } from '../../src/main/resources/static/js/pilotage-libre-service.mjs';

const racine = '/api/soirees/box';
const premiere = { soiree: { pilotage: 'LIBRE_SERVICE', etat: 'OUVERTE' },
	libreService: { prochaineMancheId: 'premiere', musiqueAttente: 'JOUE' } };

test('Seul le Libre-service montre les commandes et il cible la prochaine Manche affichée', () => {
	assert.equal(commandesLibreService({ ...premiere, soiree: { pilotage: 'MANUEL' } }, racine), null);
	const commandes = commandesLibreService(premiere, racine);
	assert.deepEqual(commandes.LANCER, { methode: 'POST', chemin: `${racine}/commandes`,
		corps: { action: 'LANCER', mancheId: 'premiere' } });
	assert.deepEqual(commandes.MUSIQUE.corps, { etat: 'COUPEE', etatAttendu: 'JOUE' });
	assert.equal(commandes.MANCHE_SUIVANTE, undefined);
	assert.equal(commandesLibreService({ ...premiere, soiree: { ...premiere.soiree, etat: 'TERMINEE' } }, racine), null);
});

test('Les gestes de Manche ciblent le Passage actif du Karaoké et du Freestyle', () => {
	const vue = { ...premiere, soiree: { ...premiere.soiree, etat: 'EN_COURS' }, modeEnCours: 'KARAOKE',
		mancheActive: { id: 'karaoke', etat: 'EN_PAUSE' }, karaoke: { courant: { etapeId: 'passage', etat: 'EN_PAUSE' } } };
	const commandes = commandesLibreService(vue, racine);
	assert.deepEqual(commandes.PASSER_ETAPE, { methode: 'POST', chemin: `${racine}/manches/karaoke/commandes`,
		corps: { action: 'PASSER_ETAPE', etapeId: 'passage' }, confirmation: 'Passer ce Passage ?' });
	assert.equal(commandes.REPRENDRE.corps.etapeId, 'passage');
	assert.equal(commandes.TERMINER.confirmation, 'Terminer la Manche ?');
	assert.equal(commandes.MANCHE_SUIVANTE, undefined);
	assert.equal(commandesLibreService({ ...vue, karaoke: { courant: { etapeId: 'clos', etat: 'SAUTE' } } }, racine).PASSER_ETAPE, undefined);
	const entreManches = commandesLibreService({ ...vue, mancheActive: null }, racine);
	assert.equal(entreManches.TERMINER, undefined);
	assert.equal(entreManches.MANCHE_SUIVANTE.corps.mancheId, 'premiere');
	const freestyle = { ...vue, modeEnCours: 'FREESTYLE', mancheActive: { id: 'freestyle', etat: 'EN_COURS' },
		freestyle: { courant: { etapeId: 'rap', etat: 'APPELE' } } };
	assert.deepEqual(commandesLibreService(freestyle, racine).PASSER_ETAPE, {
		methode: 'POST', chemin: `${racine}/manches/freestyle/commandes`,
		corps: { action: 'PASSER_ETAPE', etapeId: 'rap' }, confirmation: 'Passer ce Passage ?',
	});
});

test('Une capture ne rejoue jamais une annonce de la salle', () => {
	const vue = { annoncePilotage: { pseudo: 'Léa', action: 'LANCER_MANCHE' } };
	assert.equal(texteAnnonce(vue, { source: 'capture' }), '');
	assert.equal(texteAnnonce(vue, { source: 'evenement' }), 'Léa lance la Manche');
	assert.equal(texteAnnonce({ annoncePilotage: { pseudo: 'Tom', action: 'PASSER_PASSAGE' } },
		{ source: 'evenement' }), 'Tom passe le Passage');
});
