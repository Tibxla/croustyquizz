import { enumererInterpretes, formaterMoyenne, formaterNombreVotes } from '../../vue-commune.mjs';

const DELAI_MAX_NAVIGATEUR_MS = 2_147_483_647;

export function installerVotesPublics(ui, zone, liste, maintenantServeur, voteAfficheAuCentre = () => null) {
	let minuteur;
	function afficher() {
		clearTimeout(minuteur);
		const { votes, configurationInterface } = ui.bloc;
		const maintenant = maintenantServeur();
		const voteCentre = voteAfficheAuCentre();
		let prochaineEcheance = Infinity;
		const lignes = [];
		for (const vote of votes) {
			if (vote === voteCentre) continue;
			const ouvert = vote.etat === 'OUVERT';
			if (!ouvert && vote.suivantDemarre) {
				const echeance = Date.parse(vote.clotureLe) + configurationInterface.dureeAffichageMoyenneMs;
				if (echeance <= maintenant) continue;
				prochaineEcheance = Math.min(prochaineEcheance, echeance);
			}
			const etat = ouvert ? 'Vote ouvert' : 'Vote clos';
			const ligne = ui.e('li', '', `${enumererInterpretes(vote.interpretes)} · ${formaterNombreVotes(vote.nombreVotes)} · ${etat}`);
			if (!ouvert && vote.moyenneDixiemes != null) {
				ligne.append(ui.e('span', '', ' · '), ui.e('strong', '', formaterMoyenne(vote.moyenneDixiemes)));
			}
			if (vote.voix) {
				const detail = vote.voix.map(({ interprete, nombreVoix }) => `${interprete.pseudo} ${nombreVoix}`).join(', ');
				ligne.append(ui.e('span', '', ` · ${detail}`));
			}
			lignes.push(ligne);
		}
		liste.replaceChildren(...lignes);
		zone.hidden = lignes.length === 0;
		if (Number.isFinite(prochaineEcheance)) {
			minuteur = setTimeout(afficher, Math.min(prochaineEcheance - maintenant, DELAI_MAX_NAVIGATEUR_MS));
		}
	}
	return { afficher, demonter: () => clearTimeout(minuteur) };
}
