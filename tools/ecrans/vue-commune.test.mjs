import test from 'node:test';
import assert from 'node:assert/strict';
import { afficherClassementDeSalle, decrireBarre, decrireClassementDeSalle, decrireConnexion, decrirePalmaresDeSalle, decrireTransition,
	decrireVue, enumererInterpretes, libellesTransition }
	from '../../src/main/resources/static/js/vue-commune.mjs';

test('la Console conserve le libellé Équipe d’une Soirée existante', () => {
	const vue = { soiree: { etat: 'OUVERTE', format: 'EQUIPE', pilotage: 'MANUEL' }, joueurs: [], classement: [] };
	assert.equal(decrireVue(vue).resume, 'Ouverte · Équipe · Pilotage manuel');
});
import { creerDocument } from './karaoke-dom-factice.mjs';

function creerZoneClassement() {
	const document = creerDocument();
	const zone = document.createElement('section');
	zone.hidden = true;
	const message = document.createElement('p');
	message.textContent = 'Aucun point attribué.';
	zone.append(document.createElement('h2'), document.createElement('ol'), message);
	return zone;
}

test('la partie commune restitue les données du serveur, y compris les personnes déconnectées et les points corrigés', () => {
	const vue1 = { soiree: { titre: 'Soirée de test', etat: 'EN_COURS', format: 'SOLO', pilotage: 'MANUEL', codeAcces: 'DEMO01' },
		modeEnCours: 'BLIND_TEST', mancheActive: { ordre: 2, etat: 'EN_PAUSE' },
		joueurs: [{ id: 'j1', pseudo: '<script>Joueur</script>', connecte: false }], joueurId: 'j1', eligiblePourMancheActive: false,
		classement: [{ concurrentId: 'j1', rang: 1, nom: 'Joueur', points: 850 }], dernierBuzz: { pseudo: 'Joueur' },
		programme: [{ ordre: 2, mode: 'BLIND_TEST', etat: 'EN_PAUSE' }], resultatPersonnel: { pointsGagnes: 850 },
	};
	const description = decrireVue(vue1);
	assert.equal(description.manche, 'Blind test · Manche 3 · En pause');
	assert.deepEqual(decrireVue(vue1, { ecran: 'console' }).joueurs, ['<script>Joueur</script> · déconnecté']);
	assert.deepEqual(description.classement, ['1. Joueur · 850 points']);
	// Le pseudo passe dans l'en-tête de la Manette (#280) : la ligne personnelle ne le répète pas.
	assert.equal(description.pseudo, '<script>Joueur</script>');
	assert.equal(description.personnel, 'Rang 1 · 850 points · Tu participeras à la prochaine Manche. · 850 points à la dernière correction');
	assert.deepEqual(description.programme, ['3. Blind test · En pause']);
});

test('la salle affiche dix lignes entre deux Manches et retire le classement pendant une Manche', () => {
	const classement = Array.from({ length: 12 }, (_, i) => ({ rang: i + 1, nom: `Joueur ${i + 1}`, points: 15 - i }));
	const vue = { soiree: { etat: 'EN_COURS' }, mancheActive: null, classement };
	const description = decrireClassementDeSalle(vue);
	assert.equal(description.titre, 'Classement général · Top 10');
	assert.equal(description.lignes.length, 10);
	assert.equal(description.lignes.at(-1), '10. Joueur 10 · 6 points');
	assert.equal(decrireClassementDeSalle({ ...vue, mancheActive: { ordre: 1, etat: 'EN_PAUSE' } }), null);
	// Sans aucun point, la salle accueille les arrivées plutôt qu'un classement vide (#281, I11).
	assert.equal(decrireClassementDeSalle({ ...vue, classement: [] }), null);
	assert.equal(decrireClassementDeSalle({ ...vue, soiree: { etat: 'OUVERTE' }, classement: [] }), null);

	const zone = creerZoneClassement();
	assert.equal(afficherClassementDeSalle(zone, vue), true);
	assert.equal(zone.querySelector('ol').childElementCount, 10);
	assert.equal(zone.querySelector('ol').children.at(-1).textContent, '10. Joueur 10 · 6 points');
	assert.equal(afficherClassementDeSalle(zone, { ...vue, mancheActive: { ordre: 1, etat: 'EN_PAUSE' } }), false);
	assert.equal(zone.hidden, true);
});

test('le titre des Joueurs compte la présence du cinquième Joueur, même quand sa ligne est masquée', () => {
	const joueurs = ['Léa', 'Sam', 'Lou', 'Jo', 'Maé'].map(pseudo => ({ pseudo, connecte: true }));
	const vue = { soiree: { etat: 'OUVERTE' }, joueurs, classement: [] };
	assert.equal(decrireVue(vue).titreJoueurs, 'Joueurs (5) · 5 en ligne');
	joueurs[4].connecte = false;
	assert.equal(decrireVue(vue).titreJoueurs, 'Joueurs (5) · 4 en ligne');
});

test('le podium réunit les ex æquo sur la même marche et distingue le rang, les noms et les points', () => {
	const zone = creerZoneClassement();
	const vue = { soiree: { etat: 'TERMINEE' }, mancheActive: null, classement: [
		{ rang: 1, nom: 'Lou', points: 10 }, { rang: 1, nom: 'Sam', points: 10 },
		{ rang: 3, nom: 'Léa', points: 1 }, { rang: 3, nom: 'Maé', points: 1 },
		{ rang: 5, nom: 'Noémie', points: 0 },
	] };
	assert.equal(afficherClassementDeSalle(zone, vue, { source: 'capture' }), true);
	assert.equal(zone.hidden, false);
	assert.equal(zone.querySelector('h2').textContent, 'Podium final');
	assert.equal(zone.querySelector('p').hidden, true);
	assert.deepEqual(zone.querySelector('ol').children.map(marche => marche.getAttribute('data-rang')), ['1', '3']);
	assert.deepEqual(zone.querySelector('ol').children.map(marche => ({
		rang: marche.querySelector('.salle__podium-rang')?.textContent,
		noms: marche.querySelectorAll('.salle__podium-nom').map(nom => nom.textContent),
		points: marche.querySelectorAll('.salle__podium-points').map(points => points.textContent),
	})), [
		{ rang: '1', noms: ['Lou', 'Sam'], points: ['10 points', '10 points'] },
		{ rang: '3', noms: ['Léa', 'Maé'], points: ['1 point', '1 point'] },
	]);
});

test('chaque marche affiche jusqu’à trois noms et annonce combien de concurrents restent', () => {
	const zone = creerZoneClassement();
	const classement = Array.from({ length: 5 }, (_, i) => ({ rang: 1, nom: `Joueur ${i + 1}`, points: 10 }));
	for (const nombre of [2, 3, 4, 5]) {
		afficherClassementDeSalle(zone, { soiree: { etat: 'TERMINEE' }, classement: classement.slice(0, nombre) },
			{ source: 'capture' });
		const marche = zone.querySelector('.salle__podium-marche');
		assert.equal(marche.getAttribute('data-nombre'), String(nombre));
		assert.deepEqual(marche.querySelectorAll('.salle__podium-nom').map(nom => nom.textContent),
			nombre === 2 ? ['Joueur 1', 'Joueur 2'] : ['Joueur 1', 'Joueur 2', 'Joueur 3']);
		const lignes = marche.querySelector('.salle__podium-concurrents').children;
		assert.equal(lignes.length, Math.min(nombre, 4));
		if (nombre > 3) assert.equal(lignes.at(-1).textContent, nombre === 4 ? 'et 1 autre' : 'et 2 autres');
	}
});

test('une capture de la fin de Soirée affiche le podium immobile, même avant un événement', () => {
	const vue = { soiree: { etat: 'TERMINEE' }, classement: [{ rang: 1, nom: 'Lou', points: 10 }] };
	const zone = creerZoneClassement();
	const entree = 'salle__classement--entree';
	afficherClassementDeSalle(zone, vue, { source: 'capture' });
	assert.equal(zone.classList.contains(entree), false);
	afficherClassementDeSalle(zone, vue, { source: 'evenement', type: 'classement-modifie' });
	assert.equal(zone.classList.contains(entree), false);
});

test('un événement reçu pendant l’entrée du podium conserve ses marches jusqu’à la dernière fin d’animation', () => {
	const vue = { soiree: { etat: 'TERMINEE' }, classement: [
		{ rang: 1, nom: 'Lou', points: 10 }, { rang: 2, nom: 'Sam', points: 5 },
	] };
	const evenement = { source: 'evenement', type: 'soiree-terminee' };
	const zone = creerZoneClassement();
	const entree = 'salle__classement--entree';

	afficherClassementDeSalle(zone, vue, evenement);
	assert.equal(zone.classList.contains(entree), true);
	const liste = zone.querySelector('ol');
	const [premiere, deuxieme] = liste.children;
	const vueSuivante = { ...vue, classement: vue.classement.map(ligne => ({ ...ligne })) };
	afficherClassementDeSalle(zone, vueSuivante, { source: 'evenement', type: 'classement-modifie' });
	assert.equal(zone.classList.contains(entree), true);
	assert.equal(liste.children[0] === premiere && liste.children[1] === deuxieme, true);
	afficherClassementDeSalle(zone, vueSuivante, { source: 'capture' });
	assert.equal(zone.classList.contains(entree), true);

	liste.dispatchEvent({ type: 'animationend', animationName: 'entree-marche', target: deuxieme });
	assert.equal(zone.classList.contains(entree), true);
	liste.dispatchEvent({ type: 'animationend', animationName: 'entree-marche', target: premiere });
	assert.equal(zone.classList.contains(entree), false);
	afficherClassementDeSalle(zone, vueSuivante, evenement);
	assert.equal(zone.classList.contains(entree), false);
	assert.equal(liste.children[0] === premiere, true);
});

test('quitter la fin de Soirée pendant l’entrée retire l’animation', () => {
	const vue = { soiree: { etat: 'TERMINEE' }, classement: [{ rang: 1, nom: 'Lou', points: 10 }] };
	const zone = creerZoneClassement();
	afficherClassementDeSalle(zone, vue, { source: 'evenement', type: 'soiree-terminee' });
	afficherClassementDeSalle(zone, { ...vue, soiree: { etat: 'EN_COURS' } }, { source: 'capture' });
	assert.equal(zone.classList.contains('salle__classement--entree'), false);
});

test('sans point attribué, la fin de Soirée affiche le message à la place des marches', () => {
	const zone = creerZoneClassement();
	afficherClassementDeSalle(zone, { soiree: { etat: 'TERMINEE' }, classement: [] }, { source: 'capture' });
	assert.equal(zone.querySelector('ol').hidden, true);
	const message = zone.querySelector('p');
	assert.equal(message.hidden, false);
	assert.equal(message.textContent, 'Aucun point attribué.');
});

test('la Manette affiche le rang hors du Top 10 et indique les Joueurs encore sans classement', () => {
	const vue = { soiree: { format: 'SOLO' }, joueurs: [{ id: 'j', pseudo: 'Léa' }], joueurId: 'j',
		classement: [{ concurrentId: 'j', rang: 12, nom: 'Léa', points: 1 }] };
	assert.equal(decrireVue(vue).personnel, 'Rang 12 · 1 point');
	// Sans classement, la Manette ne dit rien plutôt qu'un « Non classé · 0 point » qui inquiète (#279).
	assert.equal(decrireVue({ ...vue, classement: [] }).personnel, '');
});

test('pendant une Manche sans points (Karaoké, Freestyle), la Manette ne montre pas le classement (#279)', () => {
	const vue = { soiree: { format: 'SOLO' }, joueurs: [{ id: 'j', pseudo: 'Léa' }], joueurId: 'j', mancheActive: { ordre: 0 },
		eligiblePourMancheActive: true, classement: [{ concurrentId: 'j', rang: 2, nom: 'Léa', points: 5 }] };
	for (const modeEnCours of ['KARAOKE', 'FREESTYLE']) assert.equal(decrireVue({ ...vue, modeEnCours }).personnel, '', modeEnCours);
	assert.equal(decrireVue({ ...vue, modeEnCours: 'QUIZ' }).personnel, 'Rang 2 · 5 points');
});

test('le Format et le Pilotage restent sur la Console, pas sur la Manette ni sur la salle (#279)', () => {
	const vue = { soiree: { etat: 'EN_COURS', format: 'SOLO', pilotage: 'MANUEL' }, joueurs: [], classement: [] };
	assert.equal(decrireVue(vue, { ecran: 'console' }).resume, 'En cours · Solo · Pilotage manuel');
	assert.equal(decrireVue(vue, { ecran: 'manette' }).resume, '');
	assert.equal(decrireVue(vue, { ecran: 'ecran' }).resume, '');
});

test('seule la Console voit qui est déconnecté ; ailleurs, les pseudos suffisent (#279)', () => {
	const vue = { soiree: {}, joueurs: [{ id: 'a', pseudo: 'Léa', connecte: true }, { id: 'b', pseudo: 'Max', connecte: false }], classement: [] };
	assert.deepEqual(decrireVue(vue, { ecran: 'console' }).joueurs, ['Léa · connecté', 'Max · déconnecté']);
	assert.deepEqual(decrireVue(vue, { ecran: 'ecran' }).joueurs, ['Léa', 'Max']);
	assert.deepEqual(decrireVue(vue, { ecran: 'manette' }).joueurs, ['Léa', 'Max']);
	assert.equal(decrireVue(vue, { ecran: 'console' }).titreJoueurs, 'Joueurs (2) · 1 en ligne');
	assert.equal(decrireVue(vue, { ecran: 'ecran' }).titreJoueurs, 'Joueurs (2)');
	assert.equal(decrireVue(vue, { ecran: 'manette' }).titreJoueurs, 'Joueurs (2)');
});

test('le Buzz ne s’affiche que hors Manche, et seulement s’il y en a un (#281, M4)', () => {
	const vue = { soiree: { etat: 'EN_COURS' }, joueurs: [], classement: [], modeEnCours: null, dernierBuzz: null };
	assert.equal(decrireVue(vue).buzz, '');
	assert.equal(decrireVue({ ...vue, dernierBuzz: { pseudo: 'Léa' } }).buzz, 'Dernier Buzz : Léa');
	assert.equal(decrireVue({ ...vue, modeEnCours: 'KARAOKE', dernierBuzz: { pseudo: 'Léa' } }).buzz, '');
});

test('l’état de connexion ne prend la parole qu’en cas de coupure (#279)', () => {
	assert.deepEqual(decrireConnexion('synchronisee'), { texte: 'En direct', coupure: false });
	assert.deepEqual(decrireConnexion('synchronisation'), { texte: 'Connexion…', coupure: false });
	assert.deepEqual(decrireConnexion('coupure'), { texte: 'Connexion perdue, on se reconnecte…', coupure: true });
});

test('l’avertissement du retardataire ne dépend que de eligiblePourMancheActive, quel que soit le Mode de jeu', () => {
	// Le serveur met ce champ à vrai quand le Mode de jeu de la Manche active admet les retardataires (Karaoké, Freestyle).
	const vue = { soiree: {}, mancheActive: { ordre: 0 }, joueurs: [{ id: 'j', pseudo: 'Jo' }], joueurId: 'j', classement: [] };
	for (const modeEnCours of ['QUIZ', 'BLIND_TEST', 'KARAOKE', 'FREESTYLE']) {
		assert.match(decrireVue({ ...vue, modeEnCours, eligiblePourMancheActive: false }).personnel, /Tu participeras/, modeEnCours);
		assert.equal(decrireVue({ ...vue, modeEnCours, eligiblePourMancheActive: true }).personnel, '', modeEnCours);
	}
	assert.equal(decrireVue({ ...vue, mancheActive: null, modeEnCours: null, eligiblePourMancheActive: false }).personnel, '');
});

test('le résumé de la Console affiche le Pilotage de la Soirée', () => {
	const vue = { soiree: { etat: 'EN_COURS', format: 'SOLO', pilotage: 'AUTOMATIQUE' }, joueurs: [], classement: [] };
	assert.equal(decrireVue(vue, { ecran: 'console' }).resume, 'En cours · Solo · Pilotage automatique');
	assert.equal(decrireVue({ ...vue, soiree: { ...vue.soiree, pilotage: 'MANUEL' } }, { ecran: 'console' }).resume,
		'En cours · Solo · Pilotage manuel');
});

test('le Palmarès distingue champ absent, champ nul et liste vide', () => {
	const vue = { soiree: {}, joueurs: [], classement: [] };
	assert.equal(decrireVue(vue).palmares, null);
	assert.equal(decrireVue({ ...vue, palmaresKaraoke: null }).palmares, null);
	assert.deepEqual(decrireVue({ ...vue, palmaresKaraoke: [] }).palmares, []);
});

test('le Palmarès affiche le rang éventuel, le numéro, les Interprètes et le résultat du vote', () => {
	const vue = { soiree: {}, joueurs: [], classement: [], palmaresKaraoke: [
		{ numero: 12, rang: 1, chanson: { titre: 'Les quais' }, interpretes: [{ pseudo: 'Alizé' }, { pseudo: 'Basile' }],
			nombreVotes: 7, moyenneDixiemes: 43 },
		{ numero: 9, rang: null, chanson: { titre: 'Le phare' }, interpretes: [{ pseudo: 'Joueur parti' }],
			nombreVotes: 0, moyenneDixiemes: null },
	] };
	assert.deepEqual(decrireVue(vue).palmares, [
		{ numero: 12, rang: 1, titre: 'Les quais', interpretes: 'Alizé et Basile', nombreInterpretes: 2, moyenne: '4,3', votes: '7 votes',
			texte: '1. n° 12 · Les quais · Alizé et Basile · 4,3 sur 5 (7 votes)' },
		{ numero: 9, rang: null, titre: 'Le phare', interpretes: 'Joueur parti', nombreInterpretes: 1, moyenne: null, votes: 'Aucun vote',
			texte: 'n° 9 · Le phare · Joueur parti · Aucun vote' },
	]);
});

test('les Interprètes s’énumèrent à la française, à un, deux ou trois', () => {
	assert.equal(enumererInterpretes([{ pseudo: 'Alizé' }]), 'Alizé');
	assert.equal(enumererInterpretes([{ pseudo: 'Alizé' }, { pseudo: 'Basile' }]), 'Alizé et Basile');
	assert.equal(enumererInterpretes([{ pseudo: 'Alizé' }, { pseudo: 'Basile' }, { pseudo: 'Chloé' }]), 'Alizé, Basile et Chloé');
});

test('le Palmarès énumère trois Interprètes ou plus à la française', () => {
	const vue = { soiree: {}, joueurs: [], classement: [], palmaresKaraoke: [
		{ numero: 4, rang: 1, chanson: { titre: 'Le trio' }, interpretes: [{ pseudo: 'Alizé' }, { pseudo: 'Basile' }, { pseudo: 'Chloé' }],
			nombreVotes: 2, moyenneDixiemes: 50 },
	] };
	const [ligne] = decrireVue(vue).palmares;
	assert.equal(ligne.interpretes, 'Alizé, Basile et Chloé');
	assert.equal(ligne.texte, '1. n° 4 · Le trio · Alizé, Basile et Chloé · 5,0 sur 5 (2 votes)');
});

test('le Palmarès du Karaoké ou du Freestyle prend la place du Classement de salle et du texte d’attente', () => {
	const classement = [{ rang: 1, nom: 'Lou', points: 10 }];
	const vue = { soiree: { etat: 'EN_COURS' }, modeEnCours: null, mancheActive: null, joueurs: [], classement };
	assert.equal(decrireVue(vue).attente, 'La prochaine Manche s’affichera ici.');
	assert.equal(decrireVue({ ...vue, palmaresKaraoke: [] }).attente, '');
	assert.equal(decrireClassementDeSalle({ ...vue, palmaresKaraoke: [] }), null);
	assert.equal(decrireClassementDeSalle({ ...vue, palmaresKaraoke: null }).titre, 'Classement général · Top 10');
	assert.deepEqual(decrirePalmaresDeSalle({ ...vue, palmaresKaraoke: [] }), []);
	assert.equal(decrirePalmaresDeSalle({ ...vue, palmaresKaraoke: null }), null);
	assert.equal(decrireVue({ ...vue, palmaresFreestyle: [] }).attente, '');
	assert.equal(decrireClassementDeSalle({ ...vue, palmaresFreestyle: [] }), null);
});

test('en fin de Soirée, le Podium final et le Palmarès du Karaoké coexistent sur la salle', () => {
	const classement = [{ rang: 1, nom: 'Lou', points: 10 }];
	const palmaresKaraoke = [{ numero: 2, rang: 1, chanson: { titre: 'Les quais' }, interpretes: [{ pseudo: 'Lou' }],
		nombreVotes: 1, moyenneDixiemes: 50 }];
	const terminee = { soiree: { etat: 'TERMINEE' }, modeEnCours: null, mancheActive: null, joueurs: [], classement };
	assert.equal(decrireVue(terminee).fin, true);
	for (const etat of ['OUVERTE', 'EN_COURS']) {
		assert.equal(decrireVue({ ...terminee, soiree: { etat } }).fin, false);
	}
	assert.equal(decrireVue(terminee).attente, '');
	assert.equal(decrireClassementDeSalle(terminee).titre, 'Podium final');
	assert.equal(decrirePalmaresDeSalle(terminee), null);
	const palmaresFreestyle = [{ numero: 3, rang: 1, instrumentale: { titre: 'Boom bap' },
		interprete: { pseudo: 'Lou' }, nombreVotes: 2, moyenneDixiemes: 45 }];
	const avecPalmares = { ...terminee, palmaresKaraoke, palmaresFreestyle };
	assert.deepEqual(decrireClassementDeSalle(avecPalmares),
		{ titre: 'Podium final', podium: true, marches: [{ rang: 1, concurrents: classement }] });
	assert.deepEqual(decrirePalmaresDeSalle(avecPalmares).map(ligne => ligne.texte),
		['1. n° 2 · Les quais · Lou · 5,0 sur 5 (1 vote)']);
	assert.equal(decrireVue(avecPalmares, { ecran: 'ecran' }).modePalmares, 'karaoke');
	assert.deepEqual(decrireVue(avecPalmares).palmares.map(ligne => ligne.texte),
		['1. n° 2 · Les quais · Lou · 5,0 sur 5 (1 vote)']);
	assert.deepEqual(decrireVue(avecPalmares).palmaresFreestyle.map(ligne => ligne.texte),
		['1. n° 3 · Boom bap · Lou · 4,5 sur 5 (2 votes)']);
});

test('en fin de Soirée, le Podium final passe aussi avant le Palmarès du Freestyle sur la salle (#224)', () => {
	const classement = [{ rang: 1, nom: 'Lou', points: 10 }];
	const palmaresFreestyle = [{ passageId: 'p1', numero: 3, rang: 1, instrumentale: { titre: 'Boom bap' },
		interprete: { pseudo: 'Lou' }, nombreVotes: 2, moyenneDixiemes: 45 }];
	const terminee = { soiree: { etat: 'TERMINEE' }, modeEnCours: null, mancheActive: null, joueurs: [], classement,
		palmaresFreestyle };
	assert.deepEqual(decrireClassementDeSalle(terminee),
		{ titre: 'Podium final', podium: true, marches: [{ rang: 1, concurrents: classement }] });
	assert.equal(decrirePalmaresDeSalle(terminee), null);
	assert.deepEqual(decrireVue(terminee).palmares.map(ligne => ligne.texte),
		['1. n° 3 · Boom bap · Lou · 4,5 sur 5 (2 votes)']);
	const enCours = { ...terminee, soiree: { etat: 'EN_COURS' } };
	assert.equal(decrireClassementDeSalle(enCours), null);
	assert.deepEqual(decrirePalmaresDeSalle(enCours), [
		{ numero: 3, rang: 1, titre: 'Boom bap', interpretes: 'Lou', nombreInterpretes: 1, moyenne: '4,5', votes: '2 votes',
			texte: '1. n° 3 · Boom bap · Lou · 4,5 sur 5 (2 votes)' },
	]);
});

test('la barre de pilotage dit où en est la Soirée, le code et le nombre de Joueurs (#282)', () => {
	const joueurs = [{ id: 'a' }, { id: 'b' }, { id: 'c' }];
	const base = { soiree: { etat: 'OUVERTE', codeAcces: 'K7P2QX' }, joueurs, mancheActive: null, modeEnCours: null };
	assert.deepEqual(decrireBarre(base), { mode: 'Avant le lancement', code: 'K7P2QX', joueurs: '3 Joueurs' });
	assert.deepEqual(decrireBarre({ ...base, soiree: { etat: 'PREPARATION', codeAcces: 'K7P2QX' }, joueurs: [] }),
		{ mode: 'Soirée pas encore ouverte', code: null, joueurs: 'Aucun Joueur' });
	assert.deepEqual(decrireBarre({ ...base, soiree: { etat: 'EN_COURS', codeAcces: 'K7P2QX' }, joueurs: [{ id: 'a' }],
		mancheActive: { ordre: 1, etat: 'EN_COURS' }, modeEnCours: 'KARAOKE' }), { mode: 'Karaoké · Manche 2', code: 'K7P2QX', joueurs: '1 Joueur' });
	assert.equal(decrireBarre({ ...base, soiree: { etat: 'EN_COURS' }, mancheActive: { ordre: 0, etat: 'EN_PAUSE' }, modeEnCours: 'QUIZ' }).mode,
		'Quiz · Manche 1 · En pause');
	assert.equal(decrireBarre({ ...base, soiree: { etat: 'EN_COURS' } }).mode, 'Entre deux Manches');
	assert.deepEqual(decrireBarre({ ...base, soiree: { etat: 'TERMINEE', codeAcces: 'K7P2QX' } }),
		{ mode: 'Soirée terminée', code: null, joueurs: '3 Joueurs' });
});

test('la transition annonce le Mode suivant ou la fin de la Soirée, arrondie à la seconde supérieure', () => {
	const finPrevueLe = '2026-11-25T20:30:15.000Z';
	const fin = Date.parse(finPrevueLe);
	assert.equal(decrireTransition({ transitionManche: null }, fin), null);
	assert.equal(decrireTransition({}, fin), null);
	assert.deepEqual(decrireTransition({ transitionManche: { finPrevueLe, modeSuivant: 'BLIND_TEST' } }, fin - 12_000),
		{ annonce: 'Prochaine Manche : Blind test', restantSecondes: 12, finDeSoiree: false });
	assert.equal(decrireTransition({ transitionManche: { finPrevueLe, modeSuivant: 'QUIZ' } }, fin - 11_001).restantSecondes, 12);
	assert.equal(decrireTransition({ transitionManche: { finPrevueLe, modeSuivant: 'QUIZ' } }, fin - 1).restantSecondes, 1);
	assert.deepEqual(decrireTransition({ transitionManche: { finPrevueLe, modeSuivant: null } }, fin - 3_000),
		{ annonce: 'Fin de la Soirée', restantSecondes: 3, finDeSoiree: true });
	for (const retard of [0, 400, 20_000]) {
		assert.equal(Object.is(decrireTransition({ transitionManche: { finPrevueLe, modeSuivant: null } }, fin + retard)
			.restantSecondes, 0), true, `retard de ${retard} ms`);
	}
});

test('chaque écran a son libellé de transition', () => {
	const versQuiz = { annonce: 'Prochaine Manche : Quiz', restantSecondes: 12, finDeSoiree: false };
	const versFin = { annonce: 'Fin de la Soirée', restantSecondes: 4, finDeSoiree: true };
	assert.deepEqual(libellesTransition('ecran', versQuiz), { annonce: 'Prochaine Manche : Quiz', delai: 'dans 12 s' });
	assert.deepEqual(libellesTransition('console', versQuiz), { annonce: 'Transition : Prochaine Manche : Quiz', delai: 'dans 12 s' });
	assert.deepEqual(libellesTransition('manette', versQuiz), { annonce: 'Prochaine Manche', delai: 'dans 12 s' });
	assert.deepEqual(libellesTransition('manette', versFin), { annonce: 'Fin de la Soirée', delai: 'dans 4 s' });
});

test('pendant la transition, la salle montre le Palmarès, sinon trois lignes du Classement général s’il en a', () => {
	const classement = Array.from({ length: 5 }, (_, i) => ({ rang: i + 1, nom: `Joueur ${i + 1}`, points: 9 - i }));
	const transitionManche = { finPrevueLe: '2026-11-25T20:30:15.000Z', modeSuivant: 'QUIZ' };
	const vue = { soiree: { etat: 'EN_COURS' }, modeEnCours: null, mancheActive: null, joueurs: [], classement, transitionManche };
	assert.deepEqual(decrireClassementDeSalle(vue), { titre: 'Classement général', podium: false,
		lignes: ['1. Joueur 1 · 9 points', '2. Joueur 2 · 8 points', '3. Joueur 3 · 7 points'] });
	assert.equal(decrireClassementDeSalle({ ...vue, classement: [] }), null);
	assert.equal(decrireClassementDeSalle({ ...vue, palmaresKaraoke: [] }), null);
	assert.equal(decrireClassementDeSalle({ ...vue, palmaresFreestyle: [] }), null);
	assert.deepEqual(decrirePalmaresDeSalle({ ...vue, palmaresFreestyle: [] }), []);
	assert.equal(decrireVue(vue).attente, '');
	assert.equal(decrireClassementDeSalle({ ...vue, transitionManche: null }).titre, 'Classement général · Top 10');
});

test('la Console liste en lecture seule les Délégations en cours (#67)', () => {
	const base = { soiree: { titre: 'S', etat: 'EN_COURS', format: 'SOLO', pilotage: 'MANUEL', codeAcces: 'DEMO01' },
		modeEnCours: null, mancheActive: null, joueurs: [], classement: [], dernierBuzz: null };
	assert.deepEqual(decrireVue(base).delegations, []);
	assert.deepEqual(decrireVue({ ...base, delegations: [
		{ joueurId: 'a', pseudo: 'Alizé', pouvoirs: ['FILE_ATTENTE', 'PHOTOS'] },
		{ joueurId: 'b', pseudo: 'Basile', pouvoirs: ['MUSIQUE_ATTENTE'] },
	] }).delegations, ['Alizé · File d’attente, Photos', 'Basile · Musique d’attente']);
});
