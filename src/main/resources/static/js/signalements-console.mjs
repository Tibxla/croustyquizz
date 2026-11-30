import { ouvrirDialogue } from './dialogue.mjs';

// Panneau des Signalements de la Console (#31) : affiche les Signalements en direct, regroupés par Joueur visé,
// avec leur nombre et leurs motifs, et propose Avertir, Exclure (avec confirmation) ou Classer sans suite.

const ETATS_ACTIFS = new Set(['OUVERTE', 'EN_COURS']);

export function monterSignalementsConsole(section, dialogueExclusion, contexte) {
	if (!section) return { afficher() {}, demonter() {} };
	const document = section.ownerDocument;
	const titre = section.querySelector('[data-titre-signalements]');
	const liste = section.querySelector('[data-liste-signalements]');
	const titreExclusion = dialogueExclusion?.querySelector('[data-titre-exclusion]');
	const confirmerExclusion = dialogueExclusion?.querySelector('[data-confirmer-exclusion]');
	let vue;
	let synchronisee = false;
	let envoi;
	let cibleExclusion;

	const actionOuverte = () => ETATS_ACTIFS.has(vue?.soiree?.etat);
	const peutAgir = () => synchronisee && !envoi && actionOuverte();

	function afficher() {
		const signalements = Array.isArray(vue?.signalements) ? vue.signalements : [];
		const visible = actionOuverte() && signalements.length > 0;
		section.hidden = !visible;
		if (!visible) return;
		if (titre) {
			const total = signalements.reduce((somme, g) => somme + (g.nombre || 0), 0);
			titre.textContent = `Signalements (${total})`;
		}
		liste.replaceChildren(...signalements.map(groupe => {
			const li = document.createElement('li');
			li.className = 'signalements-console__ligne';
			const resume = document.createElement('p');
			const motifs = Array.isArray(groupe.motifs) && groupe.motifs.length
				? ` — ${groupe.motifs.join(' · ')}`
				: '';
			resume.textContent = `${groupe.pseudo} (${groupe.nombre})${motifs}`;

			const actions = document.createElement('div');
			actions.className = 'signalements-console__actions';

			const boutonAvertir = document.createElement('button');
			boutonAvertir.type = 'button';
			boutonAvertir.className = 'bouton';
			boutonAvertir.textContent = 'Avertir';
			boutonAvertir.setAttribute('aria-label', `Avertir ${groupe.pseudo}`);
			boutonAvertir.setAttribute('aria-disabled', String(!peutAgir()));
			boutonAvertir.addEventListener('click', () => void avertir(groupe.joueurId, groupe.pseudo));

			const boutonExclure = document.createElement('button');
			boutonExclure.type = 'button';
			boutonExclure.className = 'bouton';
			boutonExclure.textContent = 'Exclure';
			boutonExclure.setAttribute('aria-label', `Exclure ${groupe.pseudo}`);
			boutonExclure.setAttribute('aria-disabled', String(!peutAgir()));
			boutonExclure.addEventListener('click', () => demanderExclusion(groupe.joueurId, groupe.pseudo, boutonExclure));

			const boutonClasser = document.createElement('button');
			boutonClasser.type = 'button';
			boutonClasser.className = 'bouton';
			boutonClasser.textContent = 'Classer sans suite';
			boutonClasser.setAttribute('aria-label', `Classer sans suite les signalements de ${groupe.pseudo}`);
			boutonClasser.setAttribute('aria-disabled', String(!peutAgir()));
			boutonClasser.addEventListener('click', () => void classer(groupe.joueurId, groupe.pseudo));

			actions.append(boutonAvertir, boutonExclure, boutonClasser);
			li.append(resume, actions);
			return li;
		}));
	}

	async function appelerAction(methode, chemin, recu) {
		if (!peutAgir()) return;
		const annulation = new AbortController();
		envoi = annulation;
		afficher();
		try {
			const { statut } = await contexte.envoyer(methode, chemin, null,
				{ signal: annulation.signal, recu });
			if (!annulation.signal.aborted && statut !== 204) contexte.resynchroniser();
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
		} finally {
			if (envoi === annulation) envoi = undefined;
			if (!annulation.signal.aborted) afficher();
		}
	}

	async function avertir(joueurId, pseudo) {
		await appelerAction('PUT',
			`/api/soirees/${encodeURIComponent(contexte.soireeId)}/avertissements/${encodeURIComponent(joueurId)}`,
			`Avertissement envoyé à ${pseudo}.`);
	}

	async function classer(joueurId, pseudo) {
		await appelerAction('DELETE',
			`/api/soirees/${encodeURIComponent(contexte.soireeId)}/signalements/${encodeURIComponent(joueurId)}`,
			`Signalement de ${pseudo} classé sans suite.`);
	}

	function demanderExclusion(joueurId, pseudo, bouton) {
		if (!peutAgir()) return;
		if (!dialogueExclusion) {
			void appelerAction('PUT',
				`/api/soirees/${encodeURIComponent(contexte.soireeId)}/exclusions/${encodeURIComponent(joueurId)}`,
				`Exclusion de ${pseudo} enregistrée.`);
			return;
		}
		cibleExclusion = { id: joueurId, pseudo };
		if (titreExclusion) titreExclusion.textContent = `Exclure ${pseudo} ?`;
		ouvrirDialogue(dialogueExclusion, bouton);
	}

	async function confirmerDepuisSignalement() {
		if (!dialogueExclusion?.open || !cibleExclusion) return;
		const { id, pseudo } = cibleExclusion;
		cibleExclusion = undefined;
		dialogueExclusion.close();
		await appelerAction('PUT',
			`/api/soirees/${encodeURIComponent(contexte.soireeId)}/exclusions/${encodeURIComponent(id)}`,
			`Exclusion de ${pseudo} enregistrée.`);
	}

	confirmerExclusion?.addEventListener('click', confirmerDepuisSignalement);
	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		afficher();
	});

	return {
		afficher(nouvelleVue) {
			vue = nouvelleVue;
			afficher();
		},
		demonter() {
			envoi?.abort();
			desabonner();
			confirmerExclusion?.removeEventListener('click', confirmerDepuisSignalement);
		},
	};
}
