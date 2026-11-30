import { creerCoordinationSon } from './coordination-son.mjs';
import { creerLecteurDePassage } from './lecteur-de-passage.mjs';
import { creerMusiqueDAttente } from './musique-attente.mjs';
import { CATALOGUE_VIDE, chargerBibliotheque, fusionnerMorceauxDAttente, morceauxDeLaBibliotheque, partiesDuCredit } from './bibliotheque.mjs';
import { creerUuid } from './uuid.mjs';
import { estFichierAudio } from './modes/karaoke/fichiers.mjs';
import { creerLecteurLocal } from './modes/karaoke/lecteur-local.mjs';

// `dossier` garde les fichiers du Lieu (null sans dossier). `fichiers` est ce que lisent les modules : null tant que la
// fenêtre n'est pas prête, [] quand le son est autorisé avec les seules Chansons de la Bibliothèque de base.
export function creerAudioSalle({ lecteur, sonde, mesureur, coordonner, lecteurId, bibliotheque: catalogue = CATALOGUE_VIDE }) {
	const abonnes = new Set();
	const morceauxIllisibles = new Set();
	let fichiers = null, dossier = null, bibliotheque = [], chansonsLibres = false, morceauxDisponibles = null, morceauEnCours = null;
	let morceauxDuLieu = false, creditDeManche = null;
	let catalogueDeBase;
	let sonDebloque = false, sonRefuse = false, suspendu = false, detruit = false, musiqueAutorisee = false, attenteAutorisee = false;
	let selectionLocale = null;
	let mesures = Promise.resolve(null);
	const etat = () => ({ fichiers, dossier, bibliotheque: catalogueDeBase.entrees.length > 0, sonDebloque, sonRefuse,
		morceauxDisponibles, morceauxDuLieu, morceauEnCours, creditDeManche });
	function lireCatalogue(nouveau) {
		for (const morceau of bibliotheque) morceauxIllisibles.delete(morceau);
		catalogueDeBase = nouveau;
		bibliotheque = morceauxDeLaBibliotheque(nouveau, 'attente');
		chansonsLibres = nouveau.entrees.some(morceau => morceau.type === 'chanson');
		if (chansonsLibres && sonDebloque) fichiers ??= [];
	}
	function notifier() { for (const rappel of abonnes) rappel(etat()); }
	// Seule une fenêtre qui a des morceaux dans Attente candidate : sans eux, elle ferait taire celle qui en a.
	// Le son activé sert aussi au son de Manche, qui se passe de dossier.
	// Une fenêtre qui n'a que la bibliothèque candidate aussi, mais derrière celles qui ont des morceaux du Lieu.
	function actualiserCandidature() {
		coordination?.activer(sonDebloque && !suspendu && morceauxDisponibles === true, morceauxDuLieu);
	}
	function signalerBlocage() {
		if (!sonDebloque) return;
		sonDebloque = false;
		sonRefuse = true;
		actualiserCandidature();
		notifier();
	}
	const musique = creerMusiqueDAttente({ lecteur, surSonBloque: signalerBlocage, surMorceauEcarte(morceau, nombreRestants) {
		morceauxIllisibles.add(morceau);
		actualiserMorceaux({ nombreRestants });
	}, surMorceau(morceau) {
		morceauEnCours = morceau;
		notifier();
	} });
	// Sans dossier ni bibliothèque, la fenêtre ne sait rien de ses morceaux et ne signale rien.
	function actualiserMorceaux({ nombreRestants, conserverMorceau = false } = {}) {
		const lisible = morceau => !morceauxIllisibles.has(morceau);
		const morceaux = fusionnerMorceauxDAttente(bibliotheque.filter(lisible), (dossier ?? []).filter(lisible));
		morceauxDuLieu = morceaux.some(morceau => !morceau.url);
		morceauxDisponibles = dossier !== null || bibliotheque.length > 0 ? morceaux.length > 0 : null;
		// Après un échec, ne recharger la liste que si un homonyme de la bibliothèque y revient.
		if (morceaux.length !== nombreRestants) {
			musique.choisirFichiers(morceaux, { conserverMorceau, conserverErreurs: conserverMorceau || nombreRestants !== undefined });
		}
		if (morceauxDisponibles !== null) coordination?.annoncerMorceaux(morceauxDisponibles);
		actualiserCandidature();
		notifier();
	}
	function actualiserMusique() { musique.autoriserLecture(musiqueAutorisee && attenteAutorisee); }
	function reglerAttente(autorisee) {
		attenteAutorisee = autorisee;
		actualiserMusique();
	}
	let coordination = coordonner?.(reglerAttente);
	const attendreSonDeManche = () => coordination?.attendreSonDeManche() ?? Promise.resolve(false);
	lireCatalogue(catalogue);
	if (bibliotheque.length) actualiserMorceaux();
	return {
		lecteurId,
		lecteur: creerLecteurDePassage({ lecteur, sonde, attendreSonDeManche }),
		etat,
		selection: () => selectionLocale,
		catalogueDeBase: () => catalogueDeBase,
		// Une mesure à la fois : un nouveau chargement libérerait le précédent sans durée.
		mesurerDuree(fichier) {
			const mesure = mesures.then(async () => {
				if (detruit || !mesureur) return null;
				try { return (await mesureur.charger(fichier)).dureeMs ?? null; }
				catch { return null; }
				finally { mesureur.detruire(); }
			});
			mesures = mesure;
			return mesure;
		},
		surChangement(rappel) { abonnes.add(rappel); return () => abonnes.delete(rappel); },
		publierDisponibilite: (...args) => coordination?.publierDisponibilite(...args),
		attendreDisparitionLecteur: (...args) => coordination?.attendreDisparitionLecteur?.(...args) ?? Promise.resolve(false),
		memoriserDesignation: () => coordination?.memoriserDesignation?.(),
		signalerBlocage,
		changerCoordination(creer) {
			if (detruit) return;
			void coordination?.detruire();
			reglerAttente(false);
			coordination = creer?.(reglerAttente);
			if (morceauxDisponibles !== null) coordination?.annoncerMorceaux(morceauxDisponibles);
			actualiserCandidature();
		},
		choisirDossier(selection) {
			selectionLocale = selection;
			morceauxIllisibles.clear();
			dossier = fichiers = selection.filter(estFichierAudio);
			actualiserMorceaux();
		},
		recevoirBibliotheque(nouveau) {
			if (detruit) return;
			lireCatalogue(nouveau);
			actualiserMorceaux({ conserverMorceau: true });
		},
		reglerMusiqueDAttente(autorisee) {
			musiqueAutorisee = autorisee;
			actualiserMusique();
		},
		async activerSon() {
			if (sonDebloque || detruit) return;
			try { await lecteur.debloquer(); }
			catch {
				if (!detruit) {
					sonRefuse = true;
					notifier();
				}
				return;
			}
			if (detruit) return;
			sonDebloque = true;
			sonRefuse = false;
			if (chansonsLibres) fichiers ??= [];
			actualiserCandidature();
			notifier();
		},
		signalerSonDeManche(actif) {
			coordination?.signalerSonDeManche(actif);
			return actif ? attendreSonDeManche() : Promise.resolve(false);
		},
		// Crédit du son de Manche de la Bibliothèque de base : il prend la place de celui de la Musique
		// d'attente dans le pied tant que le module le maintient, et null le lui rend (ADR 0011).
		crediterSonDeManche(credit) {
			const nouveau = credit ? { nature: credit.nature, titre: credit.titre, artiste: credit.artiste, licence: credit.licence } : null;
			if (JSON.stringify(nouveau) === JSON.stringify(creditDeManche)) return;
			creditDeManche = nouveau;
			notifier();
		},
		suspendre(valeur) {
			suspendu = valeur;
			actualiserCandidature();
		},
		detruire() {
			detruit = true;
			musique.detruire();
			lecteur.detruire();
			mesureur?.detruire();
			abonnes.clear();
			return coordination?.detruire();
		},
	};
}

function coordonnerDans(navigateur, id, soireeId, surAttente) {
	if (!navigateur.navigator.locks || !navigateur.BroadcastChannel) {
		// Sans Web Locks (page en http:// hors localhost), la fenêtre se croit seule : elle joue dès qu'elle candidate.
		return { activer: candidate => surAttente(candidate), signalerSonDeManche() {}, attendreSonDeManche: async () => true,
			annoncerMorceaux() {}, publierDisponibilite: (disponibles, signal, publier) => publier(), detruire() {} };
	}
	const canal = `croustyquizz:son:${soireeId.toLowerCase()}`;
	const cleLecteur = `${canal}:lecteur`;
	const memoireLecteur = {
		lire() { try { return navigateur.sessionStorage.getItem(cleLecteur); } catch { return null; } },
		retenir(id) { try { navigateur.sessionStorage.setItem(cleLecteur, id); } catch { /* Stockage indisponible. */ } },
	};
	return creerCoordinationSon({ verrous: navigateur.navigator.locks,
		canal: new navigateur.BroadcastChannel(canal),
		ouverteA: navigateur.performance.timeOrigin, id, soireeId, surAttente, memoireLecteur });
}

function identifiantLecteur(navigateur) {
	const cle = 'croustyquizz:id-lecteur';
	const nouveau = creerUuid(navigateur.crypto);
	try {
		const rechargement = navigateur.performance.getEntriesByType('navigation')[0]?.type === 'reload';
		const id = (rechargement && navigateur.sessionStorage.getItem(cle)) || nouveau;
		navigateur.sessionStorage.setItem(cle, id);
		return id;
	} catch { return nouveau; }
}

export function monterAudioSalle(document, soireeId, {
	bibliotheque = chargerBibliotheque(document.defaultView.fetch?.bind(document.defaultView)),
} = {}) {
	const navigateur = document.defaultView;
	// Un morceau de la Bibliothèque de base se lit par son URL ; seul un fichier du Lieu passe par une URL blob.
	const ressources = {
		document, creerUrl: fichier => fichier.url ?? navigateur.URL.createObjectURL(fichier),
		revoquerUrl: url => { if (url.startsWith('blob:')) navigateur.URL.revokeObjectURL(url); },
	};
	// La lecture en cours reste attachée à ce lecteur lorsque son onglet se recharge.
	const lecteurId = identifiantLecteur(navigateur);
	const pourSoiree = id => surAttente => coordonnerDans(navigateur, lecteurId, id, surAttente);
	const audio = creerAudioSalle({ lecteurId, lecteur: creerLecteurLocal(ressources),
		// Un élément séparé lit seulement les métadonnées pendant l’appel. Seul l’élément audio joue.
		sonde: creerLecteurLocal({ ...ressources, type: 'video' }),
		// Le catalogue du Freestyle mesure ses fichiers sur un élément à part, sans gêner la préparation d’un Passage.
		mesureur: creerLecteurLocal({ ...ressources, type: 'video' }),
		coordonner: soireeId ? pourSoiree(soireeId) : undefined });
	const credit = document.querySelector('[data-credit-salle]');
	let dossierInaccessible = false, incidentManche = null, instrumentalesDeclarees = null, declarationEnEchec = false;
	function afficher({ morceauEnCours, creditDeManche }) {
		if (credit) {
			const affiche = creditDeManche ?? (morceauEnCours?.credit ? { nature: 'Musique', ...morceauEnCours.credit } : null);
			const parties = affiche ? partiesDuCredit(affiche) : [];
			credit.hidden = !affiche;
			if (credit.textContent !== parties.join('')) {
				credit.replaceChildren(...parties.map((texte, i) => {
					const partie = document.createElement('span');
					partie.className = i ? 'salle__credit-licence' : 'salle__credit-titre';
					partie.textContent = texte;
					return partie;
				}));
			}
		}
	}
	audio.surChangement(afficher);
	afficher(audio.etat());
	void Promise.resolve(bibliotheque).then(catalogue => audio.recevoirBibliotheque(catalogue));
	return {
		...audio,
		suivreSoiree(id) {
			if (id === soireeId) return;
			soireeId = id;
			audio.changerCoordination(id ? pourSoiree(id) : undefined);
		},
		etatLecteur() {
			const { sonDebloque, dossier, morceauxDuLieu } = audio.etat();
			return {
				sonAutorise: sonDebloque,
				sourceMusique: dossier === null ? 'BIBLIOTHEQUE_DE_BASE' : 'DOSSIER_DU_LIEU',
				etatDossier: dossierInaccessible ? 'INACCESSIBLE' : dossier !== null && !morceauxDuLieu ? 'ATTENTE_ILLISIBLE' : null,
				incidentManche: declarationEnEchec ? 'DECLARATION_INSTRUMENTALES_EN_ECHEC' : incidentManche,
				instrumentalesDeclarees,
			};
		},
		dossierInaccessible() { dossierInaccessible = true; },
		signalerIncidentManche(incident) { incidentManche = incident; },
		signalerInstrumentales(nombre, echec = false) {
			instrumentalesDeclarees = nombre;
			declarationEnEchec = echec;
		},
	};
}
