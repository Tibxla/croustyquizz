// Règles d'affichage des Passages à plusieurs (#135), sans DOM : testées par node --test.
import { enumererInterpretes } from './presentation.mjs';

const ETATS = { EN_ATTENTE: 'pas encore répondu', ACCEPTEE: 'a accepté', REFUSEE: 'a refusé', EXPIREE: 'sans réponse' };

/** L'inscripteur est le premier Interprète du Passage. */
export const estInscripteur = (passage, joueurId) => passage.interpretes[0]?.joueurId === joueurId;

/** Une ligne par Invitation émise pour ce Passage, dans l'ordre d'émission. */
export function lignesInvitations(invitationsEmises, passageId) {
	return (invitationsEmises ?? []).filter(i => i.passageId === passageId).map(texteEtatInvitation);
}

export function texteEtatInvitation(invitation) {
	return `${invitation.invite.pseudo} : ${ETATS[invitation.etat] ?? invitation.etat}`;
}

/** Texte de confirmation de la désinscription, qui nomme les autres Interprètes (#139). */
export function texteDesinscription(passage, joueurId) {
	const titre = `ton Passage ${passage.numero} · ${passage.chanson.titre}`;
	const autres = passage.interpretes.filter(i => i.joueurId !== joueurId);
	if (!estInscripteur(passage, joueurId)) {
		return `Quitter ${titre} ? Il reste dans la File pour ${enumererInterpretes(autres)}.`;
	}
	if (!autres.length) return `Retirer ${titre} ?`;
	return `Retirer ${titre} ? ${enumererInterpretes(autres)} ${autres.length > 1 ? 'perdent' : 'perd'} aussi ce Passage.`;
}

export function texteInvitation(invitation, verbe = 'chanter') {
	const avec = invitation.interpretes.filter(i => i.joueurId !== invitation.inscrivant.joueurId);
	return `${invitation.inscrivant.pseudo} t'invite à ${verbe}${avec.length ? `, avec ${enumererInterpretes(avec)}` : ''}.`;
}
