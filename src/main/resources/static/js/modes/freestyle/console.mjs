import { creerInterface, creerTicket, texteEnvoi } from '../karaoke/commun.mjs';
import { appelerSuivant, piloter, prochainPassage } from '../passage/pilotage.mjs';
import { formaterNombreVotes } from '../../vue-commune.mjs';
import { pseudos, texteAnnonce, texteCouplet, texteOrdre } from './couplets.mjs';

export function monter(zones, contexte) {
	const ui = creerInterface(zones, contexte, { mode: 'freestyle' });
	const { e, bouton } = ui;
	const commande = (methode, chemin, corps, options) => ({ methode, chemin: ui.racine() + chemin, corps,
		mancheId: ui.bloc.mancheId, acteurType: 'ANIMATEUR', ...options });
	const titre = e('h2', '', 'Passage courant'); titre.tabIndex = -1;
	const identite = e('p');
	const instructions = e('p');
	const couplets = e('p');
	const fiche = e('section', 'karaoke__passage-courant');
	fiche.append(titre, identite, instructions, couplets);
	const barre = e('div', 'karaoke__barre-passage');
	const commandes = e('div', 'karaoke__commandes');
	commandes.setAttribute('role', 'group');
	commandes.setAttribute('aria-label', 'Pilotage du Passage');
	const appeler = bouton('Appeler le suivant', () => appelerSuivant(ui, commande), 'bouton bouton--action');
	const pause = bouton('Pause', () => piloter(ui, commande, ui.bloc.etat === 'EN_PAUSE' ? 'REPRENDRE' : 'METTRE_EN_PAUSE'));
	const passer = bouton('Passer', () => piloter(ui, commande, 'PASSER_ETAPE'));
	const terminer = bouton('Terminer la Manche', () => {
		const mancheId = ui.bloc.mancheId;
		const dialogue = ui.dialogue({ titre: 'Terminer la Manche ?', declencheur: terminer,
			valide: () => ui.bloc.mancheId === mancheId,
			confirmation: { libelle: 'Terminer la Manche', permise: () => ui.mutationsPermises,
				executer: () => piloter(ui, commande, 'TERMINER') } });
		dialogue.contenu.append(e('p', '', 'Le Palmarès s’affiche sur l’Écran de salle.'));
	});
	commandes.append(pause, passer, terminer, appeler);
	const statut = e('p'); statut.setAttribute('role', 'status');
	const message = e('p');
	const reessayer = bouton('Réessayer le même envoi', () => ui.reessayer(ui.dernierEchec(() => true)?.cle));
	const file = e('ol', 'rouleau a-venir');
	const vide = e('p', '', 'Aucun Passage en attente.');
	const votes = e('ul', 'karaoke__liste-votes');
	const zoneVotes = e('section', 'karaoke__votes');
	zoneVotes.append(e('h2', '', 'Vote du public'), votes);
	const invitations = e('ul', 'karaoke__etat-invitations');
	invitations.setAttribute('aria-label', 'Invitations en attente');
	barre.append(commandes, statut, message, reessayer);
	ui.principale.append(fiche, barre,
		e('h2', '', 'File d’attente'), file, vide, invitations, zoneVotes);

	ui.messageInvalidation = () => { message.textContent = 'Le Passage a changé, vérifie avant de recommencer.'; };
	// Même route et même garde de compteur qu’au Karaoké : le serveur refuse un Passage qui n’attend plus.
	function confirmerRetrait(passageId, declencheur) {
		const cible = ui.bloc.passagesEnAttente.find(passage => passage.passageId === passageId);
		if (!cible) return;
		const mancheId = ui.bloc.mancheId;
		const valide = () => ui.bloc.mancheId === mancheId && ui.bloc.passagesEnAttente.some(passage =>
			passage.passageId === passageId && passage.numeroModification === cible.numeroModification);
		message.textContent = '';
		const dialogue = ui.dialogue({ titre: 'Retirer le Passage', declencheur, valide,
			confirmation: { libelle: 'Retirer ce Passage', permise: () => ui.mutationsPermises && ui.bloc.peutGererFile,
				executer: () => ui.commande(commande('POST', `/passages/${encodeURIComponent(passageId)}/retrait`,
					{ numeroModification: cible.numeroModification })) } });
		dialogue.contenu.append(e('p', '',
			`Retirer le Passage ${cible.numero} · ${pseudos(cible.interpretes)} · ${cible.instrumentale.titre} ?`));
	}

	let automatique = false;
	ui.surRendu = () => {
		const bloc = ui.bloc;
		if (!bloc) return;
		const courant = bloc.courant;
		identite.textContent = courant ? `${pseudos(courant.interpretes)} · ${courant.instrumentale.titre}` : 'Aucun Passage appelé.';
		const etatCouplets = courant?.couplets;
		couplets.hidden = !etatCouplets;
		couplets.textContent = etatCouplets ? [texteOrdre(etatCouplets), `${texteCouplet(etatCouplets)} · ${etatCouplets.courant.interprete.pseudo}`,
			texteAnnonce(etatCouplets)].filter(Boolean).join('. ') : '';
		instructions.textContent = bloc.etat === 'EN_PAUSE' ? 'Manche en pause.' : {
			APPELE: 'Attend « Je suis prêt ».', EN_COURS: 'En scène.', TERMINE: 'Passage terminé.', SAUTE: 'Passage sauté.',
		}[courant?.etat] ?? '';
		appeler.hidden = automatique;
		appeler.disabled = !ui.mutationsPermises || !bloc.peutAppeler || !prochainPassage(bloc);
		pause.textContent = bloc.etat === 'EN_PAUSE' ? 'Reprendre' : 'Pause';
		pause.disabled = terminer.disabled = !ui.mutationsPermises;
		passer.disabled = !ui.mutationsPermises || !bloc.peutPasser;
		const texte = texteEnvoi(ui.dernierEnvoi(() => true));
		if (statut.textContent !== texte) statut.textContent = texte;
		reessayer.hidden = !ui.reessaiPossible(ui.dernierEchec(() => true));

		ui.remplacerListe(file, bloc.passagesEnAttente.map(passage => {
			const ligne = e('li');
			const retirer = bouton('Retirer', () => confirmerRetrait(passage.passageId, retirer));
			retirer.setAttribute('data-passage-id', passage.passageId);
			retirer.setAttribute('aria-label', `Retirer le Passage ${passage.numero}`);
			retirer.disabled = !ui.mutationsPermises || !bloc.peutGererFile;
			ligne.append(creerTicket(ui, { ...passage, prioritaire: passage.passageId === bloc.passagePrioritaireId }, { details: true }),
				retirer);
			return ligne;
		}), titre);
		vide.hidden = bloc.nombreEnAttente > 0;
		const numeros = new Map(bloc.passagesEnAttente.map(p => [p.passageId, p.numero]));
		invitations.replaceChildren(...(bloc.invitationsEnAttente ?? []).map(i => e('li', '',
			`${i.invite.pseudo} n’a pas encore répondu${numeros.has(i.passageId) ? ` (Passage ${numeros.get(i.passageId)})` : ''}`)));
		invitations.hidden = !invitations.childElementCount;
		votes.replaceChildren(...bloc.votes.map(vote => e('li', '',
			`${pseudos(vote.interpretes)} · ${formaterNombreVotes(vote.nombreVotes)} · ${vote.etat === 'CLOS' ? 'Vote clos' : 'Vote ouvert'}`
			+ (vote.voix ? ` · ${vote.voix.map(v => `${v.interprete.pseudo} ${v.nombreVoix}`).join(', ')}` : ''))));
		zoneVotes.hidden = bloc.votes.length === 0;
	};
	return {
		afficher(vue, origine) {
			automatique = vue.soiree?.pilotage === 'AUTOMATIQUE';
			ui.afficher(vue, origine);
		},
		demonter: ui.demonter,
	};
}
