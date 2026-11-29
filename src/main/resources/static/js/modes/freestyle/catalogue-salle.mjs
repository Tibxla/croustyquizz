import { creerUuid } from '../../uuid.mjs';
import { lireInstrumentales } from './instrumentales.mjs';

/** Choisir un dossier déclare ses fiches et fait de cette fenêtre le lecteur désigné du Freestyle (ADR 0010). */
export function monterCatalogueInstrumentales(audio, contexte) {
	const abonnes = new Set();
	const route = `/api/soirees/${encodeURIComponent(contexte.soireeId)}/freestyle/instrumentales`;
	let selection, catalogue, synchronisee, annulation, generation = 0, envoi;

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
					audio.signalerInstrumentales(courant.fiches.length);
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
		if (nouvelle === selection) return;
		selection = nouvelle;
		const lecture = ++generation;
		annulation?.abort();
		annulation = envoi = catalogue = undefined;
		audio.signalerInstrumentales(null);
		if (!selection) return;
		try {
			const fiches = await lireInstrumentales(selection, { mesurer: audio.mesurerDuree });
			if (lecture !== generation) return;
			catalogue = new Map(fiches.map(({ fiche, fichier }) => [fiche.instrumentaleId, fichier]));
			envoi = { cle: creerUuid(), fiches: fiches.map(({ fiche }) => fiche), tentatives: 0 };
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
