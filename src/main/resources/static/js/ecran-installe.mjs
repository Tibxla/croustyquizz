import { appeler, memoire } from './api.js';
import { monterAudioSalle } from './audio-salle.mjs';

const ACCES = 'croustyquizz.ecranInstalle';
const CLE_DOSSIER = 'dossier';
const CLE_DOSSIER_PAR_CLE = 'dossier-par-cle';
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

export function creerAnnonceDeReconnexion(annonce) {
	let minuteur;
	return etat => {
		if (etat === 'synchronisee') {
			clearTimeout(minuteur);
			minuteur = undefined;
			annonce.hidden = true;
		} else {
			minuteur ??= setTimeout(() => { annonce.hidden = false; }, 3000);
		}
	};
}

async function relireDossier(navigateur, cle, audio, signal) {
	try {
		const handle = await avecDossier(navigateur.indexedDB, magasin => magasin.get(cle));
		if (!handle || signal.aborted) return;
		if (await handle.queryPermission({ mode: 'read' }) !== 'granted') {
			audio.dossierInaccessible();
			return;
		}
		const selection = await lireFichiersDuDossier(handle);
		if (!signal.aborted) audio.choisirDossier(selection);
	} catch {
		if (!signal.aborted) audio.dossierInaccessible();
	}
}

function monterInstallation(document, audio, terminerInstallation) {
	const navigateur = document.defaultView;
	const installation = document.querySelector('[data-installation-ecran]');
	const lire = nom => installation.querySelector(`[data-${nom}]`);
	const aide = lire('installation-statut');
	const terminer = lire('terminer-installation');
	const dossier = lire('dossier-installation');
	const fichiers = lire('fichiers-installation');
	const retirerDossier = lire('retirer-dossier-installation');
	const activer = lire('son-installation');
	const fin = new AbortController();
	const { signal } = fin;
	let sonEnCours = false, dossierEnCours = false, handleChoisi, fichiersChoisis;

	installation.hidden = false;
	const actualiserSon = () => {
		activer.hidden = audio.etat().sonDebloque;
		lire('son-installation-etat').textContent = audio.etat().sonDebloque ? 'Son autorisé' : 'Son bloqué';
	};
	const retirerSon = audio.surChangement(actualiserSon);
	actualiserSon();

	activer.addEventListener('click', async () => {
		sonEnCours = true;
		activer.disabled = terminer.disabled = true;
		await audio.activerSon();
		sonEnCours = false;
		activer.disabled = false;
		terminer.disabled = dossierEnCours;
		if (activer.hidden && !signal.aborted) terminer.focus();
	}, { signal });

	function retenirDossier(selection, handle) {
		fichiersChoisis = selection;
		handleChoisi = handle;
		aide.textContent = handle ? `Dossier choisi : ${handle.name}, en plus de la Bibliothèque de base.`
			: 'Dossier ajouté pour cette ouverture. Le navigateur ne peut pas le mémoriser.';
		retirerDossier.hidden = false;
	}

	dossier.addEventListener('click', async () => {
		if (!navigateur.showDirectoryPicker) { fichiers.click(); return; }
		dossierEnCours = dossier.disabled = terminer.disabled = true;
		try {
			const handle = await navigateur.showDirectoryPicker({ mode: 'read' });
			const selection = await lireFichiersDuDossier(handle);
			if (!signal.aborted) retenirDossier(selection, handle);
		} catch (erreur) {
			if (!signal.aborted && erreur.name !== 'AbortError') aide.textContent = 'Impossible de lire le dossier choisi.';
		} finally {
			dossierEnCours = dossier.disabled = false;
			terminer.disabled = sonEnCours;
		}
	}, { signal });

	fichiers.addEventListener('change', () => {
		if (fichiers.files.length) retenirDossier(Array.from(fichiers.files), null);
		fichiers.value = '';
	}, { signal });

	retirerDossier.addEventListener('click', () => {
		handleChoisi = fichiersChoisis = null;
		aide.textContent = 'Bibliothèque de base sélectionnée.';
		retirerDossier.hidden = true;
	}, { signal });

	terminer.addEventListener('click', async () => {
		terminer.disabled = dossier.disabled = retirerDossier.disabled = activer.disabled = true;
		aide.textContent = 'Installation en cours…';
		const succes = await terminerInstallation({ handleChoisi, fichiersChoisis, aide, signal });
		if (!succes && !signal.aborted) terminer.disabled = dossier.disabled = retirerDossier.disabled = activer.disabled = false;
	}, { signal });

	return () => {
		fin.abort();
		retirerSon();
		installation.hidden = true;
	};
}

function memoriserDossier(navigateur, cle, handle) {
	return avecDossier(navigateur.indexedDB, magasin => handle ? magasin.put(handle, cle) : magasin.delete(cle))
		.catch(() => null);
}

export function peutInstallerParCle(etat) {
	return etat === 'PREPARATION' || etat === 'OUVERTE';
}

export function routeSuiviParCle(soireeId) {
	return `/api/soirees/${encodeURIComponent(soireeId)}/suivi-ecrans`;
}

export function monterEcranParCle(document, { audio, soireeId, jeton }) {
	const navigateur = document.defaultView;
	const scene = document.querySelector('[data-scene-soiree]');
	const accueil = document.querySelector('[data-salle-accueil]');
	const message = document.querySelector('[data-salle-message]');
	const cle = 'croustyquizz.miseEnRouteParCle';
	const fin = new AbortController();
	let pret = memoire.lire(cle) === soireeId, fermerInstallation, minuteur, enCours = false;

	async function signaler() {
		if (enCours || fin.signal.aborted || jeton?.startsWith('demo:')) return;
		enCours = true;
		try {
			const resultat = await appeler('PUT', routeSuiviParCle(soireeId), {
				secret: jeton, corps: audio.etatLecteur(), signal: AbortSignal.any([fin.signal, AbortSignal.timeout(10000)]),
			});
			if (resultat.statut === 401 || resultat.statut === 404) clearInterval(minuteur);
		} finally {
			enCours = false;
		}
	}

	function afficherScene() {
		fermerInstallation?.();
		fermerInstallation = undefined;
		accueil.hidden = true;
		scene.hidden = false;
	}

	accueil.hidden = false;
	void audio.activerSon();

	return {
		surVue(etat) {
			if (!pret && peutInstallerParCle(etat)) {
				message.hidden = true;
				fermerInstallation ??= monterInstallation(document, audio, async ({ handleChoisi, fichiersChoisis }) => {
					if (fichiersChoisis) audio.choisirDossier(fichiersChoisis);
					pret = true;
					memoire.ecrire(cle, soireeId);
					afficherScene();
					void memoriserDossier(navigateur, CLE_DOSSIER_PAR_CLE, handleChoisi);
					void signaler();
					return true;
				});
			} else {
				if (scene.hidden) void relireDossier(navigateur, CLE_DOSSIER_PAR_CLE, audio, fin.signal);
				pret = true;
				afficherScene();
			}
			if (minuteur === undefined) {
				minuteur = setInterval(signaler, INTERVALLE);
				void signaler();
			}
		},
		surRefus() {
			fermerInstallation?.();
			fermerInstallation = undefined;
			if (scene.hidden) {
				message.hidden = false;
				message.textContent = 'La Soirée est indisponible.';
			}
			clearInterval(minuteur);
		},
		arreter() {
			fin.abort();
			fermerInstallation?.();
			clearInterval(minuteur);
		},
	};
}

export async function monterEcranInstalle(document, monterSoiree) {
	const navigateur = document.defaultView;
	const lire = nom => document.querySelector(`[data-${nom}]`);
	const scene = lire('scene-soiree');
	const accueil = lire('salle-accueil');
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
		message.hidden = false;
		message.textContent = 'Installe cet Écran depuis la Console d’animation.';
		return;
	}

	const audio = monterAudioSalle(document, null);
	let arreterSoiree, minuteur, suivi, salleEnCours, fermerInstallation;

	function afficherAttente(texte) {
		scene.hidden = true;
		accueil.hidden = false;
		message.hidden = false;
		message.textContent = texte;
		audio.reglerMusiqueDAttente(false);
	}

	function arreter() {
		fin.abort();
		fermerInstallation?.();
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
		fermerInstallation?.();
		fermerInstallation = undefined;
		suivi = creerSuiviEcran({
			envoyer: corps => appeler('PUT', '/api/ecrans-de-salle/suivi', {
				corps, secret: jeton, signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]),
			}),
			etatLecteur: audio.etatLecteur,
			async surSalle(salle) {
				lire('nom-lieu-installe').textContent = salle.nomLieu;
				if (arreterSoiree && salleEnCours === salle.soireeId) return;
				arreterSoiree?.();
				arreterSoiree = null;
				salleEnCours = salle.soireeId;
				afficherAttente('La prochaine Soirée commence bientôt');
				audio.suivreSoiree(salle.soireeId);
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

	void audio.activerSon();
	if (cle === null) {
		await relireDossier(navigateur, CLE_DOSSIER, audio, signal);
		if (!signal.aborted) commencerSuivi();
		return;
	}

	message.hidden = true;
	fermerInstallation = monterInstallation(document, audio, async ({ handleChoisi, fichiersChoisis, aide, signal: installation }) => {
		const resultat = await appeler('POST', '/api/ecrans-de-salle/appairage', {
			corps: { cle }, signal: AbortSignal.any([installation, AbortSignal.timeout(10000)]),
		});
		if (installation.aborted) return false;
		if (!resultat.ok || !resultat.corps?.jeton) {
			aide.textContent = resultat.detail ?? 'Impossible de terminer l’installation. Réessaie.';
			return false;
		}
		jeton = resultat.corps.jeton;
		const conserve = memoire.ecrire(jeton);
		if (fichiersChoisis) audio.choisirDossier(fichiersChoisis);
		await memoriserDossier(navigateur, CLE_DOSSIER, handleChoisi);
		if (installation.aborted) return false;
		lire('installation-avertissement').hidden = conserve;
		commencerSuivi();
		return true;
	});
}
