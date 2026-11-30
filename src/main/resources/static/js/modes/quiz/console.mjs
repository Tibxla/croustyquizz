import { calculerRepartition, genererCleIdempotence, routePilotageManche, secondesRestantesQuiz } from './commun.mjs';

export function monter(zones, contexte) {
	const document = zones.principale.ownerDocument;
	const conteneur = document.createElement('section');
	conteneur.className = 'panneau quiz-console';

	const titre = document.createElement('h2');
	titre.className = 'mode__titre';

	const infoPhase = document.createElement('p');
	infoPhase.className = 'coquille__note';

	const enonce = document.createElement('p');
	enonce.className = 'quiz-console__enonce';

	const listePropositions = document.createElement('ul');
	listePropositions.className = 'quiz-console__propositions';

	const actions = document.createElement('div');
	actions.className = 'quiz-console__actions';

	const btnPasser = document.createElement('button');
	btnPasser.type = 'button';

	const btnPause = document.createElement('button');
	btnPause.type = 'button';

	const btnTerminer = document.createElement('button');
	btnTerminer.type = 'button';
	btnTerminer.textContent = 'Terminer la manche';

	const statut = document.createElement('p');
	statut.className = 'coquille__note';
	statut.setAttribute('role', 'status');

	actions.replaceChildren(btnPasser, btnPause, btnTerminer);
	conteneur.replaceChildren(titre, infoPhase, enonce, listePropositions, actions, statut);
	zones.principale.replaceChildren(conteneur);

	const titreLateral = document.createElement('h3');
	titreLateral.className = 'mode__sous-titre';
	titreLateral.textContent = 'Classement';

	const listeLaterale = document.createElement('ol');
	zones.laterale?.replaceChildren(titreLateral, listeLaterale);

	let etatConnexion = 'synchronisee';
	let envoiEnCours = false;
	let demonte = false;
	let controleur = null;
	let derniereVue = null;

	const desabonnerConnexion = typeof contexte?.surEtatConnexion === 'function'
		? contexte.surEtatConnexion((etat) => {
			etatConnexion = etat;
			if (derniereVue) {
				afficher(derniereVue);
			}
		})
		: () => {};

	async function piloter(action) {
		const mancheId = derniereVue?.mancheActive?.id;
		if (!mancheId || envoiEnCours || etatConnexion !== 'synchronisee' || demonte) {
			return;
		}
		envoiEnCours = true;
		statut.textContent = 'Commande en cours…';
		mettreAJourBoutonsPilotage(false);

		controleur?.abort();
		controleur = new AbortController();
		const envoiId = genererCleIdempotence();
		const corps = { action };
		const etapeId = derniereVue?.quiz?.question?.etapeId;
		if (etapeId) {
			corps.etapeId = etapeId;
		}
		if (action === 'PASSER_ETAPE' && derniereVue?.quiz?.phase) {
			corps.phase = derniereVue.quiz.phase;
		}

		try {
			const res = await contexte.envoyer(
				'POST',
				routePilotageManche(contexte.soireeId, mancheId),
				corps,
				{
					entetes: { 'Idempotency-Key': envoiId },
					signal: controleur.signal,
					annoncer: false,
				},
			);
			if (demonte) return;
			if (res.statut >= 200 && res.statut < 300) {
				statut.textContent = '';
			} else {
				statut.textContent = res.corps?.detail || 'Commande refusée.';
			}
		} catch (err) {
			if (demonte || err?.name === 'AbortError') return;
			statut.textContent = 'Erreur réseau lors du pilotage.';
		} finally {
			envoiEnCours = false;
			if (!demonte && derniereVue) {
				afficher(derniereVue);
			}
		}
	}

	btnPasser.addEventListener('click', () => piloter('PASSER_ETAPE'));
	btnPause.addEventListener('click', () => {
		const phase = derniereVue?.quiz?.phase;
		piloter(phase === 'EN_PAUSE' ? 'REPRENDRE' : 'METTRE_EN_PAUSE');
	});
	btnTerminer.addEventListener('click', () => piloter('TERMINER'));

	function mettreAJourBoutonsPilotage(synchronisee) {
		const phase = derniereVue?.quiz?.phase;
		const actif = synchronisee && !envoiEnCours;
		btnPasser.disabled = !actif || phase === 'ATTENTE' || phase === 'EN_PAUSE' || phase === 'TERMINEE';
		btnPause.disabled = !actif || (phase !== 'QUESTION_OUVERTE' && phase !== 'EN_PAUSE');
		btnTerminer.disabled = !actif || phase === 'TERMINEE';
	}

	function afficher(vue) {
		derniereVue = vue;
		const quiz = vue?.quiz;

		if (zones.laterale) {
			const classement = vue?.classement ?? [];
			if (classement.length === 0) {
				const vide = document.createElement('li');
				vide.textContent = 'Aucun point.';
				listeLaterale.replaceChildren(vide);
			} else {
				listeLaterale.replaceChildren(...classement.slice(0, 10).map((c) => {
					const li = document.createElement('li');
					li.textContent = `${c.nom} — ${c.points} pts`;
					return li;
				}));
			}
		}

		if (!quiz) return;

		const synchronisee = etatConnexion === 'synchronisee';
		const q = quiz.question;

		if (quiz.phase === 'ATTENTE') {
			titre.textContent = 'Quiz — En attente';
			infoPhase.textContent = 'Prêt au démarrage.';
			enonce.textContent = '';
			listePropositions.replaceChildren();
			btnPasser.textContent = 'Passer à la suite';
			btnPause.textContent = 'Mettre en pause';
			mettreAJourBoutonsPilotage(synchronisee);
			return;
		}

		if (quiz.phase === 'TERMINEE') {
			titre.textContent = 'Quiz — Terminé';
			infoPhase.textContent = 'La manche est terminée.';
			enonce.textContent = '';
			listePropositions.replaceChildren();
			btnPasser.textContent = 'Terminé';
			btnPause.textContent = 'Pause';
			mettreAJourBoutonsPilotage(synchronisee);
			return;
		}

		titre.textContent = q ? `Quiz — Question ${q.numero} / ${q.total}` : 'Quiz';
		enonce.textContent = q?.enonce ?? '';

		if (quiz.phase === 'QUESTION_OUVERTE') {
			infoPhase.textContent = `Question ouverte (${secondesRestantesQuiz(quiz, contexte?.maintenantServeur)} s restantes)`;
			btnPasser.textContent = 'Clôturer la question';
			btnPause.textContent = 'Mettre en pause';
			const items = (q?.propositions ?? []).map((p, idx) => {
				const li = document.createElement('li');
				li.textContent = `${String.fromCharCode(65 + idx)}. ${p.texte}`;
				return li;
			});
			listePropositions.replaceChildren(...items);
		} else if (quiz.phase === 'EN_PAUSE') {
			infoPhase.textContent = 'En pause';
			btnPasser.textContent = 'Clôturer la question';
			btnPause.textContent = 'Reprendre';
		} else if (quiz.phase === 'CORRECTION') {
			infoPhase.textContent = 'Correction affichée';
			btnPasser.textContent = q && q.numero < q.total ? 'Question suivante' : 'Terminer la manche';
			btnPause.textContent = 'Mettre en pause';
			const repartition = calculerRepartition(q?.propositions ?? [], quiz.correction);
			const items = repartition.map((item) => {
				const li = document.createElement('li');
				const marqueur = item.estJuste ? ' ✓' : '';
				li.textContent = `${item.lettre}. ${item.texte}${marqueur} (${item.nombreReponses} — ${item.pourcentage}%)`;
				return li;
			});
			listePropositions.replaceChildren(...items);
		}

		mettreAJourBoutonsPilotage(synchronisee);
	}

	function demonter() {
		demonte = true;
		controleur?.abort();
		desabonnerConnexion?.();
		zones.principale.replaceChildren();
		zones.laterale?.replaceChildren();
	}

	return { afficher, demonter };
}
