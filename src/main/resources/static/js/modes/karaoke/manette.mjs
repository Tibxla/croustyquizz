import { creerInterface, creerTicket, creerCatalogue, texteEnvoi, texteAutresPassages } from './commun.mjs';
import { installerScene } from '../passage/scene-manette.mjs';
import { installerVotes } from '../passage/votes-manette.mjs';
import { installerInvitations } from '../passage/invitations-manette.mjs';
import { estInscripteur, lignesInvitations, texteDesinscription, texteEtatInvitation } from './invitations.mjs';

export function monter(zones, contexte) {
	const ui = creerInterface(zones, contexte), { e, bouton } = ui;
	const votes = installerVotes(ui);
	const scene = installerScene(ui, 'À toi de chanter !');
	const invitations = installerInvitations(ui);
	const titre = e('h2', '', 'Tes Passages'); titre.tabIndex = -1;
	const personnels = e('div', 'karaoke__personnels');
	const expirees = e('ul');
	expirees.setAttribute('aria-label', 'Invitations expirées des Passages sortis de la File');
	expirees.hidden = true;
	const invalidation = e('p'); invalidation.setAttribute('role', 'status');
	// Après une inscription, un message vrai dit la position, au-dessus de « Tes Passages » (#280).
	const annonce = e('p', 'karaoke__annonce-inscription'); annonce.setAttribute('role', 'status'); annonce.hidden = true;
	ui.principale.append(annonce, titre, personnels, expirees, invalidation);
	const inscriptionsEnvoyees = new Set();
	let passagesConnus = null, passageAnnonce = null;
	const catalogue = creerCatalogue(ui, ui.principale, { inscrire: true, surInscription: chansonId => inscriptionsEnvoyees.add(chansonId) });
	ui.avantAppel = () => catalogue.annulerConsultation();
	const ensuite = e('h2', '', 'Ensuite'); ensuite.tabIndex = -1;
	const file = e('ol', 'rouleau'), autres = e('p'); ui.principale.append(ensuite, file, autres);
	ui.messageInvalidation = () => { invalidation.textContent = 'Le Passage a changé, vérifie avant de recommencer.'; };
	const moi = contexte.acteur.identifiant;
	function desinscrire(passage, declencheur) {
		const mancheId = ui.bloc.mancheId, cible = structuredClone(passage);
		const inscripteur = estInscripteur(cible, moi);
		const valide = () => ui.bloc.mancheId === mancheId && ui.bloc.mesPassagesEnAttente.some(p =>
			p.passageId === cible.passageId && p.numeroModification === cible.numeroModification && p.tour === cible.tour);
		const dialogue = ui.dialogue({ titre: inscripteur ? 'Me désinscrire' : 'Quitter ce Passage', declencheur, valide, confirmation: {
			libelle: inscripteur ? 'Me désinscrire' : 'Quitter ce Passage',
			permise: () => ui.mutationsPermises,
			executer: () => ui.commande({ methode: 'POST', chemin: `${ui.racine()}/passages/${encodeURIComponent(cible.passageId)}/desinscription`,
				corps: { numeroModification: cible.numeroModification }, mancheId, acteurType: 'JOUEUR', passageId: cible.passageId }),
		} });
		dialogue.contenu.append(e('p', '', texteDesinscription(cible, moi)));
	}
	const horloge = setInterval(() => { scene.decompter(); votes.decompter(); }, 1000);
	// Une inscription envoyée d'ici et confirmée par la vue : la fiche se ferme, la page remonte au message (#280).
	function annoncerInscription() {
		const mes = ui.bloc.mesPassagesEnAttente;
		const nouveau = passagesConnus && mes.find(p => !passagesConnus.has(p.passageId) && inscriptionsEnvoyees.has(p.chanson.chansonId));
		passagesConnus = new Set(mes.map(p => p.passageId));
		if (nouveau) {
			inscriptionsEnvoyees.delete(nouveau.chanson.chansonId);
			passageAnnonce = nouveau.passageId;
			catalogue.fermerFiche();
		}
		const passage = mes.find(p => p.passageId === passageAnnonce);
		const texte = passage ? `C’est noté : tu passes en position ${passage.position}.` : '';
		if (annonce.textContent !== texte) annonce.textContent = texte;
		annonce.hidden = !texte;
		if (!nouveau) return false;
		const reduit = ui.document.defaultView?.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? true;
		annonce.scrollIntoView({ block: 'start', behavior: reduit ? 'auto' : 'smooth' });
		titre.focus({ preventScroll: true });
		return true;
	}
	ui.surRendu = origine => {
		if (!ui.bloc) return;
		votes.rendre(titre, origine);
		scene.rendre(origine, titre);
		invitations.rendre(titre);
		const tickets = ui.bloc.mesPassagesEnAttente.map(p => {
			const ticket = creerTicket(ui, p, { personnel: true, estimation: true });
			const inscripteur = estInscripteur(p, moi);
			if (inscripteur) {
				const lignes = lignesInvitations(ui.bloc.invitationsEmises, p.passageId);
				if (lignes.length) {
					const liste = e('ul', 'karaoke__etat-invitations');
					liste.setAttribute('aria-label', 'Invitations');
					for (const ligne of lignes) liste.append(e('li', '', ligne));
					ticket.querySelector('.mon-ticket__bas').append(liste);
				}
			}
			const retirer = bouton(inscripteur ? 'Me désinscrire' : 'Quitter ce Passage', () => desinscrire(p, retirer), 'bouton bouton--lien');
			retirer.setAttribute('data-passage-id', p.passageId); retirer.disabled = !ui.mutationsPermises;
			const envoi = [...ui.envois.values()].filter(e => e.commande.passageId === p.passageId).at(-1);
			if (envoi?.etat === 'en-cours') retirer.disabled = true;
			const commandes = e('div', 'karaoke__commandes'); commandes.append(retirer);
			const etat = e('p', '', texteEnvoi(envoi)); etat.setAttribute('role', 'status'); commandes.append(etat);
			if (ui.reessaiPossible(envoi)) commandes.append(bouton('Réessayer le même envoi', () => ui.reessayer(envoi.cle)));
			// Le lien de désinscription reste sur le ticket, avec l'encre du ticket.
			ticket.querySelector('.mon-ticket__bas').append(commandes); return ticket;
		});
		ui.remplacerListe(personnels, tickets.length ? tickets : [e('p', '', "Tu n'attends aucun Passage.")], titre);
		const idsEnAttente = new Set(ui.bloc.mesPassagesEnAttente.map(p => p.passageId));
		const lignesExpirees = (ui.bloc.invitationsEmises ?? [])
			.filter(i => i.etat === 'EXPIREE' && !idsEnAttente.has(i.passageId))
			.map(i => e('li', '', `Passage ${i.numero} · ${texteEtatInvitation(i)}`));
		expirees.replaceChildren(...lignesExpirees);
		expirees.hidden = !lignesExpirees.length;
		ui.remplacerListe(file, ui.bloc.prochainsPassages.map(p => { const li = e('li'); li.append(creerTicket(ui, p)); return li; }), ensuite);
		file.hidden = !ui.bloc.prochainsPassages.length;
		autres.textContent = texteAutresPassages(ui.bloc.nombreAutresPassages);
		autres.hidden = !ui.bloc.nombreAutresPassages;
		catalogue.rendre();
		annoncerInscription();
	};
	ui.surManche = () => {
		passagesConnus = null; passageAnnonce = null; inscriptionsEnvoyees.clear();
		votes.reinitialiser();
		scene.reinitialiser();
		catalogue.reinitialiser(); invalidation.textContent = '';
	};
	ui.surDestruction = () => { clearInterval(horloge); catalogue.detruire(); };
	return {
		afficher(vue, origine) {
			scene.actualiserPilotage(vue.soiree?.pilotage);
			ui.afficher(vue, origine);
		},
		demonter: ui.demonter,
	};
}
