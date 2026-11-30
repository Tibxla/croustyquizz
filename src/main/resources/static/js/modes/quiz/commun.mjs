/**
 * Utilitaires purs pour les modules du mode Quiz.
 */

export function genererCleIdempotence() {
	if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
		return crypto.randomUUID();
	}
	return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
		const r = (Math.random() * 16) | 0;
		const v = c === 'x' ? r : (r & 0x3) | 0x8;
		return v.toString(16);
	});
}

export function formaterSecondesRestantes(tempsRestantMs) {
	if (typeof tempsRestantMs !== 'number' || Number.isNaN(tempsRestantMs)) {
		return 0;
	}
	return Math.max(0, Math.floor(tempsRestantMs / 1000));
}

export function secondesRestantesQuiz(quiz, maintenantServeur) {
	if (!quiz) return 0;
	if (typeof quiz.tempsRestantMs === 'number') {
		return formaterSecondesRestantes(quiz.tempsRestantMs);
	}
	if (quiz.echeanceLe) {
		const echeanceMs = Date.parse(quiz.echeanceLe);
		const maintenantMs = typeof maintenantServeur === 'function' ? maintenantServeur() : Date.now();
		if (!Number.isNaN(echeanceMs)) {
			return formaterSecondesRestantes(echeanceMs - maintenantMs);
		}
	}
	return 0;
}

export function calculerRepartition(propositions = [], correction = null) {
	const comptes = new Map();
	if (correction && Array.isArray(correction.repartition)) {
		for (const item of correction.repartition) {
			comptes.set(item.propositionId, item.nombreReponses ?? 0);
		}
	}
	let total = 0;
	for (const valeur of comptes.values()) {
		total += valeur;
	}

	return propositions.map((prop, index) => {
		const nombre = comptes.get(prop.id) ?? 0;
		const pourcentage = total > 0 ? Math.round((nombre * 100) / total) : 0;
		const estJuste = Boolean(correction && correction.propositionJusteId === prop.id);
		return {
			id: prop.id,
			texte: prop.texte,
			lettre: String.fromCharCode(65 + index),
			nombreReponses: nombre,
			pourcentage,
			estJuste,
		};
	});
}

export function routeReponseQuiz(soireeId, mancheId, etapeId) {
	return `/api/soirees/${soireeId}/manches/${mancheId}/questions/${etapeId}/reponses`;
}

export function routePilotageManche(soireeId, mancheId) {
	return `/api/soirees/${soireeId}/manches/${mancheId}/commandes`;
}
