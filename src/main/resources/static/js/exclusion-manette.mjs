// Écran d'Exclusion de la Manette (#11). L'Exclusion est définitive : pas de bouton de reprise, qui échouerait à
// chaque essai. Le contenu de la Manette est remplacé par l'annonce, qui prend le focus pour être lue tout de suite,
// et par un lien vers l'arrivée, pour rejoindre une autre Soirée avec son code.

export const TITRE_EXCLUSION = 'Tu ne fais plus partie de cette Soirée.';

/** Remplace le contenu de la Manette par l'annonce de l'Exclusion. */
export function afficherExclusion(manette) {
	const document = manette.ownerDocument;
	const annonce = document.createElement('section');
	annonce.className = 'panneau manette__exclusion';
	annonce.setAttribute('role', 'alert');
	annonce.setAttribute('data-exclusion', '');
	const titre = document.createElement('h1');
	titre.textContent = TITRE_EXCLUSION;
	titre.tabIndex = -1;
	const explication = document.createElement('p');
	explication.textContent = 'L’Animateur a mis fin à ta participation. Tu peux rejoindre une autre Soirée avec son code.';
	const lien = document.createElement('a');
	lien.className = 'bouton';
	lien.setAttribute('href', '/rejoindre.html');
	lien.textContent = 'Rejoindre une autre Soirée';
	annonce.append(titre, explication, lien);
	manette.replaceChildren(annonce);
	titre.focus();
	return annonce;
}
