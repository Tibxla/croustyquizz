import { fichierDeLaBibliotheque } from '../../bibliotheque.mjs';
import { estFichierAudio, normaliserNomAudio } from '../karaoke/fichiers.mjs';

const normaliser = texte => texte.normalize('NFKD').replace(/\p{M}+/gu, '').toLowerCase();
const dansInstrumentales = fichier => {
	const chemin = fichier.webkitRelativePath?.split('/') ?? [];
	return chemin.length === 3 && normaliser(chemin[1]) === 'instrumentales';
};

function ficheDuFichier(fichier, index) {
	const nom = fichier.name.replace(/\.[^.]+$/, '');
	const valeurs = /^(.*?)\s*\[(\d+)\s*bpm\]$/i.exec(nom);
	const entree = Object.hasOwn(index, fichier.name) ? index[fichier.name] : undefined;
	if (entree !== undefined && (!entree || typeof entree !== 'object' || Array.isArray(entree))) return null;
	const titre = entree?.titre ?? valeurs?.[1].trim();
	const tempoBpm = entree?.tempoBpm ?? Number(valeurs?.[2]);
	const departBeatMs = entree?.departBeatMs ?? 0;
	if (typeof titre !== 'string' || !titre.trim() || [...titre].length > 120 ||
		!Number.isInteger(tempoBpm) || tempoBpm < 1 || tempoBpm > 1000 ||
		!Number.isSafeInteger(departBeatMs) || departBeatMs < 0) return null;
	return { titre, tempoBpm, departBeatMs };
}

// Le dossier choisi, la casse d'« Instrumentales », la date et la durée mesurée ne changent pas l'identifiant.
async function identifiantOpaque(chemin, taille, fiche, { bibliotheque = false } = {}) {
	const octets = new TextEncoder().encode(JSON.stringify([chemin, taille, fiche]));
	let hex;
	if (!bibliotheque && globalThis.crypto?.subtle) {
		const empreinte = new Uint8Array(await globalThis.crypto.subtle.digest('SHA-256', octets), 0, 16);
		hex = Array.from(empreinte, octet => octet.toString(16).padStart(2, '0')).join('');
	} else {
		// Les fichiers de base ont le même identifiant en HTTP et en HTTPS, même sans Web Crypto.
		let empreinte = 0x6c62272e07bb014262b821756295c58dn;
		for (const octet of octets) empreinte = BigInt.asUintN(128, (empreinte ^ BigInt(octet)) * 0x1000000000000000000013bn);
		hex = empreinte.toString(16).padStart(32, '0');
	}
	const variante = ((parseInt(hex[16], 16) & 3) | 8).toString(16);
	return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-8${hex.slice(13, 16)}-${variante}${hex.slice(17, 20)}-${hex.slice(20)}`;
}

const comparer = (a, b) => a.fiche.titre.localeCompare(b.fiche.titre, 'fr') ||
	a.fiche.instrumentaleId.localeCompare(b.fiche.instrumentaleId);

/** `mesurer(fichier)` rend la durée du fichier en millisecondes, ou null : une fiche sans durée est écartée. */
export async function lireInstrumentales(selection, { mesurer }) {
	const fichiers = selection.filter(dansInstrumentales);
	const description = fichiers.find(fichier => normaliser(fichier.name) === 'instrumentales.json');
	let index = {};
	if (description) {
		index = JSON.parse(await description.text());
		if (!index || typeof index !== 'object' || Array.isArray(index)) {
			throw new TypeError('Le fichier instrumentales.json doit contenir un objet.');
		}
	}
	const resultats = [];
	for (const fichier of fichiers.filter(estFichierAudio)) {
		const fiche = ficheDuFichier(fichier, index);
		if (!fiche) continue;
		const dureeMs = await mesurer(fichier);
		if (!Number.isSafeInteger(dureeMs) || dureeMs < 1) continue;
		const chemin = fichier.webkitRelativePath.split('/').slice(2).join('/');
		resultats.push({ fiche: { instrumentaleId: await identifiantOpaque(chemin, fichier.size, fiche), ...fiche, dureeMs }, fichier });
	}
	return resultats.sort(comparer);
}

export function lireInstrumentalesDeBase(catalogue) {
	return Promise.all(catalogue.entrees.filter(morceau => morceau.type === 'instrumentale').map(async morceau => {
		const { titre, tempoBpm, departBeatMs, dureeMs } = morceau;
		const fiche = { titre, tempoBpm, departBeatMs };
		const instrumentaleId = await identifiantOpaque(morceau.fichier, morceau.tailleOctets, fiche, { bibliotheque: true });
		return { fiche: { instrumentaleId, ...fiche, dureeMs }, fichier: fichierDeLaBibliotheque(catalogue, morceau) };
	}));
}

function nomsDeLInstrumentale({ fiche, fichier }) {
	const nomSansTempo = fichier.name.replace(/\s*\[\d+\s*bpm\](?=\.[^.]+$)/i, '');
	return [normaliserNomAudio(fiche.titre), normaliserNomAudio(nomSansTempo)];
}

export function fusionnerInstrumentales(base, lieu) {
	const nomsDuLieu = new Set(lieu.flatMap(nomsDeLInstrumentale));
	return [...base.filter(entree => !nomsDeLInstrumentale(entree).some(nom => nomsDuLieu.has(nom))), ...lieu].sort(comparer);
}
