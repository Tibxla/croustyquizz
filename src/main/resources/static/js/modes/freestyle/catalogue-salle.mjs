import { creerUuid } from '../../uuid.mjs';
import { fusionnerInstrumentales, lireInstrumentales, lireInstrumentalesDeBase } from './instrumentales.mjs';

/** Déclare les fiches que cette fenêtre peut lire et la désigne comme lectrice du Freestyle (ADR 0010). */
export function monterCatalogueInstrumentales(audio, contexte) {
	const abonnes = new Set();
	const route = `/api/soirees/${encodeURIComponent(contexte.soireeId)}/freestyle/instrumentales`;
	let selection, bibliotheque, catalogue, synchronisee, annulation, generation = 0, envoi;

	async function declarer() {
		if (!synchronisee || annulation || !envoi) return;
		const courant = envoi;
		const controle = annulation = new AbortController();
		try {
			while (synchronisee && !controle.signal.aborted) {
				courant.tentatives++;
				let statut;
				try {
					({ statut } = await contexte.envoyer('PUT', route,
						{ lecteurId: audio.lecteurId, instrumentales: courant.fiches },
						{ entetes: { 'Idempotency-Key': courant.cle }, signal: controle.signal, annoncer: false }));
				} catch {
					// Une confirmation inconnue se retente avec le même contenu et la même clé.
				}
				if (controle.signal.aborted) return;
				if (statut === 200) {
					envoi = undefined;
					audio.signalerInstrumentales(courant.fiches.length, courant.dossierIllisible);
					return;
				}
				if (statut < 500 || courant.tentatives === 3) {
					envoi = undefined;
					audio.signalerInstrumentales(null, true);
					return;
				}
			}
		} finally {
			if (annulation === controle) annulation = undefined;
		}
	}

	async function detecter() {
		const nouvelle = audio.selection();
		const nouveauCatalogue = audio.catalogueDeBase();
		if (!nouvelle && !audio.etat().sonDebloque) return;
		if (nouvelle === selection && nouveauCatalogue === bibliotheque) return;
		selection = nouvelle;
		bibliotheque = nouveauCatalogue;
		const lecture = ++generation;
		annulation?.abort();
		annulation = envoi = catalogue = undefined;
		audio.signalerInstrumentales(null);
		try {
			const base = await lireInstrumentalesDeBase(nouveauCatalogue);
			let dossierIllisible = false;
			const lieu = nouvelle ? await lireInstrumentales(nouvelle, { mesurer: audio.mesurerDuree }).catch(() => {
				dossierIllisible = true;
				return [];
			}) : [];
			if (lecture !== generation) return;
			if (!base.length && (!nouvelle || dossierIllisible)) {
				if (dossierIllisible) audio.signalerInstrumentales(null, true);
				return;
			}
			const fiches = fusionnerInstrumentales(base, lieu).map(({ fiche }) => fiche);
			// Un Passage déjà inscrit sur un titre de base garde son fichier même si le dossier propose un homonyme.
			catalogue = new Map([...base, ...lieu].map(({ fiche, fichier }) => [fiche.instrumentaleId, fichier]));
			envoi = { cle: creerUuid(), fiches, dossierIllisible, tentatives: 0 };
			for (const rappel of abonnes) rappel();
			void declarer();
		} catch {
			if (lecture === generation) audio.signalerInstrumentales(null, true);
		}
	}

	const quitterAudio = audio.surChangement(detecter);
	const quitterConnexion = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		void declarer();
	});
	void detecter();
	return {
		fichier: id => catalogue?.get(id),
		surChangement(rappel) { abonnes.add(rappel); return () => abonnes.delete(rappel); },
		demonter() {
			generation++;
			annulation?.abort();
			quitterAudio();
			quitterConnexion();
			audio.signalerInstrumentales(null);
			abonnes.clear();
		},
	};
}
