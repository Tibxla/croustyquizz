// Ligne du Palmarès sur l'Écran de salle : la présentation est masquée aux lecteurs d'écran, qui lisent la phrase complète.
function creerElement(document, champ, valeur) {
	const span = document.createElement('span');
	span.className = `palmares__${champ}`;
	span.textContent = valeur;
	return span;
}

export function creerLignePalmaresSalle(document, { numero, rang, titre, interpretes, nombreInterpretes, moyenne, votes, texte }) {
	const li = document.createElement('li');
	li.setAttribute('data-teinte', String((numero ?? rang ?? 0) % 4));
	const presentation = document.createElement('div');
	presentation.className = 'palmares__ligne';
	presentation.setAttribute('aria-hidden', 'true');
	if (rang !== null) presentation.append(creerElement(document, 'rang', `${rang}.`));
	if (numero !== null) presentation.append(creerElement(document, 'numero', `n° ${numero}`));
	const noms = creerElement(document, 'interpretes', interpretes);
	noms.classList.toggle('palmares__interpretes--plusieurs', nombreInterpretes > 1);
	presentation.append(noms, creerElement(document, 'chanson', titre));
	if (moyenne !== null) {
		// Le chiffre en grand, « sur 5 » en petit : la note tient dans sa colonne.
		const note = document.createElement('span');
		note.className = 'palmares__note';
		note.append(creerElement(document, 'moyenne', moyenne), creerElement(document, 'sur', 'sur 5'));
		presentation.append(note);
	}
	presentation.append(creerElement(document, 'votes', votes));
	const phrase = document.createElement('span');
	phrase.className = 'visuellement-cache';
	phrase.textContent = texte;
	li.append(presentation, phrase);
	return li;
}

// Sur la salle, jusqu’à trois lignes par classement, puis le nombre de résultats restants (#236, #260).
const LIGNES_DE_SALLE = 3;

export function resumerPalmaresDeSalle(palmares, mode = 'karaoke') {
	const classees = palmares.filter(ligne => ligne.rang !== null);
	const lignes = mode === 'freestyle' ? [
		...classees.filter(ligne => ligne.numero === null).slice(0, LIGNES_DE_SALLE),
		...classees.filter(ligne => ligne.numero !== null).slice(0, LIGNES_DE_SALLE),
	] : classees.slice(0, LIGNES_DE_SALLE);
	const autres = palmares.length - lignes.length;
	const nom = mode === 'freestyle' ? 'résultat' : 'Passage';
	const texteAutres = lignes.length > 0 && autres > 0
		? `et ${autres} ${autres === 1 ? `autre ${nom}` : `autres ${nom}s`}` : '';
	return { lignes, texteAutres };
}

export function afficherPalmaresDeSalle(document, { zone, liste, suite, vide }, palmares, mode = 'karaoke') {
	zone.hidden = palmares === null;
	zone.parentNode.classList.toggle('salle__principal--palmares', !zone.hidden);
	const { lignes, texteAutres } = resumerPalmaresDeSalle(palmares ?? [], mode);
	liste.replaceChildren(...lignes.map(ligne => creerLignePalmaresSalle(document, ligne)));
	suite.textContent = texteAutres;
	suite.hidden = texteAutres === '';
	vide.hidden = palmares === null || lignes.length > 0;
}
