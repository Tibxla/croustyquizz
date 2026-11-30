// Choix proposés à la création pour la v1.0.0 : les quatre Modes de jeu, en Solo ou en Équipe.
export const MODES_PROPOSES = ['QUIZ', 'BLIND_TEST', 'KARAOKE', 'FREESTYLE'];
export const FORMATS_PROPOSES = ['SOLO', 'EQUIPE'];
// En Libre-service, un Joueur n'ajoute qu'une Manche aux réglages par défaut : le Quiz en exige.
export const MODES_LIBRE_SERVICE = MODES_PROPOSES.filter(mode => mode !== 'QUIZ');

export function limiterChoixDesModes(selecteur, modes = MODES_PROPOSES) {
	for (const option of selecteur.querySelectorAll('option')) {
		if (!modes.includes(option.value)) option.remove();
	}
	selecteur.value = selecteur.querySelector('option')?.value ?? '';
}
