import { genererCleIdempotence, routeReponseQuiz, secondesRestantesQuiz } from './commun.mjs';

export function monter(zones, contexte) {
	const document = zones.principale.ownerDocument;
	const conteneur = document.createElement('section');
	conteneur.className = 'panneau quiz-manette';

	const entete = document.createElement('div');
	entete.className = 'quiz-manette__entete';

	const titre = document.createElement('h2');
	titre.className = 'mode__titre';

	const chrono = document.createElement('p');
	chrono.className = 'coquille__note';

	const enonce = document.createElement('p');
	enonce.className = 'quiz-manette__enonce';

	const listePropositions = document.createElement('div');
	listePropositions.className = 'quiz-manette__propositions';

	const statut = document.createElement('p');
	statut.className = 'coquille__note';
	statut.setAttribute('role', 'status');

	entete.replaceChildren(titre, chrono);
	conteneur.replaceChildren(entete, enonce, listePropositions, statut);
	zones.principale.replaceChildren(conteneur);

	let etatConnexion = 'synchronisee';
	let envoiEnCours = false;
	let demonte = false;
	let controleur = null;
	let derniereVue = null;

	const desabonnerConnexion = typeof contexte?.surEtatConnexion === 'function'
		? contexte.surEtatConnexion((etat) => {
			etatConnexion = etat;
			if (derniereVue) {
				afficher(derniereVue, { source: 'capture', type: 'connexion' });
			}
		})
		: () => {};

	async function envoyerReponse(mancheId, etapeId, propositionId) {
		if (envoiEnCours || etatConnexion !== 'synchronisee' || demonte) {
			return;
		}
		envoiEnCours = true;
		statut.textContent = 'Envoi de votre réponse…';
		mettreAJourBoutons(false);

		controleur?.abort();
		controleur = new AbortController();
		const envoiId = genererCleIdempotence();

		try {
			const res = await contexte.envoyer(
				'POST',
				routeReponseQuiz(contexte.soireeId, mancheId, etapeId),
				{ envoiId, propositionId },
				{
					entetes: { 'Idempotency-Key': envoiId },
					signal: controleur.signal,
					annoncer: false,
				},
			);
			if (demonte) return;
			if (res.statut >= 200 && res.statut < 300) {
				statut.textContent = 'Réponse enregistrée !';
			} else {
				statut.textContent = res.corps?.detail || 'Impossible d’enregistrer la réponse.';
				envoiEnCours = false;
				if (derniereVue) {
					afficher(derniereVue, { source: 'capture', type: 'erreur' });
				}
			}
		} catch (err) {
			if (demonte || err?.name === 'AbortError') return;
			statut.textContent = 'Erreur réseau lors de l’envoi de la réponse.';
			envoiEnCours = false;
		}
	}

	function mettreAJourBoutons(actifs) {
		for (const btn of listePropositions.children || []) {
			if (btn) {
				btn.disabled = !actifs;
			}
		}
	}

	function afficher(vue) {
		derniereVue = vue;
		const quiz = vue?.quiz;
		const mancheId = vue?.mancheActive?.id;

		if (!quiz) {
			return;
		}

		if (quiz.phase === 'ATTENTE') {
			titre.textContent = 'Quiz';
			chrono.textContent = '';
			enonce.textContent = 'La manche de Quiz va bientôt commencer…';
			listePropositions.replaceChildren();
			statut.textContent = '';
			envoiEnCours = false;
			return;
		}

		if (quiz.phase === 'TERMINEE') {
			titre.textContent = 'Quiz terminé';
			chrono.textContent = '';
			enonce.textContent = 'Cette manche de Quiz est terminée.';
			listePropositions.replaceChildren();
			statut.textContent = '';
			envoiEnCours = false;
			return;
		}

		if (quiz.phase === 'EN_PAUSE') {
			titre.textContent = 'Quiz en pause';
			chrono.textContent = 'En pause';
			enonce.textContent = quiz.question?.enonce ?? 'La manche est momentanément en pause.';
			mettreAJourBoutons(false);
			return;
		}

		const q = quiz.question;
		titre.textContent = q ? `Question ${q.numero} / ${q.total}` : 'Quiz';
		enonce.textContent = q?.enonce ?? '';

		const reponseEnregistree = vue?.derniereReponse && q && vue.derniereReponse.etapeId === q.etapeId
			? vue.derniereReponse
			: null;

		if (quiz.phase === 'QUESTION_OUVERTE' && q) {
			const secondes = secondesRestantesQuiz(quiz, contexte?.maintenantServeur);
			chrono.textContent = `${secondes} s`;

			const peutRepondre = etatConnexion === 'synchronisee' && !envoiEnCours && !reponseEnregistree;
			const boutons = q.propositions.map((prop, index) => {
				const btn = document.createElement('button');
				btn.type = 'button';
				btn.className = 'quiz-manette__bouton';
				const lettre = String.fromCharCode(65 + index);
				btn.textContent = `${lettre}. ${prop.texte}`;
				btn.disabled = !peutRepondre;
				if (reponseEnregistree?.propositionId === prop.id) {
					btn.setAttribute('aria-pressed', 'true');
				}
				btn.addEventListener('click', () => {
					if (mancheId) {
						envoyerReponse(mancheId, q.etapeId, prop.id);
					}
				});
				return btn;
			});
			listePropositions.replaceChildren(...boutons);

			if (reponseEnregistree) {
				statut.textContent = 'Réponse enregistrée.';
			} else if (etatConnexion !== 'synchronisee') {
				statut.textContent = 'Synchronisation en cours…';
			} else if (!envoiEnCours) {
				statut.textContent = '';
			}
			return;
		}

		if (quiz.phase === 'CORRECTION' && q) {
			envoiEnCours = false;
			chrono.textContent = 'Correction';
			const justeId = quiz.correction?.propositionJusteId;
			const boutons = q.propositions.map((prop, index) => {
				const btn = document.createElement('button');
				btn.type = 'button';
				btn.className = 'quiz-manette__bouton';
				const lettre = String.fromCharCode(65 + index);
				const marqueur = prop.id === justeId ? ' ✓' : '';
				btn.textContent = `${lettre}. ${prop.texte}${marqueur}`;
				btn.disabled = true;
				return btn;
			});
			listePropositions.replaceChildren(...boutons);

			if (vue?.resultatPersonnel) {
				const resPerso = vue.resultatPersonnel;
				statut.textContent = resPerso.juste
					? `Bonne réponse ! +${resPerso.pointsGagnes ?? 0} pts`
					: 'Mauvaise réponse.';
			} else {
				statut.textContent = 'Temps écoulé.';
			}
		}
	}

	function demonter() {
		demonte = true;
		controleur?.abort();
		desabonnerConnexion?.();
		zones.principale.replaceChildren();
	}

	return { afficher, demonter };
}
