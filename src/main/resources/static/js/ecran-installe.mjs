import { appeler } from './api.js';
import { monterAudioSalle } from './audio-salle.mjs';

const ACCES = 'croustyquizz.ecranInstalle';
const BASE = 'BIBLIOTHEQUE_DE_BASE';
const DOSSIER = 'DOSSIER_DU_LIEU';
const INTERVALLE = 5000;

export function creerSuiviEcran({ envoyer, etatLecteur, surSalle, surRefus, surCoupure }) {
	let salle, arrete = false, enCours = false;
	return {
		async actualiser() {
			if (arrete || enCours) return;
			enCours = true;
			try {
				const reponse = await envoyer(etatLecteur());
				if (arrete) return;
				if (reponse.statut === 401) {
					arrete = true;
					surRefus?.();
				} else if (!reponse.ok || typeof reponse.corps?.nomLieu !== 'string') {
					surCoupure?.();
				} else {
					const nouvelle = reponse.corps;
					if (salle?.soireeId !== nouvelle.soireeId || salle?.nomLieu !== nouvelle.nomLieu) {
						await surSalle(nouvelle);
					}
					salle = nouvelle;
				}
			} finally {
				enCours = false;
			}
		},
		arreter() { arrete = true; },
	};
}

export async function lireFichiersDuDossier(dossier) {
	const fichiers = [];
	async function visiter(repertoire, parent) {
		for await (const entree of repertoire.values()) {
			const chemin = `${parent}/${entree.name}`;
			if (entree.kind === 'directory') {
				await visiter(entree, chemin);
			} else {
				const fichier = await entree.getFile();
				Object.defineProperty(fichier, 'webkitRelativePath', { value: chemin });
				fichiers.push(fichier);
			}
		}
	}
	await visiter(dossier, dossier.name);
	return fichiers;
}

async function avecDossier(indexedDB, operation) {
	if (!indexedDB) return null;
	const db = await new Promise((resolve, reject) => {
		const ouverture = indexedDB.open('croustyquizz-ecran', 1);
		ouverture.onupgradeneeded = () => ouverture.result.createObjectStore('installation');
		ouverture.onsuccess = () => resolve(ouverture.result);
		ouverture.onerror = () => reject(ouverture.error);
		ouverture.onblocked = () => reject(new Error('Stockage du dossier indisponible.'));
	});
	try {
		return await new Promise((resolve, reject) => {
			const transaction = db.transaction('installation', 'readwrite');
			const requete = operation(transaction.objectStore('installation'));
			transaction.oncomplete = () => resolve(requete.result ?? null);
			transaction.onabort = () => reject(transaction.error);
		});
	} finally {
		db.close();
	}
}

function memoireLocale(navigateur) {
	return {
		lire() { try { return navigateur.localStorage.getItem(ACCES); } catch { return null; } },
		ecrire(jeton) {
			try {
				navigateur.localStorage.setItem(ACCES, jeton);
				return true;
			} catch { return false; }
		},
		oublier(jeton) {
			try {
				if (this.lire() === jeton) navigateur.localStorage.removeItem(ACCES);
			} catch { /* stockage indisponible */ }
		},
	};
}

async function lireBibliotheque(navigateur, audio, signal) {
	const reponse = await navigateur.fetch('/audio/premieres-lueurs.ogg', { signal });
	if (!reponse.ok) throw new Error('Bibliothèque de base indisponible.');
	const fichier = new navigateur.File([await reponse.blob()], 'Premières lueurs.ogg', { type: 'audio/ogg' });
	audio.choisirBibliotheque([fichier]);
}

export async function monterEcranInstalle(document, monterSoiree) {
	const navigateur = document.defaultView;
	const lire = nom => document.querySelector(`[data-${nom}]`);
	const scene = lire('scene-soiree');
	const accueil = lire('salle-accueil');
	const installation = lire('installation-ecran');
	const aide = lire('installation-statut');
	const terminer = lire('terminer-installation');
	const dossier = lire('dossier-installation');
	const fichiers = lire('fichiers-installation');
	const base = lire('bibliotheque-installation');
	const activer = lire('son-installation');
	const message = lire('salle-message');
	const memoire = memoireLocale(navigateur);
	const fin = new AbortController();
	const { signal } = fin;
	const cleDuLien = () => new URLSearchParams(navigateur.location.hash.slice(1)).get('appairage');
	// Coller un nouveau lien dans l’onglet de la télé peut ne changer que le fragment.
	navigateur.addEventListener('hashchange', () => {
		if (cleDuLien() !== null) navigateur.location.reload();
	});
	const cle = cleDuLien();
	if (cle !== null) navigateur.history.replaceState(null, '', navigateur.location.pathname);

	scene.hidden = true;
	accueil.hidden = false;
	let jeton = cle === null ? memoire.lire() : null;
	if (cle === null && !jeton) {
		message.textContent = 'Installe cet Écran depuis la Console d’animation.';
		return;
	}

	const audio = monterAudioSalle(document, { ecranInstalle: true });
	let sourceMusique = BASE;
	let arreterSoiree, minuteur, suivi, salleEnCours, handleChoisi;
	let sonEnCours = false, dossierEnCours = false;
	let fichiersChoisis;
	const choisirBase = () => {
		sourceMusique = BASE;
		if (!signal.aborted) void lireBibliotheque(navigateur, audio, signal).catch(() => {});
	};

	function afficherAttente(texte) {
		scene.hidden = true;
		accueil.hidden = false;
		message.textContent = texte;
		audio.reglerMusiqueDAttente(false);
	}

	function arreter() {
		fin.abort();
		clearInterval(minuteur);
		suivi?.arreter();
		arreterSoiree?.();
		void audio.detruire();
	}

	navigateur.addEventListener('pagehide', evenement => {
		if (evenement.persisted) audio.suspendre(true);
		else arreter();
	}, { signal });
	navigateur.addEventListener('pageshow', evenement => {
		if (evenement.persisted) {
			audio.suspendre(false);
			void suivi?.actualiser();
		}
	}, { signal });

	function commencerSuivi() {
		installation.hidden = true;
		suivi = creerSuiviEcran({
			envoyer: corps => appeler('PUT', '/api/ecrans-de-salle/suivi', {
				corps, secret: jeton, signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]),
			}),
			etatLecteur: () => ({ sonAutorise: audio.etat().sonDebloque, sourceMusique }),
			async surSalle(salle) {
				lire('nom-lieu-installe').textContent = salle.nomLieu;
				if (arreterSoiree && salleEnCours === salle.soireeId) return;
				arreterSoiree?.();
				arreterSoiree = null;
				salleEnCours = salle.soireeId;
				afficherAttente('La prochaine Soirée commence bientôt');
				if (!salle.soireeId) return;
				arreterSoiree = await monterSoiree({ soireeId: salle.soireeId, installation: {
					audio, jeton, signal,
					surVue() { accueil.hidden = true; scene.hidden = false; },
					surRefus() { void suivi?.actualiser(); },
				} });
				if (signal.aborted) arreterSoiree?.();
			},
			surCoupure() {
				if (accueil.hidden === false && !lire('nom-lieu-installe').textContent) {
					message.textContent = 'On se reconnecte…';
				}
			},
			surRefus() {
				memoire.oublier(jeton);
				lire('nom-lieu-installe').textContent = '';
				afficherAttente('Installe cet Écran depuis la Console d’animation.');
				arreter();
			},
		});
		const actualiser = () => suivi.actualiser().catch(() => afficherAttente('On se reconnecte…'));
		minuteur = setInterval(actualiser, INTERVALLE);
		void actualiser();
	}

	if (cle === null) {
		void audio.activerSon();
		const handle = await avecDossier(navigateur.indexedDB, magasin => magasin.get('dossier')).catch(() => null);
		if (signal.aborted) return;
		try {
			if (!handle || await handle.queryPermission({ mode: 'read' }) !== 'granted') {
				choisirBase();
			} else {
				const selection = await lireFichiersDuDossier(handle);
				if (signal.aborted) return;
				audio.choisirDossier(selection);
				sourceMusique = DOSSIER;
			}
		} catch {
			choisirBase();
		}
		commencerSuivi();
		return;
	}

	installation.hidden = false;
	message.hidden = true;
	const actualiserSon = () => {
		activer.hidden = audio.etat().sonDebloque;
		lire('son-installation-etat').textContent = audio.etat().sonDebloque ? 'Son autorisé' : 'Son bloqué';
	};
	audio.surChangement(actualiserSon);
	void audio.activerSon();

	activer.addEventListener('click', async () => {
		sonEnCours = true;
		activer.disabled = terminer.disabled = true;
		await audio.activerSon();
		sonEnCours = false;
		activer.disabled = false;
		terminer.disabled = dossierEnCours;
	}, { signal });

	function retenirDossier(selection, handle) {
		fichiersChoisis = selection;
		handleChoisi = handle;
		sourceMusique = DOSSIER;
		aide.textContent = handle ? `Dossier choisi : ${handle.name}`
			: 'Dossier choisi pour cette ouverture. Le navigateur ne peut pas le mémoriser.';
		base.hidden = false;
	}

	dossier.addEventListener('click', async () => {
		if (!navigateur.showDirectoryPicker) { fichiers.click(); return; }
		dossierEnCours = dossier.disabled = terminer.disabled = true;
		try {
			const handle = await navigateur.showDirectoryPicker({ mode: 'read' });
			retenirDossier(await lireFichiersDuDossier(handle), handle);
		} catch (erreur) {
			if (erreur.name !== 'AbortError') aide.textContent = 'Impossible de lire le dossier choisi.';
		} finally {
			dossierEnCours = dossier.disabled = false;
			terminer.disabled = sonEnCours;
		}
	}, { signal });

	fichiers.addEventListener('change', () => {
		if (fichiers.files.length) retenirDossier(Array.from(fichiers.files), null);
		fichiers.value = '';
	}, { signal });

	base.addEventListener('click', () => {
		handleChoisi = fichiersChoisis = null;
		sourceMusique = BASE;
		aide.textContent = 'Bibliothèque de base sélectionnée.';
		base.hidden = true;
	}, { signal });

	terminer.addEventListener('click', async () => {
		terminer.disabled = dossier.disabled = base.disabled = activer.disabled = true;
		aide.textContent = 'Installation en cours…';
		const resultat = await appeler('POST', '/api/ecrans-de-salle/appairage', {
			corps: { cle }, signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]),
		});
		if (signal.aborted) return;
		if (!resultat.ok || !resultat.corps?.jeton) {
			aide.textContent = resultat.detail ?? 'Impossible de terminer l’installation. Réessaie.';
			dossier.disabled = base.disabled = activer.disabled = false;
			terminer.disabled = resultat.statut === 404;
			return;
		}
		jeton = resultat.corps.jeton;
		const conserve = memoire.ecrire(jeton);
		await avecDossier(navigateur.indexedDB,
			magasin => handleChoisi ? magasin.put(handleChoisi, 'dossier') : magasin.delete('dossier')).catch(() => null);
		if (signal.aborted) return;
		if (fichiersChoisis) audio.choisirDossier(fichiersChoisis);
		else choisirBase();
		message.hidden = false;
		if (!conserve) {
			lire('installation-avertissement').hidden = false;
		}
		commencerSuivi();
	}, { signal });
}
