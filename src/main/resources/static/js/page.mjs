import { monterAnnoncePilotage, monterPilotageLibreService } from './pilotage-libre-service.mjs';
import { suivreVue, creerTransport } from './tempsreel.js';
import { creerGestionnaireDeMode } from './modules-de-mode.mjs';
import { creerContexte } from './contexte.mjs';
import { lireAcces } from './identite.mjs';
import { adresseRetourArrivee, controlerJeton, creerAccesManette } from './acces-manette.mjs';
import { afficherExclusion } from './exclusion-manette.mjs';
import { afficherClassementDeSalle, decrireBarre, joueursAvecEquipe, decrireConnexion, decrireVue } from './vue-commune.mjs';
import { monterMenu } from './menu.mjs';
import { creerAnnonceBuzz, creerArrivees, estAccueil, placesArrivees } from './salle-accueil.mjs';
import { creerAnnonceDeReconnexion, monterEcranInstalle, monterEcranParCle } from './ecran-installe.mjs';
import { monterEcransDesSalles } from './ecrans-des-salles.mjs';
import { monterAudioSalle } from './audio-salle.mjs';
import { monterMusiqueDAttenteConsole, monterMusiqueDAttenteSalle } from './pilotage-musique-attente.mjs';
import { monterProgramme } from './programme-console.mjs';
import { monterBuzz } from './buzz-manette.mjs';
import { monterContactManette } from './contact-manette.mjs';
import { monterEquipeManette } from './equipe-manette.mjs';
import { monterEnregistrements } from './enregistrements.mjs';
import { monterDelegation } from './delegation-manette.mjs';
import { monterPilotage } from './pilotage-console.mjs';
import { monterJoueursConsole } from './joueurs-console.mjs';
import { monterSignalementsConsole } from './signalements-console.mjs';
import { monterSignalementManette, monterAvertissementManette } from './signalement-manette.mjs';
import { monterEquipesConsole } from './equipes-console.mjs';
import { monterTalonSalle } from './talon-salle.mjs';
import { appeler, memoire } from './api.js';
import { consulterSession, maintenirSession, renvoyerVersConnexion, ROUTE_SESSION, SOIREES_DU_LIEU } from './compte.mjs';
import { monterInvitationConsole } from './invitation.mjs';
import { monterAvertissementDeFin, monterHeureDeFinConsole } from './heure-de-fin.mjs';
import { monterCatalogueInstrumentales } from './modes/freestyle/catalogue-salle.mjs';
import { afficherPalmaresDeSalle } from './palmares.mjs';
import { monterTransition } from './transition.mjs';

const ecran = document.body.dataset.ecran;
const element = nom => document.querySelector(`[data-${nom}]`);
const texte = (nom, valeur) => { const cible = element(nom); if (cible) cible.textContent = valeur; };
const etatConnexion = element('connexion');
const zoneErreur = element('erreur');
const zones = { principale: element('principale'), ...(element('laterale') ? { laterale: element('laterale') } : {}) };
const boutonReprise = element('reprise');

function afficherEtatConnexion(etat) {
	const { texte: libelle, coupure } = decrireConnexion(etat);
	etatConnexion.textContent = libelle;
	etatConnexion.className = coupure ? 'coupure' : `connexion connexion--${etat}`;
}
function afficherErreur(message) {
	if (!zoneErreur) return;
	zoneErreur.hidden = false;
	zoneErreur.textContent = message;
}
function lister(nom, valeurs, vide, maximum = Infinity) {
	const cible = element(nom);
	if (!cible) return;
	const lignes = valeurs.length ? valeurs.slice(0, maximum) : [vide];
	if (valeurs.length > maximum) lignes.push(`et ${valeurs.length - maximum} autres`);
	cible.replaceChildren(...lignes.map(valeur => {
		const li = document.createElement('li');
		li.textContent = valeur;
		return li;
	}));
}
function afficherPalmares(zone, palmares, mode) {
	if (!zone) return;
	const liste = zone.querySelector('[data-palmares]');
	const vide = zone.querySelector('[data-palmares-vide]');
	if (ecran === 'ecran') {
		zone.dataset.mode = mode;
		afficherPalmaresDeSalle(document, { zone, liste, suite: element('palmares-suite'), vide }, palmares, mode);
		return;
	}
	zone.hidden = palmares === null;
	vide.hidden = palmares?.length !== 0;
	liste.replaceChildren(...(palmares ?? []).map(ligne => {
		const li = document.createElement('li');
		li.textContent = ligne.texte;
		return li;
	}));
}
function afficherCommun(vue, origine) {
	const description = decrireVue(vue, { ecran });
	for (const nom of ['titre', 'resume', 'manche', 'buzz', 'personnel', 'pseudo']) texte(nom, description[nom]);
	// Une ligne vide ne prend pas de place : le Buzz, le résumé ou le rang ne parlent que s'ils ont quelque chose à dire.
	for (const nom of ['resume', 'buzz', 'personnel']) { const cible = element(nom); if (cible) cible.hidden = !description[nom]; }
	// La Console a sa propre liste, avec l'Exclusion (#11).
	if (ecran !== 'console') lister('joueurs', description.joueurs, 'Aucun Joueur pour le moment.', ecran === 'ecran' ? 4 : Infinity);
	lister('classement', description.classement, 'Aucun point attribué.');
	const { fin, modePalmares, palmares, palmaresFreestyle } = description;
	texte('titre-palmares', modePalmares === 'freestyle' ? 'Palmarès du Freestyle' : 'Palmarès du Karaoké');
	afficherPalmares(element('zone-palmares'), palmares, modePalmares);
	if (ecran === 'console') afficherPalmares(element('zone-palmares-freestyle'), palmaresFreestyle, 'freestyle');
	if (ecran === 'ecran') {
		document.body.classList.toggle('salle--fin', fin);
		element('titre-fin').hidden = !fin;
	}
	const classementVisible = ecran === 'ecran' && afficherClassementDeSalle(element('classement-salle'), vue, origine);
	texte('titre-pied', vue.soiree.titre);
	texte('nombre-joueurs', description.titreJoueurs);
	if (element('barre-mode')) {
		// La barre de la Console dit d'un coup d'œil l'étape, le code d'accès et le nombre de Joueurs (#282).
		const barre = decrireBarre(vue);
		texte('barre-mode', barre.mode);
		texte('barre-code-valeur', barre.code ?? '');
		element('barre-code').hidden = !barre.code;
		texte('barre-joueurs', barre.joueurs);
	}
	lister('delegations', description.delegations, 'Aucune Délégation en cours.');
	texte('nombre-delegations', `Délégations (${description.delegations.length})`);
	texte('attente', classementVisible ? '' : description.attente);
	if (zoneErreur) zoneErreur.hidden = true;
}

function activerDeconnexion(envoyer, arreter) {
	const bouton = element('deconnexion');
	bouton.hidden = false;
	bouton.addEventListener('click', async () => {
		bouton.disabled = true;
		const erreur = 'Impossible de confirmer la déconnexion. Réessaie.';
		try {
			const { statut, corps } = await envoyer('DELETE', ROUTE_SESSION);
			if (statut === 204 || statut === 401) {
				arreter();
				renvoyerVersConnexion();
			} else {
				afficherErreur(corps?.detail ?? erreur);
			}
		} catch {
			afficherErreur(erreur);
		} finally {
			bouton.disabled = false;
		}
	});
}
async function monterSoiree({ soireeId, installation }) {
	const stockageManette = ecran === 'manette' ? creerAccesManette() : null;
	const accesManette = stockageManette?.lire(soireeId);
	const cleEnMemoire = ecran === 'ecran' && memoire.lire('croustyquizz.soireeEcran') === soireeId
		? memoire.lire('croustyquizz.cleEcran') : null;
	const memorise = memoire.lire('croustyquizz.jeton');
	// La Console n'emploie le jeton de démonstration que pour sa Soirée ; sinon, la session Animateur.
	let demoConsole = ecran === 'console' && memorise?.startsWith('demo:ANIMATEUR:') && memorise.split(':')[2] === soireeId;
	if (demoConsole) {
		const capture = await appeler('GET', `/api/soirees/${encodeURIComponent(soireeId)}/etat/console`, { secret: memorise });
		if (capture.statut === 401) {
			memoire.oublier('croustyquizz.jeton');
			demoConsole = false;
		}
	}
	const jetonEnMemoire = installation?.jeton ?? accesManette?.jeton ?? cleEnMemoire ?? (ecran === 'console' && !demoConsole ? null : memorise);
	const consoleConnectee = ecran === 'console' && !jetonEnMemoire;
	let identite;
	let suivi;
	let arreterTout;
	let arreterMaintien, ecransDesSalles;
	if (consoleConnectee) {
		const session = await consulterSession();
		if (session.statut === 401) return;
		if (!session.ok || !session.corps?.id) throw new Error(session.detail ?? 'Impossible de vérifier ta session. Recharge la Console.');
		identite = session.corps;
		if (soireeId === null) {
			location.replace(SOIREES_DU_LIEU);
			return;
		}
	}
	const recherche = installation ? new URLSearchParams({ soiree: soireeId }) : location.search;
	const { cleEcran, ...acces } = lireAcces(ecran, recherche, jetonEnMemoire, accesManette?.joueurId, installation ? '' : location.hash);
	const jeton = cleEcran ?? jetonEnMemoire;
	const transport = creerTransport({ jeton, sessionAnimateur: consoleConnectee });
	if (cleEcran !== null) {
		memoire.ecrire('croustyquizz.cleEcran', cleEcran);
		memoire.ecrire('croustyquizz.soireeEcran', soireeId);
		history.replaceState(null, '', location.pathname + location.search);
	}
	if (consoleConnectee) {
		acces.acteur.identifiant = identite.id;
		const soiree = await appeler('GET', `/api/soirees/${acces.soireeId}`);
		if (soiree.statut === 401) {
			renvoyerVersConnexion();
			return;
		}
		if (!soiree.ok) throw new Error(soiree.detail ?? 'Impossible d’ouvrir la Soirée. Recharge la Console.');
		monterInvitationConsole(element('inviter-animateur'), element('dialogue-invitation'),
			{ retourFocus: element('menu-bouton') });
		const liste = element('ecrans-des-salles');
		const ouvrirEtats = element('ouvrir-etats-ecrans');
		liste.hidden = false;
		ouvrirEtats.hidden = false;
		ouvrirEtats.addEventListener('click', () => { liste.open = true; });
		ecransDesSalles = monterEcransDesSalles(document, {
			liste, salleCourante: soiree.corps?.salle?.id, soireeId, alerteSon: element('barre-son-ecran'),
		});
		activerDeconnexion(transport.envoyer, () => arreterTout?.());
		arreterMaintien = maintenirSession();
	}

	// Un jeton que le serveur ne reconnaît plus renvoie à l'arrivée, au lieu de boucler en reconnexion.
	const controleJeton = accesManette ? await controlerJeton(transport.envoyer, acces.soireeId) : null;
	if (controleJeton === 'refuse') {
		stockageManette.oublier(acces.soireeId);
		location.replace(adresseRetourArrivee(accesManette.codeAcces));
		return;
	}
	// Un Joueur exclu ne revient pas (#11) : son jeton reste gardé, sans reprise ni reconnexion.
	const exclure = () => {
		stockageManette.oublierReprise(acces.soireeId);
		arreterTout?.();
		afficherExclusion(document.querySelector('main'));
	};
	if (controleJeton === 'exclu') {
		exclure();
		return;
	}
	const zoneTalon = element('talon');
	// Salle : hors Manche, le talon passe au centre avec les arrivées ; en Manche, il revient en bas de colonne (#281).
	const accueil = element('accueil');
	const listeArrivees = element('arrivees');
	const arrivees = listeArrivees ? creerArrivees(listeArrivees) : null;
	// Les arrivées ne montrent que des rangées complètes : leur nombre suit la hauteur de l'écran (#281, M9).
	function afficherArrivees(joueurs, origine) {
		const liste = listeArrivees, colonne = liste.parentNode;
		if (accueil.hidden) { arrivees.afficher(joueurs, origine); return; }
		const sonde = document.createElement('li');
		sonde.className = 'arrivee';
		sonde.textContent = 'M';
		liste.append(sonde);
		const styleListe = getComputedStyle(liste), styleColonne = getComputedStyle(colonne);
		const titre = element('arrivees-titre');
		const maximum = placesArrivees({ total: joueurs.length, hauteurRangee: sonde.offsetHeight,
			ecart: parseFloat(styleListe.rowGap) || 0, colonnes: styleListe.gridTemplateColumns.split(' ').length,
			hauteurListe: colonne.clientHeight - titre.offsetHeight - (parseFloat(styleColonne.rowGap) || 0) });
		sonde.remove();
		arrivees.afficher(joueurs, origine, { maximum });
	}
	const annonceBuzz = element('annonce-buzz') ? creerAnnonceBuzz(element('annonce-buzz')) : null;
	const colonneTalon = zoneTalon?.parentNode;
	function afficherScene(vue, origine) {
		if (!accueil) return;
		const enAccueil = estAccueil(vue, { photo: element('photos')?.hidden === false });
		document.body.classList.toggle('salle--accueil', enAccueil);
		document.body.classList.toggle('salle--manche', Boolean(vue.modeEnCours));
		accueil.hidden = !enAccueil;
		const place = enAccueil ? element('accueil-talon') : colonneTalon;
		if (zoneTalon.parentNode !== place) place.append(zoneTalon);
		element('arrivees-vide').hidden = vue.joueurs.length > 0;
		texte('arrivees-titre', vue.joueurs.length ? `Déjà là · ${vue.joueurs.length}` : 'Déjà là');
		afficherArrivees(joueursAvecEquipe(vue), origine);
		if (enAccueil) texte('attente', '');
		annonceBuzz.afficher(vue, origine);
	}
	const talon = zoneTalon ? monterTalonSalle(zoneTalon, { soireeId, chargerQrCode: transport.chargerQrCode }) : null;
	const audioSalle = installation?.audio ?? (ecran === 'ecran' ? monterAudioSalle(document, acces.soireeId) : null);
	const salleParCle = audioSalle && !installation ? monterEcranParCle(document, { audio: audioSalle, soireeId, jeton }) : null;
	const annoncerReconnexion = audioSalle ? creerAnnonceDeReconnexion(etatConnexion) : null;
	const { contexte, changerEtat } = creerContexte({ ...acces,
		envoyer: transport.envoyer,
		resynchroniser: () => suivi?.resynchroniser(),
		maintenantServeur: () => suivi?.maintenantServeur() ?? Date.now(),
		surEnvoi(etat, detail) {
			if (audioSalle) return;
			const envoi = element('envoi');
			// Envoi annulé : plus rien n'est en cours, le bandeau disparaît.
			if (etat === null) { envoi.hidden = true; envoi.className = 'envoi'; envoi.textContent = ''; return; }
			envoi.hidden = false;
			envoi.className = `envoi envoi--${etat}`;
			envoi.textContent = detail;
		},
	});
	const catalogueInstrumentales = audioSalle ? monterCatalogueInstrumentales(audioSalle, contexte) : null;
	if (audioSalle) Object.assign(contexte, {
		audioSalle, catalogueInstrumentales,
		signalerSonDeManche: audioSalle.signalerSonDeManche,
		crediterSonDeManche: audioSalle.crediterSonDeManche,
	});
	const boutonMusique = element('musique-attente');
	const musiqueConsole = boutonMusique
		? monterMusiqueDAttenteConsole(boutonMusique, element('musique-attente-statut'), contexte) : null;
	const musiqueSalle = audioSalle ? monterMusiqueDAttenteSalle(audioSalle, contexte) : null;
	// Alias de recette explicite : le serveur continue à publier son vrai mode et son bloc.
	const factice = jeton?.startsWith('demo:') && new URLSearchParams(location.search).get('factice') === '1';
	const gestionnaire = creerGestionnaireDeMode({ ecran, zones, contexte,
		...(factice ? { charger: () => import(`./modes/factice/${ecran}.mjs`) } : {}),
		surErreur: () => {
			if (!audioSalle) afficherErreur('Le module de ce Mode de jeu est indisponible. Réessaie la synchronisation.');
		},
	});
	const zonePhotos = element('photos');
	const photos = zonePhotos ? (await import(`./photos/${ecran}.mjs`))
		.monter(zonePhotos, { ...contexte, chargerImage: transport.chargerImage }) : null;
	let derniereVue;
	// La place des arrivées change avec la fenêtre et avec les messages ou les crédits du pied de salle.
	const suivrePlaceArrivees = listeArrivees ? new ResizeObserver(() => {
		if (derniereVue && !accueil.hidden) afficherArrivees(joueursAvecEquipe(derniereVue), null);
	}) : null;
	suivrePlaceArrivees?.observe(listeArrivees.parentNode);
	// Une photo de la salle s'affiche une fois décodée, après la vue : l'accueil se réévalue à ce moment-là.
	const suivrePhoto = accueil && zonePhotos
		? new MutationObserver(() => { if (derniereVue) afficherScene(derniereVue, null); }) : null;
	suivrePhoto?.observe(zonePhotos, { attributes: true, attributeFilter: ['hidden'] });
	const programme = ecran === 'console' ? monterProgramme(element('edition-programme'), contexte) : null;
	const zoneDelegation = element('delegation');
	const delegation = zoneDelegation ? monterDelegation(zoneDelegation, { ...contexte, chargerImage: transport.chargerImage },
		{ refuge: element('menu-bouton') }) : null;
	const boutonBuzz = element('buzzer');
	const buzz = accesManette && boutonBuzz ? monterBuzz(boutonBuzz, contexte) : null;
	const zoneContact = element('contact');
	const contact = accesManette && zoneContact ? monterContactManette(zoneContact, contexte) : null;
	// Format Équipe : le Joueur choisit son Équipe sur sa Manette (#342).
	const zoneEquipe = element('equipe');
	const equipe = accesManette && zoneEquipe ? monterEquipeManette(zoneEquipe, contexte) : null;
	// Délégation EQUIPES (#343) : le même panneau que la Console, sans le réglage réservé à l'Animateur.
	const zoneGestionEquipes = element('gestion-equipes');
	const gestionEquipes = accesManette && zoneGestionEquipes
		? monterEquipesConsole(zoneGestionEquipes, element('dialogue-suppression-equipe'), contexte,
			{ visible: vue => Boolean(vue.delegation?.pouvoirs?.includes('EQUIPES')) }) : null;
	// Hors module de Karaoké, la coquille garde « Tes Enregistrements » à portée ; aucun envoi ne lui est confié.
	const zoneEnregistrements = element('enregistrements');
	const enregistrements = zoneEnregistrements
		? monterEnregistrements(zoneEnregistrements, { repli: () => element('menu-bouton') ?? element('titre') }) : null;
	const pilotage = ecran === 'console' ? monterPilotage(element('pilotage-soiree'), contexte, { raison: element('raison-lancer') }) : null;
	// Format Équipe : réglage de création et gestion des Équipes depuis la Console (#343).
	const equipesConsole = ecran === 'console'
		? monterEquipesConsole(element('equipes-console'), element('dialogue-suppression-equipe'), contexte) : null;
	const joueursConsole = ecran === 'console'
		? monterJoueursConsole(element('joueurs'), element('dialogue-exclusion'), contexte,
			{ repli: element('nombre-joueurs') }) : null;
	const signalementsConsole = ecran === 'console'
		? monterSignalementsConsole(element('signalements-console'), joueursConsole.demanderExclusion, contexte) : null;
	const signalementManette = accesManette && element('signaler-manette')
		? monterSignalementManette(element('signaler-manette'), contexte) : null;
	const avertissementManette = accesManette && element('avertissement-pseudo')
		? monterAvertissementManette(element('avertissement-pseudo'), contexte) : null;
	const menu = element('menu-bouton') ? monterMenu(element('menu-bouton'), element('menu')) : null;
	const panneauLibreService = element('libre-service');
	const libreService = panneauLibreService ? monterPilotageLibreService(panneauLibreService, contexte) : null;
	const zoneAnnonce = element('annonce-pilotage');
	const annonce = zoneAnnonce ? monterAnnoncePilotage(zoneAnnonce) : null;
	const zoneAvertissement = element('avertissement-fin');
	const avertissementFin = zoneAvertissement ? monterAvertissementDeFin(zoneAvertissement, contexte.maintenantServeur) : null;
	const heureDeFin = consoleConnectee ? monterHeureDeFinConsole(element('heure-de-fin'), contexte) : null;

	const zoneTransition = element('zone-transition');
	const transition = zoneTransition
		? monterTransition(zoneTransition, { ecran, maintenantServeur: contexte.maintenantServeur }) : null;
	let connexionRefusee = false;
	boutonReprise?.addEventListener('click', () => suivi?.resynchroniser({ explicite: true }));
	if (boutonReprise) boutonReprise.disabled = false;
	suivi = suivreVue({ ...acces,
		surVue(vue, origine) {
			afficherCommun(vue, origine);
			transition?.afficher(vue);
			installation?.surVue();
			salleParCle?.surVue(vue.soiree.etat);
			void talon?.afficher(vue.soiree);
			programme?.afficher(vue);
			photos?.afficher(vue);
			delegation?.afficher(vue);
			buzz?.afficher(vue);
			boutonBuzz?.classList.toggle('bouton--action', !vue.libreService);
			contact?.afficher(vue);
			equipe?.afficher(vue);
			gestionEquipes?.afficher(vue);
			pilotage?.afficher(vue);
			libreService?.afficher(vue);
			annonce?.afficher(vue, origine);
			avertissementFin?.afficher(vue);
			heureDeFin?.afficher(vue);
			joueursConsole?.afficher(vue);
			signalementsConsole?.afficher(vue);
			signalementManette?.afficher(vue);
			avertissementManette?.afficher(vue);
			equipesConsole?.afficher(vue);
			const modeAffiche = gestionnaire.afficher(vue, origine);
			musiqueConsole?.afficher(vue);
			musiqueSalle?.afficher(vue, modeAffiche);
			derniereVue = vue;
			afficherScene(vue, origine);
		},
		surEtat(etat) {
			if (etat === 'coupure' && consoleConnectee) void consulterSession();
			changerEtat(etat);
			if (annoncerReconnexion) {
				if (!connexionRefusee) annoncerReconnexion(etat);
				return;
			}
			if (etat === 'coupure' && connexionRefusee) return;
			connexionRefusee = false;
			afficherEtatConnexion(etat);
		},
		// Refus du serveur au CONNECT : pas de reconnexion automatique, le motif reste affiché.
		surRefus(motif, code) {
			if (stockageManette && code === 'JOUEUR_EXCLU') { exclure(); return; }
			connexionRefusee = true;
			if (annoncerReconnexion) {
				annoncerReconnexion('synchronisee');
				installation?.surRefus();
				salleParCle?.surRefus();
				return;
			}
			afficherEtatConnexion('refusee');
			afficherErreur(motif);
		},
	}, { transport });
	let arrete = false;
	// Appelé au départ de la page comme à la déconnexion de l'Animateur, une seule fois.
	arreterTout = () => {
		if (arrete) return;
		arrete = true;
		arreterMaintien?.();
		ecransDesSalles?.demonter();
		salleParCle?.arreter();
		talon?.demonter(); annonceBuzz?.demonter();
		suivrePlaceArrivees?.disconnect();
		suivrePhoto?.disconnect();
		if (colonneTalon && zoneTalon.parentNode !== colonneTalon) colonneTalon.append(zoneTalon);
		suivi.arreter(); gestionnaire.demonter(); programme?.demonter(); buzz?.demonter(); photos?.demonter();
		contact?.demonter();
		equipe?.demonter();
		gestionEquipes?.demonter();
		delegation?.demonter();
		enregistrements?.demonter();
		pilotage?.demonter(); joueursConsole?.demonter(); signalementsConsole?.demonter();
		signalementManette?.demonter(); avertissementManette?.demonter(); equipesConsole?.demonter(); menu?.demonter();
		transition?.demonter();
		libreService?.demonter();
		annonce?.demonter();
		avertissementFin?.demonter();
		heureDeFin?.demonter();
		musiqueConsole?.demonter(); musiqueSalle?.demonter();
		annoncerReconnexion?.('synchronisee');
		catalogueInstrumentales?.demonter();
		if (installation) {
			audioSalle.reglerMusiqueDAttente(false);
		} else {
			void audioSalle?.detruire();
		}
	};
	if (installation) {
		if (installation.signal.aborted) arreterTout();
		return arreterTout;
	}
	addEventListener('pagehide', evenement => {
		if (evenement.persisted) { audioSalle?.suspendre(true); return; }
		arreterTout();
	});
	addEventListener('pageshow', evenement => {
		if (evenement.persisted && audioSalle) {
			suivi.resynchroniser();
			audioSalle.suspendre(false);
		}
	});
}

const soireeId = new URLSearchParams(location.search).get('soiree');
const demarrage = ecran === 'ecran' && soireeId === null
	? monterEcranInstalle(document, monterSoiree)
	: monterSoiree({ soireeId });
demarrage.catch(erreur => {
	if (ecran === 'ecran') {
		element('salle-accueil').hidden = false;
		element('salle-message').hidden = false;
		texte('salle-message', 'La Soirée est indisponible.');
		return;
	}
	afficherEtatConnexion('indisponible');
	afficherErreur(erreur.message);
});
