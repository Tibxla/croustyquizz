import { test } from 'node:test';
import assert from 'node:assert/strict';
import * as installation from '../../src/main/resources/static/js/ecran-installe.mjs';
import * as consoleEcrans from '../../src/main/resources/static/js/ecrans-des-salles.mjs';

const { creerSuiviEcran, lireFichiersDuDossier } = installation;
const { etatDeLEcran, lienAppairage } = consoleEcrans;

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

test('l’adresse fixe d’un Écran à installer indique de passer par la Console', async () => {
	const scene = { hidden: true }, accueil = { hidden: true }, message = { hidden: true };
	const elements = { '[data-scene-soiree]': scene, '[data-salle-accueil]': accueil, '[data-salle-message]': message };
	const navigateur = new EventTarget();
	Object.assign(navigateur, { location: { hash: '' }, localStorage: { getItem: () => null } });
	await installation.monterEcranInstalle({
		defaultView: navigateur, querySelector: selecteur => elements[selecteur] ?? null,
	}, () => assert.fail('Aucune Soirée ne peut être montée.'));
	assert.equal(scene.hidden, true);
	assert.equal(accueil.hidden, false);
	assert.deepEqual(message, { hidden: false, textContent: 'Installe cet Écran depuis la Console d’animation.' });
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

test('la mise en route par clé s’arrête dès le lancement et ne revient pas au Podium', () => {
	assert.equal(installation.peutInstallerParCle('PREPARATION'), true);
	assert.equal(installation.peutInstallerParCle('OUVERTE'), true);
	assert.equal(installation.peutInstallerParCle('EN_COURS'), false);
	assert.equal(installation.peutInstallerParCle('TERMINEE'), false);
});

test('une coupure brève reste silencieuse, une coupure prolongée s’efface à la reprise', t => {
	t.mock.timers.enable({ apis: ['setTimeout'] });
	const annonce = { hidden: true };
	const connexion = installation.creerAnnonceDeReconnexion(annonce);
	connexion('coupure');
	t.mock.timers.tick(2900);
	assert.equal(annonce.hidden, true);
	connexion('synchronisee');
	t.mock.timers.tick(3000);
	assert.equal(annonce.hidden, true);
	connexion('coupure');
	t.mock.timers.tick(1500);
	connexion('synchronisation');
	t.mock.timers.tick(1500);
	assert.equal(annonce.hidden, false);
	connexion('synchronisee');
	assert.equal(annonce.hidden, true);
});

test('la Console donne une action pour remettre en service le son et le dossier', () => {
	const lecteur = { sonAutorise: false, sourceMusique: 'DOSSIER_DU_LIEU', etatDossier: 'ATTENTE_ILLISIBLE',
		incidentManche: 'AUTRE_LECTEUR_INSTRUMENTALE', instrumentalesDeclarees: 2 };
	const conseils = consoleEcrans.conseilsLecteur(lecteur, true).join(' ');
	assert.match(conseils, /Son bloqué.*raccourci d’installation/);
	assert.match(conseils, /Aucun morceau lisible dans Attente.*dossier du Lieu/);
	assert.match(conseils, /Un autre Écran de salle joue l’Instrumentale.*Écran désigné/);
	assert.match(consoleEcrans.etatDeLEcran({ installe: true, connecte: true, lecteur }), /2 Instrumentales déclarées/);
	assert.match(consoleEcrans.conseilsLecteur(lecteur, false)[0], /lien de préparation/);
});

test('la barre alerte seulement quand tous les Écrans connectés de la Soirée signalent un son coupé', () => {
	const coupe = { connecte: true, lecteur: { sonAutorise: false } };
	const autorise = { connecte: true, lecteur: { sonAutorise: true } };
	const deconnecte = { ...coupe, connecte: false };
	assert.equal(consoleEcrans.sonDesEcransCoupe([coupe]), true);
	assert.equal(consoleEcrans.sonDesEcransCoupe([deconnecte, coupe]), true);
	assert.equal(consoleEcrans.sonDesEcransCoupe([coupe, autorise]), false);
	assert.equal(consoleEcrans.sonDesEcransCoupe([coupe, { connecte: true, lecteur: null }]), false);
	assert.equal(consoleEcrans.sonDesEcransCoupe([deconnecte]), false);
	assert.equal(consoleEcrans.sonDesEcransCoupe([]), false);
	assert.doesNotMatch(consoleEcrans.etatDeLEcran(coupe), /Son bloqué/, 'Le diagnostic donne déjà l’état et la consigne.');
	assert.doesNotMatch(consoleEcrans.conseilsLecteur(coupe.lecteur, true, { alerteDansLaBarre: true })[0], /Son bloqué/);
});
