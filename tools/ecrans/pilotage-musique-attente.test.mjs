import assert from 'node:assert/strict';
import test from 'node:test';
import { creerAudioSalle } from '../../src/main/resources/static/js/audio-salle.mjs';
import { creerContexte } from '../../src/main/resources/static/js/contexte.mjs';
import { monterMusiqueDAttenteConsole, monterMusiqueDAttenteSalle } from '../../src/main/resources/static/js/pilotage-musique-attente.mjs';
import { terminerMicrotaches } from './karaoke-dom-factice.mjs';

const chemin = '/api/soirees/soiree/musique-attente';
const vue = (etat, morceauxDisponibles = null) => ({ musiqueAttente: { etat, morceauxDisponibles } });

test('la Console règle le son depuis le pilotage commun et attend une vue pour changer le bouton', async () => {
	const bouton = new EventTarget();
	const statut = {};
	const envois = [];
	let captures = 0;
	const confirmation = Promise.withResolvers();
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree', resynchroniser: () => captures++,
		envoyer(methode, route, corps, options) {
			envois.push({ methode, route, corps, options });
			return confirmation.promise;
		},
	});
	const console = monterMusiqueDAttenteConsole(bouton, statut, contexte);
	const clique = () => bouton.dispatchEvent(new Event('click'));
	console.afficher(vue('JOUE', true));
	clique();
	assert.equal(bouton.disabled, true);
	assert.equal(envois.length, 0);
	changerEtat('synchronisee');
	assert.equal(bouton.textContent, 'Couper la musique');
	assert.match(statut.textContent, /joue/);
	clique();
	clique();
	assert.equal(bouton.disabled, true);
	assert.equal(envois.length, 1);
	assert.deepEqual(envois[0].corps, { etat: 'COUPEE' });
	assert.equal(envois[0].methode, 'PUT');
	assert.equal(envois[0].route, chemin);
	confirmation.resolve({ statut: 200, corps: { etat: 'COUPEE' } });
	await terminerMicrotaches();
	assert.equal(captures, 1);
	assert.equal(bouton.textContent, 'Couper la musique');
	console.afficher(vue('COUPEE', true));
	assert.equal(bouton.textContent, 'Relancer la musique');
	assert.match(statut.textContent, /coupée/);
	console.afficher(vue('COUPEE', false));
	assert.equal(statut.textContent, 'Aucun morceau de Musique d’attente disponible');
	changerEtat('coupure');
	assert.equal(bouton.disabled, true);
	console.demonter();
});

test('la Console ne propose la musique que si l’Écran en a, et dit quoi faire sinon (#279, #282)', () => {
	const bouton = new EventTarget();
	const statut = {};
	const envois = [];
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree', resynchroniser() {},
		envoyer: async (...args) => { envois.push(args); return { statut: 200, corps: {} }; } });
	const console = monterMusiqueDAttenteConsole(bouton, statut, contexte);
	changerEtat('synchronisee');
	console.afficher(vue('JOUE', null));
	assert.equal(statut.textContent, 'En attente de la musique de l’Écran de salle');
	assert.equal(bouton.disabled, true);
	console.afficher(vue('JOUE', false));
	assert.equal(bouton.disabled, true);
	bouton.dispatchEvent(new Event('click'));
	assert.equal(envois.length, 0);
	console.afficher(vue('JOUE', true));
	assert.equal(bouton.disabled, false);
	console.demonter();
});

test('le reçu de la musique dit ce qui a changé (#279)', async () => {
	const bouton = new EventTarget();
	const annonces = [];
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree', resynchroniser() {},
		envoyer: async () => ({ statut: 200, corps: {} }), surEnvoi: (...a) => annonces.push(a) });
	const console = monterMusiqueDAttenteConsole(bouton, {}, contexte);
	changerEtat('synchronisee');
	console.afficher(vue('JOUE', true));
	bouton.dispatchEvent(new Event('click'));
	await terminerMicrotaches();
	assert.deepEqual(annonces.at(-1), ['accepte', 'Musique coupée.']);
	console.afficher(vue('COUPEE', true));
	bouton.dispatchEvent(new Event('click'));
	await terminerMicrotaches();
	assert.deepEqual(annonces.at(-1), ['accepte', 'Musique relancée.']);
	console.demonter();
});

test('la Console garde le réglage affiché après un refus sans redemander de capture', async () => {
	const bouton = new EventTarget();
	let captures = 0;
	let etatEnvoi;
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree', resynchroniser: () => captures++,
		envoyer: async () => ({ statut: 409, corps: { code: 'COMMANDE_SANS_EFFET' } }),
		surEnvoi: etat => { etatEnvoi = etat; },
	});
	const console = monterMusiqueDAttenteConsole(bouton, {}, contexte);
	console.afficher(vue('JOUE', true));
	changerEtat('synchronisee');
	bouton.dispatchEvent(new Event('click'));
	await terminerMicrotaches();
	assert.equal(etatEnvoi, 'refuse');
	assert.equal(captures, 0);
	assert.equal(bouton.textContent, 'Couper la musique');
	assert.equal(bouton.disabled, false);
	console.demonter();
});

test('la salle applique la coupure dès la capture et ne relance qu’après le signal de Manche', async () => {
	let audible, source;
	const attente = { name: 'Attente.ogg', webkitRelativePath: 'Musique/Attente/Attente.ogg' };
	const audio = creerAudioSalle({ lecteur: {
		async debloquer() {},
		async charger(fichier) { source = fichier; },
		async lire() { audible = source; },
		detruire() { audible = undefined; },
		position: () => 0, surFin: () => () => {}, surErreur: () => () => {},
	}, coordonner(surAttente) {
		return { activer: surAttente, signalerSonDeManche: actif => surAttente(!actif),
			attendreSonDeManche: async () => true, annoncerMorceaux() {}, publierDisponibilite: (disponibles, signal, publier) => publier(), detruire() {} };
	} });
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree', envoyer: async () => ({ statut: 200 }) });
	const salle = monterMusiqueDAttenteSalle(audio, contexte);
	audio.choisirDossier([attente]);
	await audio.activerSon();
	await terminerMicrotaches();
	assert.equal(audible, undefined);
	salle.afficher(vue('COUPEE'));
	changerEtat('synchronisee');
	await terminerMicrotaches();
	assert.equal(audible, undefined);

	const montage = Promise.withResolvers();
	salle.afficher(vue('JOUE'), montage.promise);
	await terminerMicrotaches();
	assert.equal(audible, undefined);
	await audio.signalerSonDeManche(true);
	montage.resolve();
	await terminerMicrotaches();
	assert.equal(audible, undefined);
	await audio.signalerSonDeManche(false);
	await terminerMicrotaches();
	assert.equal(audible, attente);
	salle.afficher(vue('COUPEE'));
	assert.equal(audible, undefined);
	salle.afficher(vue('JOUE'));
	await terminerMicrotaches();
	assert.equal(audible, attente);
	changerEtat('coupure');
	assert.equal(audible, undefined);
	salle.demonter();
	await audio.detruire();
});

test('la salle signale seulement la disponibilité du dossier choisi, dans l’ordre des choix', async () => {
	const envois = [];
	const confirmation = Promise.withResolvers();
	let dossierChoisi;
	const audio = {
		reglerMusiqueDAttente() {},
		surChangement(rappel) { dossierChoisi = rappel; return () => { dossierChoisi = undefined; }; },
		publierDisponibilite: (disponibles, signal, publier) => publier(),
	};
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree',
		envoyer(methode, route, corps, options) {
			envois.push({ methode, route, corps, options });
			return envois.length === 1 ? confirmation.promise : Promise.resolve({ statut: 200 });
		},
	});
	const salle = monterMusiqueDAttenteSalle(audio, contexte);
	dossierChoisi({ fichiers: [], morceauxDisponibles: false });
	assert.equal(envois.length, 0);
	changerEtat('synchronisee');
	await terminerMicrotaches();
	const fichiers = [{ name: 'Fichier local.ogg' }];
	dossierChoisi({ fichiers, morceauxDisponibles: true });
	dossierChoisi({ fichiers, morceauxDisponibles: true, sonDebloque: true });
	assert.equal(envois.length, 1);
	confirmation.resolve({ statut: 200 });
	await terminerMicrotaches();
	assert.deepEqual(envois.map(({ methode, route, corps }) => ({ methode, route, corps })), [
		{ methode: 'PUT', route: chemin + '/disponibilite', corps: { morceauxDisponibles: false } },
		{ methode: 'PUT', route: chemin + '/disponibilite', corps: { morceauxDisponibles: true } },
	]);
	salle.demonter();
	assert.equal(dossierChoisi, undefined);
});

test('la salle ignore l’absence si le dossier change pendant la vérification des autres fenêtres', async t => {
	const envois = [];
	const verification = Promise.withResolvers();
	let dossierChoisi, signalAbsence;
	const audio = {
		reglerMusiqueDAttente() {},
		surChangement(rappel) { dossierChoisi = rappel; return () => {}; },
		async publierDisponibilite(disponibles, signal, publier) {
			if (!disponibles) {
				signalAbsence = signal;
				await verification.promise;
			}
			await publier();
		},
	};
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree',
		async envoyer(methode, route, { morceauxDisponibles }) {
			envois.push(morceauxDisponibles);
			return { statut: 200 };
		},
	});
	const salle = monterMusiqueDAttenteSalle(audio, contexte);
	t.after(() => salle.demonter());
	changerEtat('synchronisee');
	dossierChoisi({ fichiers: [], morceauxDisponibles: false });
	dossierChoisi({ fichiers: [{ name: 'Ambiance.ogg' }], morceauxDisponibles: true });
	assert.equal(signalAbsence.aborted, true);
	verification.resolve();
	await terminerMicrotaches();
	assert.deepEqual(envois, [true], 'seul le dernier choix de dossier doit être publié');
});

test('la salle signale l’absence de morceaux quand elle a écarté tous ceux du dossier comme illisibles', async () => {
	const envois = [];
	const illisible = { name: 'Abîmé.ogg', webkitRelativePath: 'Musique/Attente/Abîmé.ogg' };
	const audio = creerAudioSalle({ lecteur: {
		async debloquer() {},
		async charger() { throw new Error('Fichier audio illisible.'); },
		async lire() {},
		detruire() {},
		position: () => 0, surFin: () => () => {}, surErreur: () => () => {},
	}, coordonner(surAttente) {
		// Fenêtre seule : aucune autre n'a de morceaux.
		return { activer: surAttente, signalerSonDeManche() {}, attendreSonDeManche: async () => true,
			annoncerMorceaux() {}, publierDisponibilite: (disponibles, signal, publier) => publier(), detruire() {} };
	} });
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree',
		async envoyer(methode, route, corps) { envois.push({ methode, route, corps }); return { statut: 200 }; } });
	const salle = monterMusiqueDAttenteSalle(audio, contexte);
	changerEtat('synchronisee');
	await audio.activerSon();
	audio.choisirDossier([illisible]);
	await terminerMicrotaches();
	assert.deepEqual(envois.map(({ corps }) => corps), [{ morceauxDisponibles: true }]);

	salle.afficher(vue('JOUE', true));
	await terminerMicrotaches();
	assert.deepEqual(envois, [
		{ methode: 'PUT', route: chemin + '/disponibilite', corps: { morceauxDisponibles: true } },
		{ methode: 'PUT', route: chemin + '/disponibilite', corps: { morceauxDisponibles: false } },
	]);
	salle.demonter();
	await audio.detruire();
});

test('la salle signale les morceaux de la Bibliothèque de base sans attendre de dossier, mais rien tant qu’elle n’en sait rien', async () => {
	const envois = [];
	let changer;
	const audio = {
		reglerMusiqueDAttente() {},
		surChangement(rappel) { changer = rappel; return () => {}; },
		publierDisponibilite: (disponibles, signal, publier) => publier(),
	};
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree',
		envoyer(methode, route, corps) { envois.push(corps); return Promise.resolve({ statut: 200 }); } });
	const salle = monterMusiqueDAttenteSalle(audio, contexte);
	changerEtat('synchronisee');
	changer({ fichiers: null, morceauxDisponibles: null });
	await terminerMicrotaches();
	assert.deepEqual(envois, [], 'catalogue pas encore lu : rien à signaler');
	changer({ fichiers: null, morceauxDisponibles: true });
	await terminerMicrotaches();
	assert.deepEqual(envois, [{ morceauxDisponibles: true }]);
	salle.demonter();
});

test('l’Écran installé signale aussitôt le catalogue déjà chargé quand il rejoint une Soirée', async () => {
	const envois = [];
	const audio = {
		etat: () => ({ fichiers: null, morceauxDisponibles: true }),
		reglerMusiqueDAttente() {},
		surChangement: () => () => {},
		publierDisponibilite: (disponibles, signal, publier) => publier(),
	};
	const { contexte, changerEtat } = creerContexte({ soireeId: 'soiree',
		async envoyer(methode, route, corps) { envois.push(corps); return { statut: 200 }; } });
	const salle = monterMusiqueDAttenteSalle(audio, contexte);
	changerEtat('synchronisee');
	await terminerMicrotaches();
	assert.deepEqual(envois, [{ morceauxDisponibles: true }]);
	salle.demonter();
});
