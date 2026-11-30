// Choix proposés à la création pour la v1.0.0 : les quatre Modes de jeu, en Solo ou en Équipe.
export const MODES_PROPOSES = ['QUIZ', 'BLIND_TEST', 'KARAOKE', 'FREESTYLE'];
export const FORMATS_PROPOSES = ['SOLO', 'EQUIPE'];

export function limiterChoixDesModes(selecteur) {
	for (const option of selecteur.querySelectorAll('option')) {
		if (!MODES_PROPOSES.includes(option.value)) option.remove();
	}
	selecteur.value = selecteur.querySelector('option')?.value ?? '';
}
