import { monterAnnoncePilotage, monterPilotageLibreService } from './pilotage-libre-service.mjs';
import { suivreVue, creerTransport } from './tempsreel.js';
import { creerGestionnaireDeMode } from './modules-de-mode.mjs';
import { creerContexte } from './contexte.mjs';
import { lireAcces } from './identite.mjs';
import { adresseRetourArrivee, controlerJeton, creerAccesManette } from './acces-manette.mjs';
import { afficherClassementDeSalle, decrirePalmaresDeSalle, decrireVue } from './vue-commune.mjs';
import { monterEcranInstalle } from './ecran-installe.mjs';
import { monterEcransDesSalles } from './ecrans-des-salles.mjs';
import { monterAudioSalle } from './audio-salle.mjs';
import { monterMusiqueDAttenteConsole, monterMusiqueDAttenteSalle } from './pilotage-musique-attente.mjs';
import { monterProgramme } from './programme-console.mjs';
import { monterBuzz } from './buzz-manette.mjs';
import { monterContactManette } from './contact-manette.mjs';
import { monterEnregistrements } from './enregistrements.mjs';
import { monterDelegation } from './delegation-manette.mjs';
import { monterPilotage } from './pilotage-console.mjs';
import { monterTalonSalle } from './talon-salle.mjs';
import { appeler, memoire } from './api.js';
import { consulterSession, maintenirSession, renvoyerVersConnexion, ROUTE_SESSION, SOIREES_DU_LIEU } from './compte.mjs';
import { monterInvitationConsole } from './invitation.mjs';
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
	if (ecran === 'ecran') etatConnexion.className = etat === 'synchronisee' ? 'coupure coupure--synchronisee' : 'coupure';
	etatConnexion.textContent = {
		synchronisation: 'Synchronisation…', synchronisee: 'Vue synchronisée',
		coupure: 'Connexion perdue. Reconnexion en cours… La vue affichée peut avoir changé.',
		refusee: 'Connexion refusée.', indisponible: 'Connexion indisponible',
	}[etat];
}
function afficherErreur(message) {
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
function afficherPalmares(palmares, mode) {
	const zone = element('zone-palmares');
	if (!zone) return;
	const liste = element('palmares');
	const vide = element('palmares-vide');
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
	const description = decrireVue(vue);
	for (const nom of ['titre', 'resume', 'manche', 'buzz', 'personnel']) texte(nom, description[nom]);
	lister('joueurs', description.joueurs, 'Aucun Joueur pour le moment.', ecran === 'ecran' ? 4 : Infinity);
	lister('classement', description.classement, 'Aucun point attribué.');
	const modePalmares = vue.palmaresFreestyle != null ? 'freestyle' : 'karaoke';
	texte('titre-palmares', modePalmares === 'freestyle' ? 'Palmarès du Freestyle' : 'Palmarès du Karaoké');
	afficherPalmares(ecran === 'ecran' ? decrirePalmaresDeSalle(vue) : description.palmares, modePalmares);
	const classementVisible = ecran === 'ecran' && afficherClassementDeSalle(element('classement-salle'), vue, origine);
	texte('nombre-joueurs', ecran === 'manette' ? `Joueurs (${vue.joueurs.length})` : description.titreJoueurs);
	lister('delegations', description.delegations, 'Aucune Délégation en cours.');
	texte('nombre-delegations', `Délégations (${description.delegations.length})`);
	texte('attente', classementVisible ? '' : description.attente);
	zoneErreur.hidden = true;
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
		monterInvitationConsole(element('inviter-animateur'), element('dialogue-invitation'));
		const liste = element('ecrans-des-salles');
		liste.hidden = false;
		ecransDesSalles = monterEcransDesSalles(document, { liste, salleCourante: soiree.corps?.salle?.id });
		activerDeconnexion(transport.envoyer, () => arreterTout?.());
		arreterMaintien = maintenirSession();
	}

	// Un jeton que le serveur ne reconnaît plus renvoie à l'arrivée, au lieu de boucler en reconnexion.
	if (accesManette && await controlerJeton(transport.envoyer, acces.soireeId) === 'refuse') {
		stockageManette.oublier(acces.soireeId);
		location.replace(adresseRetourArrivee(accesManette.codeAcces));
		return;
	}
	const zoneTalon = element('talon');
	const talon = zoneTalon ? monterTalonSalle(zoneTalon, { soireeId, chargerQrCode: transport.chargerQrCode }) : null;
	const zoneAudio = element('audio-salle');
	const audioSalle = installation?.audio ?? (zoneAudio
		? monterAudioSalle(zoneAudio, acces.soireeId, { titrePodium: document.getElementById('titre-classement') }) : null);
	let sonLibreServiceDemande = false;
	const { contexte, changerEtat } = creerContexte({ ...acces,
		envoyer: transport.envoyer,
		resynchroniser: () => suivi?.resynchroniser(),
		maintenantServeur: () => suivi?.maintenantServeur() ?? Date.now(),
		surEnvoi(etat, detail) {
			if (installation) return;
			const envoi = element('envoi');
			// Envoi annulé : plus rien n'est en cours, le bandeau disparaît.
			if (etat === null) { envoi.hidden = true; envoi.className = 'envoi'; envoi.textContent = ''; return; }
			envoi.hidden = false;
			envoi.className = `envoi envoi--${etat}`;
			envoi.textContent = detail;
		},
	});
	const catalogueInstrumentales = audioSalle ? monterCatalogueInstrumentales(audioSalle, contexte,
		element('etat-instrumentales'), element('redeclarer-instrumentales')) : null;
	if (audioSalle) Object.assign(contexte, {
		audioSalle, catalogueInstrumentales, ecranInstalle: Boolean(installation),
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
			if (!installation) afficherErreur('Le module de ce Mode de jeu est indisponible. Réessaie la synchronisation.');
		},
	});
	const zonePhotos = element('photos');
	const photos = zonePhotos ? (await import(`./photos/${ecran}.mjs`))
		.monter(zonePhotos, { ...contexte, chargerImage: transport.chargerImage }) : null;
	const programme = ecran === 'console' ? monterProgramme(element('edition-programme'), contexte) : null;
	const zoneDelegation = element('delegation');
	const delegation = zoneDelegation ? monterDelegation(zoneDelegation, { ...contexte, chargerImage: transport.chargerImage },
		{ refuge: element('titre') }) : null;
	const boutonBuzz = element('buzzer');
	const buzz = accesManette && boutonBuzz ? monterBuzz(boutonBuzz, contexte) : null;
	const zoneContact = element('contact');
	const contact = accesManette && zoneContact ? monterContactManette(zoneContact, contexte) : null;
	// Hors module de Karaoké, la coquille garde « Tes Enregistrements » à portée ; aucun envoi ne lui est confié.
	const zoneEnregistrements = element('enregistrements');
	const enregistrements = zoneEnregistrements
		? monterEnregistrements(zoneEnregistrements, { repli: () => element('titre') }) : null;
	const pilotage = ecran === 'console' ? monterPilotage(element('pilotage-soiree'), contexte) : null;
	const panneauLibreService = element('libre-service');
	const libreService = panneauLibreService ? monterPilotageLibreService(panneauLibreService, contexte) : null;
	const zoneAnnonce = element('annonce-pilotage');
	const annonce = zoneAnnonce ? monterAnnoncePilotage(zoneAnnonce) : null;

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
			audioSalle?.masquerChoix(vue.soiree.etat === 'TERMINEE');
			installation?.surVue();
			void talon?.afficher(vue.soiree);
			programme?.afficher(vue);
			photos?.afficher(vue);
			delegation?.afficher(vue);
			buzz?.afficher(vue);
			contact?.afficher(vue);
			pilotage?.afficher(vue);
			libreService?.afficher(vue);
			annonce?.afficher(vue, origine);
			if (zoneAudio && !installation) {
				zoneAudio.hidden = vue.soiree.pilotage === 'LIBRE_SERVICE';
				if (zoneAudio.hidden && !sonLibreServiceDemande) {
					sonLibreServiceDemande = true;
					void audioSalle.activerSon();
				}
			}
			const modeAffiche = gestionnaire.afficher(vue, origine);
			musiqueConsole?.afficher(vue);
			musiqueSalle?.afficher(vue, modeAffiche);
		},
		surEtat(etat) {
			if (etat === 'coupure' && consoleConnectee) void consulterSession();
			changerEtat(etat);
			if (installation) {
				etatConnexion.hidden = etat !== 'coupure';
				etatConnexion.textContent = 'On se reconnecte…';
				return;
			}
			if (etat === 'coupure' && connexionRefusee) return;
			connexionRefusee = false;
			afficherEtatConnexion(etat);
		},
		// Refus du serveur au CONNECT : pas de reconnexion automatique, le motif reste affiché.
		surRefus(motif) {
			if (installation) { installation.surRefus(); return; }
			connexionRefusee = true;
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
		talon?.demonter();
		suivi.arreter(); gestionnaire.demonter(); programme?.demonter(); buzz?.demonter(); photos?.demonter();
		contact?.demonter();
		delegation?.demonter();
		enregistrements?.demonter();
		pilotage?.demonter();
		transition?.demonter();
		libreService?.demonter();
		annonce?.demonter();
		musiqueConsole?.demonter(); musiqueSalle?.demonter();
		catalogueInstrumentales?.demonter();
		if (installation) {
			audioSalle.reglerMusiqueDAttente(false);
		} else {
			void audioSalle?.detruire();
		}
	};
	if (installation) {
		etatConnexion.hidden = true;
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
	afficherEtatConnexion('indisponible');
	afficherErreur(erreur.message);
});
