import { test } from 'node:test';
import assert from 'node:assert/strict';
import { creerSuiviEcran, lireFichiersDuDossier } from '../../src/main/resources/static/js/ecran-installe.mjs';
import { etatDeLEcran, lienAppairage } from '../../src/main/resources/static/js/ecrans-des-salles.mjs';

test('réutilise le même accès pour chaque Soirée puis revient en attente', async () => {
	const identifiants = [null, 'une', 'une', 'deux', null];
	const affichages = [], signaux = [];
	const suivi = creerSuiviEcran({
		envoyer: async etat => {
			signaux.push(etat);
			return { ok: true, corps: { nomLieu: 'Le Piano', soireeId: identifiants.shift() } };
		},
		etatLecteur: () => ({ sonAutorise: true, sourceMusique: 'BIBLIOTHEQUE_DE_BASE' }),
		surSalle: async salle => affichages.push(salle.soireeId),
	});
	for (let i = 0; i < 5; i++) await suivi.actualiser();
	assert.deepEqual(affichages, [null, 'une', 'deux', null]);
	assert.equal(signaux.length, 5);
});

test('une coupure laisse la vue en place et un refus efface l’accès', async () => {
	const reponses = [{ statut: 0 }, { statut: 401 }, { statut: 0 }];
	let revocations = 0, coupures = 0;
	const suivi = creerSuiviEcran({
		envoyer: async () => reponses.shift(),
		etatLecteur: () => ({}),
		surSalle: () => assert.fail('La vue ne doit pas changer sur un refus.'),
		surRefus: () => revocations++,
		surCoupure: () => coupures++,
	});
	await suivi.actualiser();
	await suivi.actualiser();
	await suivi.actualiser();
	assert.equal(coupures, 1);
	assert.equal(revocations, 1);
	assert.equal(reponses.length, 1);
});

test('le dossier mémorisé conserve les chemins relatifs utilisés par Attente', async () => {
	const dossier = (name, entrees) => ({ name, kind: 'directory', async *values() { yield* entrees; } });
	const fichier = (name) => ({ name, kind: 'file', getFile: async () => new File([''], name) });
	const racine = dossier('Le Piano', [dossier('Attente', [fichier('Ambiance.ogg')]), fichier('Chanson.mp3')]);
	const fichiers = await lireFichiersDuDossier(racine);
	assert.deepEqual(fichiers.map(f => f.webkitRelativePath), ['Le Piano/Attente/Ambiance.ogg', 'Le Piano/Chanson.mp3']);
});

test('les états de l’Écran restent lisibles et la clé reste dans le fragment', () => {
	assert.equal(etatDeLEcran({ installe: false }), 'Écran non installé · Non connecté');
	assert.equal(etatDeLEcran({ installe: true, connecte: false, lecteur: { sonAutorise: false, sourceMusique: 'DOSSIER_DU_LIEU' } }),
		'Écran installé · Non connecté · Son bloqué · Dossier du Lieu');
	const url = new URL(lienAppairage('https://exemple.fr', 'cle-fictive'));
	assert.equal(url.search, '');
	assert.equal(url.hash, '#appairage=cle-fictive');
});
