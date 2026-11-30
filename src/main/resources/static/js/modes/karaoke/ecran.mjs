import { creerInterface, creerTicket, creerUuid, texteAutresPassages } from './commun.mjs';
import { creerCycleLecture } from './cycle-lecture.mjs';
import { fichierParUrl } from './fichiers.mjs';
import { determinerLignes, fenetreParoles, positionChronologique } from './paroles.mjs';
import { enumererInterpretes, formaterTempsRestant, passageActif, teintePassage, libelleEtatTicketPublic } from './presentation.mjs';
import { delaiVoteRestant, formaterMoyenne, formaterNombreVotes, votesVisiblesSalle } from './vote.mjs';
import { creerAppelSalle, creerVoteSalle, voteAuCentre } from '../passage/salle.mjs';

const designations = new WeakMap();
const CLE_FICHIER = 'croustyquizz:fichier-karaoke';

export function monter(zones, contexte) {
	const document = zones.principale.ownerDocument;
	const navigateur = document.defaultView;
	return creerEcranKaraoke(zones, contexte, {
		document, performance: navigateur.performance,
		requestAnimationFrame: f => navigateur.requestAnimationFrame(f), cancelAnimationFrame: id => navigateur.cancelAnimationFrame(id),
	});
}

export function creerEcranKaraoke(zones, contexte, dependances) {
	const { document, requestAnimationFrame, cancelAnimationFrame } = dependances;
	const audio = contexte.audioSalle;
	const { lecteur, lecteurId } = audio;
	const designation = designations.get(audio) ?? { fichiers: null, aEteLectrice: false };
	designations.set(audio, designation);
	const ui = creerInterface(zones, contexte), { e, ecouter } = ui;
	const invitation = e('h2', 'karaoke__invitation'), prochain = e('div', 'karaoke__prochain');
	const paroles = e('div', 'karaoke__paroles');
	const appelSalle = creerAppelSalle(ui), voteSalle = creerVoteSalle(ui);
	ui.principale.append(appelSalle.element, voteSalle.element, invitation, prochain, paroles);
	const listeVotes = e('div', 'karaoke__bandeaux-vote');
	const bandeaux = new Map();
	listeVotes.hidden = true;
	const courantAffiche = e('div', 'karaoke__courant-salle');
	const titre = e('h2', '', 'Ensuite'), file = e('ol', 'rouleau'), autres = e('p');
	ui.laterale.append(listeVotes, courantAffiche, titre, file, autres);

	let cycle, requetes, ticketCourant, descriptionCourant, etiquetteCourant, blocAffiche, trame, versionParoles, lignes = [], indexAffiche;
	let votesChronometres = false, voteCentre = null;
	function signalerIncident({ etat, relaisEchoue, autreLecteur }) {
		audio.signalerIncidentManche?.(etat === 'erreur' || ui.bloc?.lecture?.etat === 'EN_ERREUR' ? 'CHANSON_ILLISIBLE' :
			relaisEchoue ? 'RELAIS_CHANSON_EN_ECHEC' : autreLecteur ? 'AUTRE_LECTEUR_CHANSON' : null);
	}
	const restauration = {
		memoriser(passageId, { nom, tailleOctets }, url) {
			try { document.defaultView.sessionStorage.setItem(CLE_FICHIER, JSON.stringify({ lecteurId, passageId, nom, tailleOctets, url })); }
			catch { /* Le stockage peut être indisponible. */ }
		},
		retrouver({ passageId, chanson }, fichiers) {
			let memoire;
			try { memoire = JSON.parse(document.defaultView.sessionStorage.getItem(CLE_FICHIER)); }
			catch { /* Le stockage peut être indisponible. */ }
			const libre = chanson.bibliotheque;
			const fichierLibre = libre ? fichierParUrl(libre.fichier, libre.tailleOctets) : null;
			if (memoire?.lecteurId !== lecteurId || memoire.passageId !== passageId) {
				return audio.etat().dossier === null ? fichierLibre : null;
			}
			const correspond = fichier => fichier.name === memoire.nom && fichier.size === memoire.tailleOctets;
			if (memoire.url) return fichierLibre?.url === memoire.url && correspond(fichierLibre) ? fichierLibre : null;
			const candidats = fichiers.filter(correspond);
			return candidats.length === 1 ? candidats[0] : null;
		},
		position(bloc, dureeMs) {
			return positionChronologique({ ...bloc.courant, maintenant: contexte.maintenantServeur(),
				enPause: bloc.etat === 'EN_PAUSE', dureeReferenceMs: dureeMs ?? bloc.paroles?.dureeMs ?? Infinity });
		},
		sonRefuse: () => audio.etat().sonRefuse,
	};
	function actualiserDossier({ fichiers, dossier, sonDebloque, sonRefuse } = audio.etat()) {
		if (ui.synchronisee && fichiers !== designation.fichiers) {
			designation.fichiers = fichiers;
			if (dossier === null && fichiers) {
				cycle.reprendreDossier({ fichiers, dossier, sonDebloque, aEteLectrice: designation.aEteLectrice });
				if (ui.bloc) cycle.surVue(ui.bloc);
			} else cycle.choisirDossier(fichiers);
		}
		if (sonDebloque && !cycle.etat().sonDebloque) void cycle.debloquer({ attendreVue: () => !ui.synchronisee });
		else if (sonRefuse && ui.synchronisee && ui.bloc && ['sans-dossier', 'son-bloque'].includes(cycle.etat().etat)) {
			cycle.surVue(ui.bloc);
		}
	}
	function monterCycle() {
		requetes = new AbortController();
		const signal = requetes.signal;
		cycle = creerCycleLecture({
			lecteur, lecteurId, restauration,
			surSonBloque: audio.signalerBlocage,
			attendreDisparitionLecteur: audio.attendreDisparitionLecteur,
			peutDesigner: () => ui.synchronisee,
			envoyer(methode, chemin, corps) {
				if (chemin === '/lecteur') audio.memoriserDesignation?.();
				return contexte.envoyer(methode, `${ui.racine()}${chemin}`, corps,
					{ entetes: { 'Idempotency-Key': creerUuid() }, signal, annoncer: false });
			},
			surEtat(etat) {
				designation.aEteLectrice = etat.aEteLectrice;
				signalerIncident(etat);
			},
		});
		const dossier = audio.etat();
		if (dossier.fichiers !== null) {
			cycle.reprendreDossier({ ...dossier, aEteLectrice: designation.aEteLectrice || dossier.fichiers !== designation.fichiers });
			designation.fichiers = dossier.fichiers;
		}
	}
	function detruireCycle() {
		requetes.abort();
		cycle.detruire();
		audio.signalerIncidentManche?.(null);
	}
	monterCycle();
	const retirerAudio = audio.surChangement(actualiserDossier);
	ui.surManche = precedent => {
		if (!precedent) return;
		detruireCycle();
		monterCycle();
		ticketCourant = descriptionCourant = etiquetteCourant = undefined;
		bandeaux.clear();
	};
	function creerBandeau(id) {
		const bandeau = e('article', 'bandeau-vote');
		bandeau.setAttribute('data-passage-id', id);
		const numero = e('div', 'bandeau-vote__numero');
		const corps = e('div', 'bandeau-vote__corps');
		const chanson = e('p', 'bandeau-vote__chanson'), interpretes = e('p');
		const invitationVote = e('p', '', 'Note ce Passage sur ta Manette');
		const donnees = e('div', 'bandeau-vote__donnees');
		const moyenne = e('p', 'bandeau-vote__moyenne');
		const nombre = e('p', 'bandeau-vote__nombre'), temps = e('p');
		donnees.append(moyenne, nombre, temps);
		corps.append(chanson, interpretes, invitationVote, donnees);
		bandeau.append(numero, corps);
		return { bandeau, numero, chanson, interpretes, invitationVote, moyenne, nombre, temps };
	}
	function rendreVotes(bloc, maintenant) {
		// Le vote montré au centre (#278) ne se répète pas dans la colonne.
		const visibles = votesVisiblesSalle(bloc, maintenant).filter(vote => vote.passageId !== voteCentre?.passageId);
		const pause = bloc.etat === 'EN_PAUSE';
		votesChronometres = false;
		if (voteCentre) {
			voteSalle.decompter(voteCentre, { enPause: pause, maintenant });
			votesChronometres = !pause && delaiVoteRestant(voteCentre, maintenant, pause) > 0;
		}
		for (const id of bandeaux.keys()) {
			if (!visibles.some(vote => vote.passageId === id)) bandeaux.delete(id);
		}
		const ordre = visibles.map(vote => {
			const fiche = bandeaux.get(vote.passageId) ?? creerBandeau(vote.passageId);
			const ouvert = vote.etat === 'OUVERT';
			if (fiche.vote !== vote) {
				fiche.vote = vote;
				bandeaux.set(vote.passageId, fiche);
				fiche.bandeau.style.setProperty('--teinte', `var(--${teintePassage(vote.numero)})`);
				fiche.numero.textContent = vote.numero;
				fiche.chanson.textContent = vote.chanson.titre;
				fiche.interpretes.textContent = enumererInterpretes(vote.interpretes);
				fiche.invitationVote.hidden = fiche.temps.hidden = !ouvert;
				fiche.moyenne.hidden = ouvert || vote.moyenneDixiemes == null;
				fiche.moyenne.textContent = fiche.moyenne.hidden ? '' : formaterMoyenne(vote.moyenneDixiemes);
				fiche.nombre.textContent = formaterNombreVotes(vote.nombreVotes);
				if (!ouvert) fiche.temps.textContent = '';
			}
			if (ouvert) {
				const restant = delaiVoteRestant(vote, maintenant, pause);
				const texte = (pause ? 'Pause · ' : '') + formaterTempsRestant(restant);
				if (fiche.temps.textContent !== texte) fiche.temps.textContent = texte;
				votesChronometres ||= !pause && restant > 0;
			} else votesChronometres ||= vote.suivantDemarre;
			return fiche.bandeau;
		});
		listeVotes.hidden = ordre.length === 0;
		if (ordre.length !== listeVotes.childElementCount || ordre.some((bandeau, i) => listeVotes.children[i] !== bandeau)) {
			listeVotes.replaceChildren(...ordre);
		}
	}
	function rendreCourant(courant, origine) {
		const description = courant ? JSON.stringify([courant.passageId, courant.numero, courant.chanson.titre,
			courant.chanson.artiste, courant.interpretes.map(i => i.pseudo), Boolean(courant.prioritaire)]) : null;
		if (description !== descriptionCourant) {
			descriptionCourant = description;
			courantAffiche.hidden = !courant;
			if (!courant) {
				courantAffiche.replaceChildren();
				ticketCourant = etiquetteCourant = undefined;
				return;
			}
			const memePassage = ticketCourant?.getAttribute('data-passage-id') === courant.passageId;
			ticketCourant = creerTicket(ui, courant, { courant: true });
			ticketCourant.classList.add('ticket--detache');
			if (memePassage || origine?.source !== 'evenement') ticketCourant.classList.add('ticket--immobile');
			etiquetteCourant = ticketCourant.querySelector('.karaoke__etat-ticket');
			courantAffiche.replaceChildren(ticketCourant);
		}
		if (origine?.source === 'capture') ticketCourant?.classList.add('ticket--immobile');
		if (etiquetteCourant) {
			const libelle = libelleEtatTicketPublic(courant);
			if (etiquetteCourant.textContent !== libelle) etiquetteCourant.textContent = libelle;
		}
	}
	function rendreParoles(bloc) {
		const { courant, lecture } = bloc;
		if (!bloc.paroles || paroles.hidden) return;
		if (versionParoles !== bloc.paroles.parolesId) {
			versionParoles = bloc.paroles.parolesId;
			lignes = bloc.paroles.lignes.filter(ligne => ligne.texte.trim());
			indexAffiche = undefined;
		}
		const etat = cycle.etat(), maintenant = contexte.maintenantServeur();
		const joue = etat.etat === 'lecture' || etat.etat === 'pause';
		const dureeReferenceMs = joue && etat.dureeMs > 0 ? etat.dureeMs : bloc.paroles.dureeMs;
		const position = joue ? Math.min(lecteur.position(), dureeReferenceMs) : positionChronologique({
			...courant, maintenant, enPause: bloc.etat === 'EN_PAUSE', dureeReferenceMs,
		});
		const { indexEnCours, avantPremiere } = determinerLignes(lignes, position, lecture?.decalageMs ?? 0);
		paroles.style.setProperty('--teinte-passage', `var(--${teintePassage(courant.numero)})`);
		if (indexEnCours === indexAffiche) return;
		indexAffiche = indexEnCours;
		// Une ligne chantée longue laisse moins de voisines, pour que la zone principale ne déborde pas (#276).
		const { debut, fin, longueur } = fenetreParoles(lignes, indexEnCours, avantPremiere);
		const enCours = `paroles__ligne paroles__ligne--en-cours paroles__chante${longueur === 'tres-longue' ? ' paroles__ligne--longue' : ''}`;
		paroles.replaceChildren(...lignes.slice(debut, fin).map((ligne, i) => e('p',
			debut + i === indexEnCours ? enCours : 'paroles__ligne', ligne.texte)));
	}
	function actualiserTemps() {
		const bloc = ui.bloc;
		if (!bloc) return;
		const maintenant = contexte.maintenantServeur();
		rendreVotes(bloc, maintenant);
		if (!passageActif(bloc.courant)) return;
		if (!appelSalle.element.hidden) appelSalle.decompter(bloc.courant, { maintenant, enPause: bloc.etat === 'EN_PAUSE' });
		rendreParoles(bloc);
	}
	function animer() {
		trame = undefined;
		actualiserTemps();
		planifier();
	}
	function planifier() {
		const animee = !document.hidden && (passageActif(ui.bloc?.courant) || votesChronometres);
		if (animee && trame === undefined) trame = requestAnimationFrame(animer);
		if (!animee && trame !== undefined) {
			cancelAnimationFrame(trame);
			trame = undefined;
		}
	}
	ecouter(document, 'visibilitychange', () => { if (!document.hidden) actualiserTemps(); planifier(); });
	ui.surRendu = origine => {
		const bloc = ui.bloc;
		if (!bloc) return;
		const { courant, prochainsPassages: passages, lecture } = bloc;
		const actif = passageActif(courant), appel = actif?.etat === 'APPELE', pause = bloc.etat === 'EN_PAUSE';
		if (origine || blocAffiche !== bloc) {
			blocAffiche = bloc;
			const sonDeManche = Boolean(actif && !appel);
			if (sonDeManche) void contexte.signalerSonDeManche(true);
			cycle.surVue(bloc, origine);
			if (!sonDeManche) void contexte.signalerSonDeManche(false);
		}
		actualiserDossier();
		cycle.actualiserRelais();
		signalerIncident(cycle.etat());
		const enErreur = lecture?.etat === 'EN_ERREUR';
		// Pendant le vote (#278), sans Passage en scène, la zone principale montre le vote ; le Passage suivant attend.
		voteCentre = voteAuCentre(bloc.votes, actif);
		const chansonVote = voteCentre?.chanson;
		voteSalle.rendre(voteCentre, { enPause: pause, maintenant: contexte.maintenantServeur(),
			contenu: chansonVote ? [chansonVote.titre, chansonVote.artiste].filter(Boolean).join(' · ') : '' });
		if (voteCentre) invitation.textContent = '';
		else if (!actif) invitation.textContent = passages.length ? 'Prépare-toi.' : 'Choisis ta Chanson sur ta Manette.';
		else if (enErreur) invitation.textContent = 'Un instant…';
		else if (appel) invitation.textContent = '';
		else invitation.textContent = pause ? 'Pause' : '';
		invitation.hidden = !invitation.textContent;
		prochain.hidden = Boolean(actif) || Boolean(voteCentre) || !passages.length;
		prochain.replaceChildren(...(prochain.hidden ? [] : [creerTicket(ui, passages[0])]));
		// À l'appel (#277), la zone principale nomme les Interprètes et la Chanson ; le temps passe en second.
		const chanson = actif?.chanson;
		appelSalle.rendre(appel && !enErreur ? actif : null, { enPause: pause, maintenant: contexte.maintenantServeur(),
			contenu: chanson ? [chanson.titre, chanson.artiste].filter(Boolean).join(' · ') : '' });
		paroles.hidden = !actif || appel || enErreur || !bloc.paroles;
		// Crédit exigé par la licence d'une Chanson de la Bibliothèque de base, pendant tout son Passage : la coquille
		// l'affiche dans le pied à la place de celui de la Musique d'attente (ADR 0011).
		const libre = actif && !appel && actif.chanson.origine === 'BIBLIOTHEQUE' ? actif.chanson.bibliotheque : null;
		contexte.crediterSonDeManche(libre ? { nature: 'Chanson', titre: actif.chanson.titre, artiste: actif.chanson.artiste,
			licence: libre.licence } : null);
		if (paroles.hidden) {
			paroles.replaceChildren();
			versionParoles = indexAffiche = undefined;
		}

		rendreCourant(courant, origine);
		// Dans la colonne, un bandeau de vote prend la place d'un ticket ; deux bandeaux prennent celle du rouleau,
		// résumé par « et N autres », pour garder le talon entier.
		const enTete = actif || voteCentre ? passages : passages.slice(1);
		const bandeauxColonne = votesVisiblesSalle(bloc, contexte.maintenantServeur()).filter(vote => vote !== voteCentre).length;
		const suivants = enTete.slice(0, [3, 2][bandeauxColonne] ?? 0);
		file.hidden = !suivants.length; titre.hidden = !suivants.length && !bloc.nombreAutresPassages;
		file.replaceChildren(...suivants.map(p => { const li = e('li'); li.append(creerTicket(ui, p)); return li; }));
		const nombreAutres = bloc.nombreAutresPassages + enTete.length - suivants.length;
		autres.hidden = !nombreAutres;
		autres.textContent = texteAutresPassages(nombreAutres);
		actualiserTemps();
		planifier();
	};
	ui.surDestruction = () => {
		if (trame !== undefined) cancelAnimationFrame(trame);
		retirerAudio();
		detruireCycle();
		contexte.crediterSonDeManche(null);
		void contexte.signalerSonDeManche(false);
	};
	return { afficher: ui.afficher, demonter: ui.demonter };
}
