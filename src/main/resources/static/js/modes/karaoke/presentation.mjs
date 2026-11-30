export { decomposerEnumerationInterpretes, enumererInterpretes } from '../../vue-commune.mjs';

export const teintePassage = numero => ['orange', 'eau', 'bleu', 'rose'][numero % 4];

export function formaterDuree(dureeMs) {
	if (dureeMs === null) return 'Durée inconnue';
	const secondes = Math.floor(dureeMs / 1000);
	return `${Math.floor(secondes / 60)}:${String(secondes % 60).padStart(2, '0')}`;
}

export function formaterTempsRestant(ms) {
	const secondes = Math.ceil(ms / 1000);
	return secondes < 60 ? `${secondes} s` : formaterDuree(secondes * 1000);
}

export function formaterDecalage(ms) {
	const dixiemes = Math.round(ms / 100);
	const signe = dixiemes < 0 ? '−' : dixiemes > 0 ? '+' : '';
	return `${signe}${(Math.abs(dixiemes) / 10).toFixed(1).replace('.', ',')} s`;
}

export function formaterAttente(attente, personnel = false) {
	if (attente.etat === 'SUSPENDUE') return 'Attente suspendue';
	if (attente.etat !== 'ESTIMEE') return 'Attente à confirmer';
	if (attente.dureeMs === 0) return personnel ? 'Tu passes ensuite.' : 'Ensuite';
	if (attente.dureeMs < 60000) return "Dans moins d'une minute environ";
	const minutes = Math.ceil(attente.dureeMs / 60000);
	return `Dans environ ${minutes} minute${minutes > 1 ? 's' : ''}`;
}

const libellesParoles = Object.freeze({ SYNCHRONISEES: 'Paroles synchronisées', NON_SYNCHRONISEES: 'Paroles non synchronisées',
	ABSENTES: 'Sans paroles', SANS_VOIX: 'Version instrumentale', INCONNU: 'Paroles à vérifier' });
export const libelleParoles = etat => libellesParoles[etat];

// Seule une Chanson de la Bibliothèque de base a une musique connue du serveur (ADR 0011). Pour une Chanson de LRCLIB, il
// ne sait pas si le dossier du Lieu en a le fichier : il n'en dit rien, plutôt que d'annoncer « Paroles seules » à tort.
export const musiqueIncluse = chanson => chanson.origine === 'BIBLIOTHEQUE' && Boolean(chanson.bibliotheque);

export const tableMotifsKaraoke = Object.freeze({
	SANS_VOIX: 'C’est une version instrumentale : rien à chanter.',
	PAROLES_NON_SYNCHRONISEES: 'Il faut des paroles synchronisées.',
	DUREE_INCONNUE: 'La durée manque.',
	ANIMATEUR: 'Consultation uniquement',
	PASSAGE_DEJA_INSCRIT: 'Tu attends déjà cette Chanson.',
	LIMITE_ATTEINTE: 'Tu as atteint la limite de Passages en attente : attends ton tour pour t’inscrire à nouveau.',
});

// La limite se dit avec sa raison (#280) : le Joueur chante déjà dans autant de Passages en attente.
function motifLimite(limite) {
	if (!Number.isInteger(limite)) return tableMotifsKaraoke.LIMITE_ATTEINTE;
	const passages = limite === 1 ? 'un Passage' : `${limite} Passages`;
	return `Tu chantes déjà dans ${passages} en attente : attends ton tour pour t’inscrire à nouveau.`;
}

export function etatInscription(fiche, bloc, synchronisee) {
	// Ordre des gardes du contrat : la Chanson (sans voix, paroles, durée) avant le doublon et le quota du bloc.
	const code = fiche.motifIndisponibilite ?? bloc.motifInscriptionRefusee;
	const motif = !code ? null : code === 'LIMITE_ATTEINTE' ? motifLimite(bloc.limitePassagesEnAttente)
		: Object.hasOwn(tableMotifsKaraoke, code) ? tableMotifsKaraoke[code] : code;
	return { possible: Boolean(!code && fiche.inscriptionPossible && bloc.peutInscrire && synchronisee), motif };
}

export const passageActif = courant => courant && ['APPELE', 'EN_COURS', 'EN_PAUSE'].includes(courant.etat) ? courant : null;

export const libelleEtatTicketPublic = courant => passageActif(courant) ? 'Sur scène' : courant.etat === 'TERMINE' ? 'Terminé' : 'Sauté';
