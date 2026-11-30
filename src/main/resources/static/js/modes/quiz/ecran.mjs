import { calculerRepartition, secondesRestantesQuiz } from './commun.mjs';

export function monter(zones, contexte) {
	const document = zones.principale.ownerDocument;
	const conteneur = document.createElement('section');
	conteneur.className = 'panneau quiz-ecran';

	const entete = document.createElement('div');
	entete.className = 'quiz-ecran__entete';

	const titre = document.createElement('h2');
	titre.className = 'mode__titre';

	const chrono = document.createElement('p');
	chrono.className = 'quiz-ecran__chrono';

	const enonce = document.createElement('p');
	enonce.className = 'quiz-ecran__enonce';

	const listePropositions = document.createElement('ul');
	listePropositions.className = 'quiz-ecran__propositions';

	entete.replaceChildren(titre, chrono);
	conteneur.replaceChildren(entete, enonce, listePropositions);
	zones.principale.replaceChildren(conteneur);

	const titreClassement = document.createElement('h3');
	titreClassement.className = 'mode__sous-titre';
	titreClassement.textContent = 'Classement';

	const listeClassement = document.createElement('ol');
	listeClassement.className = 'quiz-ecran__classement';

	zones.laterale?.replaceChildren(titreClassement, listeClassement);

	function afficherClassement(classement) {
		if (!zones.laterale) return;
		if (!Array.isArray(classement) || classement.length === 0) {
			const vide = document.createElement('li');
			vide.textContent = 'Aucun point pour le moment.';
			listeClassement.replaceChildren(vide);
			return;
		}
		const lignes = classement.slice(0, 8).map((ligne) => {
			const li = document.createElement('li');
			li.textContent = `${ligne.nom} — ${ligne.points} pts`;
			return li;
		});
		listeClassement.replaceChildren(...lignes);
	}

	function afficher(vue) {
		const quiz = vue?.quiz;
		afficherClassement(vue?.classement);

		if (!quiz) {
			return;
		}

		if (quiz.phase === 'ATTENTE') {
			titre.textContent = 'Quiz';
			chrono.textContent = '';
			enonce.textContent = 'Préparez vos manettes ! La manche va commencer.';
			listePropositions.replaceChildren();
			return;
		}

		if (quiz.phase === 'TERMINEE') {
			titre.textContent = 'Fin du Quiz';
			chrono.textContent = '';
			enonce.textContent = 'Merci d’avoir joué !';
			listePropositions.replaceChildren();
			return;
		}

		if (quiz.phase === 'EN_PAUSE') {
			titre.textContent = 'Quiz en pause';
			chrono.textContent = 'En pause';
			enonce.textContent = quiz.question?.enonce ?? 'La manche est en pause.';
			return;
		}

		const q = quiz.question;
		titre.textContent = q ? `Question ${q.numero} / ${q.total}` : 'Quiz';
		enonce.textContent = q?.enonce ?? '';

		if (quiz.phase === 'QUESTION_OUVERTE' && q) {
			const secondes = secondesRestantesQuiz(quiz, contexte?.maintenantServeur);
			chrono.textContent = `${secondes} s`;
			const items = q.propositions.map((prop, index) => {
				const li = document.createElement('li');
				const lettre = String.fromCharCode(65 + index);
				li.textContent = `${lettre}. ${prop.texte}`;
				return li;
			});
			listePropositions.replaceChildren(...items);
			return;
		}

		if (quiz.phase === 'CORRECTION' && q) {
			chrono.textContent = 'Révélation';
			const repartition = calculerRepartition(q.propositions, quiz.correction);
			const items = repartition.map((item) => {
				const li = document.createElement('li');
				const marqueur = item.estJuste ? ' ✓' : '';
				li.textContent = `${item.lettre}. ${item.texte}${marqueur} (${item.nombreReponses} — ${item.pourcentage}%)`;
				return li;
			});
			listePropositions.replaceChildren(...items);
		}
	}

	function demonter() {
		zones.principale.replaceChildren();
		zones.laterale?.replaceChildren();
	}

	return { afficher, demonter };
}
