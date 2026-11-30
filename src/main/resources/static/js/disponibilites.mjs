// Choix proposés à la création pour la v1.0.0.
export const MODES_PROPOSES = ['BLIND_TEST', 'KARAOKE', 'FREESTYLE'];
export const FORMATS_PROPOSES = ['SOLO', 'EQUIPE'];

export function limiterChoixDesModes(selecteur) {
	for (const option of selecteur.querySelectorAll('option')) {
		if (!MODES_PROPOSES.includes(option.value)) option.remove();
	}
	selecteur.value = selecteur.querySelector('option')?.value ?? '';
}
