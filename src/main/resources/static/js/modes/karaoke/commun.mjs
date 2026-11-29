import { ouvrirDialogue } from '../../dialogue.mjs';
import { creerMachineEnvoi, exigeCapture, peutReessayer } from './envois.mjs';
import { creerMachineRecherche } from './recherche.mjs';
import { teintePassage, formaterDuree, formaterAttente, etatInscription, libelleEtatTicketPublic,
	decomposerEnumerationInterpretes, enumererInterpretes, libelleParoles, musiqueIncluse } from './presentation.mjs';
import { creerUuid } from '../../uuid.mjs';

// Réexport pour les modules du Karaoké qui l'importent d'ici.
export { creerUuid };

function cibleAccord(bloc, joueurId, passageId) {
	const courant = bloc.courant;
	if (courant?.passageId === passageId && courant.etat === 'APPELE'
		&& courant.interpretes.some(i => i.joueurId === joueurId)) return courant;
	return bloc.mesPassagesEnAttente.find(p => p.passageId === passageId);
}

export const texteAutresPassages = n => (n ? `et ${n} ${n > 1 ? 'autres' : 'autre'}` : '');

const styles = new WeakMap();

// Ce qu'un envoi accepté a enregistré (#279). Quand la vue change d'elle-même (Passage appelé, File réordonnée,
// ticket retiré), le reçu se tait : la vue suffit.
function texteRecu({ type, chemin = '', corps, acteurType, chansonId, passageId }) {
	switch (type) {
		case 'VOTER': return chemin.endsWith('/meilleur-interprete') ? 'Choix envoyé.' : 'Note envoyée.';
		case 'REPONDRE_INVITATION': return corps?.reponse === 'ACCEPTER' ? 'C’est noté : tu es dans ce Passage.' : 'Invitation refusée.';
		case 'MARQUER_DEBUT': case 'CORRIGER_CALAGE': return 'Paroles recalées.';
		case 'INSCRIRE_FREESTYLE': return 'C’est noté.';
		case 'PILOTER': case 'APPELER': case 'CONFIRMER_PRESENCE': case 'REPRENDRE_EN_PAROLES_SEULES': return '';
	}
	if (chemin.endsWith('/limite')) return 'Limite enregistrée.';
	if (acteurType === 'JOUEUR' && chansonId && !passageId) return 'C’est noté.';
	return '';
}

// Un bouton inactif reste focalisable : aria-disabled plutôt que disabled, et une garde dans son gestionnaire.
export function marquerInactif(bouton, inactif) {
	if (inactif) bouton.setAttribute('aria-disabled', 'true');
	else bouton.removeAttribute('aria-disabled');
}
export const estInactif = bouton => bouton.getAttribute('aria-disabled') === 'true';

export function texteEnvoi(e) {
	if (!e) return '';
	if (e.etat === 'en-cours') return 'Envoi en cours…';
	if (e.etat === 'accepte') return texteRecu(e.commande ?? {});
	if (e.etat === 'inconnu') return 'Confirmation à vérifier.';
	return e.detail ?? (e.etat === 'indisponible' ? 'Service indisponible.' : 'Envoi refusé.');
}

// Adaptateur commun aux trois modules : cycle de vie, connexion, reçus et DOM sûr.
export function creerInterface(zones, contexte, { mode = 'karaoke' } = {}) {
	const document = zones.principale.ownerDocument;
	const ecouteurs = [], dialogues = new Set();
	let detruite = false, machine, quitter, bloc, joueurs = [], rendue = false, etatConnexion = 'synchronisation';
	let captures = 0, attendCapture = false, csrfInvalide = false, ordre = 0, commandeEnPreparation, suspendre = false;
	const envois = new Map();
	function e(tag, classe = '', texte) {
		const element = document.createElement(tag); element.className = classe;
		if (texte !== undefined) element.textContent = texte;
		return element;
	}
	function ecouter(element, type, rappel) { element.addEventListener(type, rappel); ecouteurs.push([element, type, rappel]); }
	function bouton(texte, rappel, classe = 'bouton') {
		const b = e('button', classe, texte); b.type = 'button'; ecouter(b, 'click', rappel); return b;
	}
	const feuilles = styles.get(document) ?? new Map();
	styles.set(document, feuilles);
	let feuille = feuilles.get(mode);
	if (!feuille) {
		const lien = e('link');
		lien.setAttribute('rel', 'stylesheet');
		lien.setAttribute('href', `/css/${mode}.css`);
		lien.setAttribute('data-mode', mode);
		document.head.append(lien);
		feuille = { lien, nombre: 0 };
		feuilles.set(mode, feuille);
	}
	feuille.nombre++;
	const classe = mode === 'karaoke' ? mode : `karaoke ${mode}`;
	const principale = e('section', classe), laterale = zones.laterale ? e('section', classe) : null;
	zones.principale.replaceChildren(principale); if (laterale) zones.laterale.replaceChildren(laterale);
	// La coupure s'annonce une seule fois, par le bandeau de la coquille (#279).
	function rendre(origine) {
		if (detruite || suspendre) return;
		for (const d of [...dialogues]) {
			if (d.valide && !d.valide()) {
				d.fermer(); ui.messageInvalidation();
			} else if (d.confirmer) d.confirmer.disabled = !d.confirmationPermise();
		}
		ui.surRendu(origine);
		// Les listes réécrites ne gardent pas leurs anciens écouteurs en mémoire.
		for (let i = ecouteurs.length - 1; i >= 0; i--) if (!ecouteurs[i][0].isConnected) {
			const [element, type, rappel] = ecouteurs.splice(i, 1)[0]; element.removeEventListener(type, rappel);
		}
	}
	function creerMachine() {
		// Le module affiche son propre statut près de l'action : la coquille ne l'annonce pas une seconde fois.
		return creerMachineEnvoi({ envoyer: (methode, chemin, corps, options) =>
			contexte.envoyer(methode, chemin, corps, { ...options, annoncer: false }), creerUuid,
			programmerDelai: (f, ms) => setTimeout(f, ms), annulerDelai: clearTimeout,
			delaiConfirmationMs: bloc.configurationInterface?.delaiConfirmationNavigateurMs ?? 10000,
			resynchroniser: () => contexte.resynchroniser(),
			surEtat(etat) {
				const precedent = envois.get(etat.cle);
				const fiche = { ...(precedent ?? commandeEnPreparation), ...etat };
				fiche.reessaiEnCours = etat.etat === 'en-cours' && (peutReessayer(precedent) || Boolean(precedent?.reessaiEnCours));
				if (exigeCapture(etat) && precedent?.etat !== etat.etat) { fiche.captureRequise = captures + 1; attendCapture = true; }
				if (etat.code === 'CSRF_INVALIDE') csrfInvalide = true;
				envois.set(etat.cle, fiche); rendre();
			},
		});
	}
	const ui = {
		document, principale, laterale, e, bouton, ecouter, envois, contexte,
		surRendu() {}, surManche() {}, surDestruction() {}, messageInvalidation() {},
		// Appelé à l'appel du Joueur (#277), avant la fermeture des dialogues : le module annule ce qui en ouvrirait un.
		avantAppel() {},
		get bloc() { return bloc; },
		// Joueurs présents de la Soirée, partie commune de la vue : la Manette y choisit ses invités (#138).
		get joueurs() { return joueurs; },
		get synchronisee() { return etatConnexion === 'synchronisee' && rendue; },
		get mutationsPermises() { return ui.synchronisee && !attendCapture && !csrfInvalide; },
		get csrfInvalide() { return csrfInvalide; },
		rendre,
		racine: () => `/api/soirees/${encodeURIComponent(contexte.soireeId)}/manches/${encodeURIComponent(bloc.mancheId)}`,
		inscription: chansonId => machine?.retrouverInscription(bloc.mancheId, chansonId),
		envoiInscription: chansonId => [...envois.values()].filter(e => e.commande.chansonId === chansonId && !e.commande.passageId).at(-1),
		capacite(commande) {
			if (!bloc) return false;
			switch (commande.type) {
				case 'SUGGERER_CHANSON':
				case 'RETIRER_SUGGESTION_CHANSON':
				case 'DEFINIR_FAVORI_CHANSON': return bloc.peutRechercher;
				case 'ACCORD_ENREGISTREMENT': {
					const passage = cibleAccord(bloc, contexte.acteur.identifiant, commande.passageId);
					// L'interdiction bloque un nouvel accord, jamais le retrait d'un accord suspendu.
					return (bloc.enregistrementAutorise !== false || commande.corps.accord === false)
						&& passage?.numeroModification === commande.corps.numeroModification;
				}
				case 'VOTER': return (bloc.votes ?? []).some(vote => vote.passageId === commande.passageId && vote.peutVoter);
				case 'REPONDRE_INVITATION':
					return (bloc.invitationsRecues ?? []).some(i => i.passage.passageId === commande.passageId);
				case 'CONFIRMER_PRESENCE':
					return bloc.peutConfirmerPresence && commande.passageId === bloc.courant?.passageId;
				case 'APPELER': return bloc.peutAppeler && bloc.passagesEnAttente.some(p => p.position === 1 && p.passageId === commande.passageId);
				case 'MARQUER_DEBUT':
				case 'CORRIGER_CALAGE': return bloc.peutCaler;
				case 'REPRENDRE_EN_PAROLES_SEULES': return bloc.peutReprendreEnParolesSeules;
				case 'PILOTER':
					switch (commande.corps.action) {
						case 'METTRE_EN_PAUSE': return bloc.etat === 'EN_COURS';
						case 'REPRENDRE': return bloc.peutReprendre ?? (mode === 'freestyle' && bloc.etat === 'EN_PAUSE');
						case 'PASSER_ETAPE': return bloc.peutPasser;
						case 'TERMINER': return true;
						default: return false;
					}
			}
			if (commande.acteurType === 'JOUEUR') return commande.passageId ?
				bloc.mesPassagesEnAttente.some(p => p.passageId === commande.passageId) : bloc.peutInscrire;
			return commande.chemin.endsWith('/limite') ? bloc.peutReglerLimite : bloc.peutGererFile;
		},
		commande(commande) {
			if (!ui.mutationsPermises || !ui.capacite(commande)) return null;
			commandeEnPreparation = { commande, ordre: ++ordre };
			const resultat = machine.envoyerCommande(commande); commandeEnPreparation = null; return resultat;
		},
		reessaiPossible(fiche) { return Boolean(fiche && peutReessayer(fiche) && ui.mutationsPermises &&
			captures >= (fiche.captureRequise ?? 0) && ui.capacite(fiche.commande)); },
		reessayer(cle) { if (ui.reessaiPossible(envois.get(cle))) machine.reessayer(cle); },
		dernierEnvoi(filtre) { return [...envois.values()].filter(filtre).sort((a, b) => b.ordre - a.ordre)[0]; },
		dernierEchec(filtre) { return ui.dernierEnvoi(e => filtre(e) && (['refuse', 'inconnu', 'indisponible'].includes(e.etat) || e.reessaiEnCours)); },
		dialogue({ titre, declencheur, valide, fermer = () => {}, confirmation }) {
			const dialog = e('dialog', 'dialogue');
			const titreElement = e('h3', '', titre); titreElement.id = `karaoke-dialogue-${++ordre}`;
			dialog.setAttribute('aria-labelledby', titreElement.id); dialog.setAttribute('tabindex', '-1');
			const contenu = e('div', 'karaoke__fiche');
			// Une confirmation se ferme par « Annuler », une fiche par « Fermer » (#279).
			const annuler = bouton(confirmation ? 'Annuler' : 'Fermer', () => dialog.close());
			const d = { element: dialog, contenu, annuler, valide, fermer: () => { if (dialog.open) dialog.close(); terminer(); } };
			let pied = annuler;
			if (confirmation) {
				d.confirmationPermise = confirmation.permise;
				// Le bouton dit l'action et porte le citron ; « Annuler » est à côté, avec le focus initial (M3).
				d.confirmer = bouton(confirmation.libelle, () => {
					if ((valide && !valide()) || !confirmation.permise()) return;
					d.fermer(); confirmation.executer();
				}, 'bouton bouton--action');
				d.confirmer.disabled = !confirmation.permise();
				annuler.setAttribute('autofocus', '');
				pied = e('div', 'dialogue__actions');
				pied.append(annuler, d.confirmer);
			}
			function terminer() {
				if (!dialogues.delete(d)) return;
				fermer(); dialog.remove();
				// Déclencheur connecté : ouvrirDialogue lui rend le focus. Sinon, son équivalent redessiné.
				if (d.sansRetour || declencheur?.isConnected) return;
				const id = declencheur?.getAttribute('data-chanson-id');
				const equivalent = id == null ? null : [principale, laterale].filter(Boolean)
					.flatMap(zone => Array.from(zone.querySelectorAll('[data-chanson-id]')))
					.find(e => e.getAttribute('data-chanson-id') === id);
				(equivalent ?? principale.querySelector('input') ?? principale.querySelector('h2'))?.focus();
			}
			dialog.append(titreElement, contenu, pied); principale.append(dialog);
			dialogues.add(d); ecouter(dialog, 'close', terminer);
			const ouverture = ouvrirDialogue(dialog, declencheur);
			d.oublierDeclencheur = () => { d.sansRetour = true; ouverture?.oublierDeclencheur(); };
			return d;
		},
		// À l'appel du Joueur (#277) : les dialogues se ferment sans rendre le focus, la page le place elle-même.
		fermerDialogues() {
			for (const d of [...dialogues]) { d.oublierDeclencheur(); d.fermer(); }
		},
		remplacerListe(liste, enfants, titre) {
			const actif = document.activeElement, avaitFocus = liste.contains(actif);
			const attributs = ['data-passage-id', 'data-chanson-id', 'data-suggestion-id'];
			const attribut = attributs.find(nom => actif?.getAttribute(nom) != null);
			const id = attribut && actif.getAttribute(attribut);
			const action = actif?.getAttribute('data-action') ?? null;
			liste.replaceChildren(...enfants);
			if (!avaitFocus) return;
			if (actif.isConnected && !actif.hidden && !actif.disabled) {
				actif.focus();
				return;
			}
			const elements = attribut ? Array.from(liste.querySelectorAll(`[${attribut}]`)).filter(e => !e.hidden) : [];
			let cible = elements.find(e => e.tagName === actif.tagName
				&& e.getAttribute(attribut) === id
				&& e.getAttribute('data-action') === action);
			if (cible?.disabled) {
				const commande = cible;
				cible = elements.find(e => e.tagName === 'ARTICLE' && e.contains(commande));
			}
			// Le ticket garde le focus pendant l’envoi, sans ajouter d’arrêt à la tabulation.
			if (cible?.tagName === 'ARTICLE') cible.tabIndex = -1;
			(cible ?? titre)?.focus();
		},
		afficher(vue, origine) {
			if (detruite) return;
			suspendre = true;
			try {
				if (vue[mode].mancheId !== bloc?.mancheId) {
					const confirmationInvalidee = [...dialogues].some(d => d.valide);
					machine?.detruire(); envois.clear(); attendCapture = false;
					for (const d of [...dialogues]) d.fermer();
					const blocPrecedent = bloc;
					bloc = vue[mode]; machine = creerMachine(); ui.surManche(blocPrecedent);
					if (confirmationInvalidee) ui.messageInvalidation();
				} else bloc = vue[mode];
				joueurs = vue.joueurs ?? [];
				rendue = true;
				if (origine?.source === 'capture') { captures++; attendCapture = false; }
				const personnels = bloc.mesPassagesEnAttente ?? [];
				const visibles = [...envois.values()].filter(e => e.commande.acteurType === 'JOUEUR' && e.commande.chansonId &&
					personnels.some(p => p.chanson.chansonId === e.commande.chansonId)).map(e => e.cle);
				for (const cle of machine.reconcilier(visibles)) envois.delete(cle);
				for (const [cle, e] of envois) {
					const { acteurType, passageId, type } = e.commande;
					if (acteurType !== 'JOUEUR' || !passageId) continue;
					// Une réponse acceptée fait passer l'Invitation dans « Tes Passages » : son reçu reste visible.
					const invite = type === 'REPONDRE_INVITATION'
						&& (bloc.invitationsRecues ?? []).some(i => i.passage.passageId === passageId);
					const visible = type === 'VOTER' ? voteAttendUnRecu(bloc, passageId, e.etat)
						: type === 'CONFIRMER_PRESENCE' ? bloc.courant?.passageId === passageId
						: type === 'ACCORD_ENREGISTREMENT' ? Boolean(cibleAccord(bloc, contexte.acteur.identifiant, passageId))
							: invite || personnels.some(p => p.passageId === passageId);
					// Affiché à la réception, le refus définitif d'un accord cède la place à la nouvelle vue.
					const refusAccord = type === 'ACCORD_ENREGISTREMENT' && e.etat === 'refuse'
						&& e.code !== 'CSRF_INVALIDE' && !peutReessayer(e);
					if (!visible || refusAccord) { machine.oublier(cle); envois.delete(cle); }
				}
			} finally { suspendre = false; }
			rendre(origine);
		},
		demonter() {
			if (detruite) return;
			detruite = true; machine?.detruire(); quitter?.(); ui.surDestruction();
			for (const d of [...dialogues]) d.fermer();
			for (const [element, type, rappel] of ecouteurs) element.removeEventListener(type, rappel);
			ecouteurs.length = 0; envois.clear();
			if (--feuille.nombre === 0) { feuille.lien.remove(); feuilles.delete(mode); }
			for (const zone of Object.values(zones)) zone.replaceChildren();
		},
	};
	quitter = contexte.surEtatConnexion(etat => { etatConnexion = etat; rendre(); });
	return ui;
}

function voteAttendUnRecu(bloc, passageId, etatEnvoi) {
	const vote = bloc.votes?.find(vote => vote.passageId === passageId);
	// Le STOMP peut devancer le HTTP. Laisser arriver le reçu tant que son ticket est visible.
	// Une désignation du Freestyle (#74) s'enregistre dans monChoix, une note dans maNote.
	return vote && (etatEnvoi === 'en-cours' || (vote.etat === 'OUVERT' && vote.maNote == null && vote.monChoix == null));
}

// Jusqu'à quatre pseudos : chacun se tronque seul, aucun ne disparaît, et le ticket garde les noms complets
// dans son aria-label (#135).
function lignePseudos(e, classe, interpretes) {
	const ligne = e('p', classe);
	for (const { type, value } of decomposerEnumerationInterpretes(interpretes)) {
		const partie = e('span', type === 'element' ? 'karaoke__pseudo' : 'karaoke__separateur', value);
		if (type === 'element') partie.setAttribute('title', value);
		ligne.append(partie);
	}
	return ligne;
}

export function creerTicket(ui, passage, { personnel = false, courant = false, selectionner, estimation = false, details = false } = {}) {
	const { e } = ui;
	const teinte = teintePassage(passage.numero);
	const interpretes = passage.interpretes ?? [passage.interprete];
	const pseudos = enumererInterpretes(interpretes);
	const contenu = passage.chanson ?? passage.instrumentale;
	const artiste = passage.chanson?.artiste;
	const ticket = e(selectionner ? 'button' : 'article', personnel ? 'mon-ticket' : `ticket ticket--${teinte}`);
	ticket.style.setProperty('--teinte', `var(--${teinte})`);
	ticket.setAttribute('data-passage-id', passage.passageId);
	ticket.setAttribute('aria-label', `Passage ${passage.numero} · ${pseudos} · ${contenu.titre}${artiste ? ` · ${artiste}` : ''}${passage.prioritaire ? ' · Prioritaire' : ''}`);
	const haut = e(personnel ? 'div' : 'span', personnel ? 'mon-ticket__haut' : 'ticket__numero', personnel ? undefined : passage.numero);
	if (personnel) haut.append(e('span', 'mon-ticket__numero', passage.numero));
	if (personnel) haut.append(e('span', 'mon-ticket__etiquette', passage.prioritaire ? 'Prioritaire' : 'En attente'));
	const bas = e('div', personnel ? 'mon-ticket__bas' : 'ticket__corps');
	bas.append(lignePseudos(e, `${personnel ? 'mon-ticket__quoi' : 'ticket__qui'} karaoke__interpretes`, interpretes),
		e('p', personnel ? 'mon-ticket__quoi' : 'ticket__quoi', contenu.titre));
	if (artiste) bas.append(e('p', 'ticket__quoi', artiste));
	if ((personnel && !courant) || details) bas.append(e('p', 'karaoke__position', `Position ${passage.position}${passage.tour ? ` · Tour ${passage.tour}` : ''}`));
	if (details && passage.chanson) bas.append(e('p', 'chiffres', formaterDuree(passage.chanson.dureeMs)));
	if (estimation && passage.attente) bas.append(e('p', personnel ? 'mon-ticket__place' : 'karaoke__attente', formaterAttente(passage.attente, personnel)));
	if (passage.prioritaire && !personnel) bas.append(e('p', 'karaoke__priorite', 'Prioritaire'));
	if (courant && !personnel) bas.append(e('p', 'karaoke__etat-ticket', libelleEtatTicketPublic(passage)));
	ticket.append(haut, bas);
	if (selectionner) { ticket.type = 'button'; ticket.setAttribute('aria-pressed', 'false'); ui.ecouter(ticket, 'click', () => selectionner(passage.passageId)); }
	return ticket;
}

/** Au plus trois autres Joueurs présents, cochés sur la fiche de Chanson (#138). */
export const NOMBRE_INVITES_MAX = 3;

export function invitesPossibles(joueurs, moi) {
	return (joueurs ?? []).filter(joueur => joueur.id !== moi);
}

/** Cases des invités possibles, communes aux Modes à Passages (#138, #74). */
export function creerChoixInvites(ui, moi, { verbe = 'Chanter' } = {}) {
	const { e, ecouter } = ui;
	const element = e('div');
	const groupe = e('fieldset', 'karaoke__invites');
	const legende = e('legend', '', `${verbe} avec (trois au plus)`);
	const aide = e('p', 'champ__aide', 'Chaque Joueur coché reçoit une Invitation et choisit de te rejoindre.');
	groupe.append(legende, aide);
	const cases = new Map();
	const coches = () => [...cases.values()].filter(({ choix }) => choix.checked).map(({ choix }) => choix.value);
	// Une liste masquée garde ses cases pour plus tard, mais n'invite personne en silence.
	const choisis = () => (element.hidden ? [] : coches());
	function limiter() {
		const pleins = coches().length >= NOMBRE_INVITES_MAX;
		for (const { choix } of cases.values()) choix.disabled = pleins && !choix.checked;
	}
	function rendre({ vider = false, desactiver = false, masquer = false } = {}) {
		const candidats = invitesPossibles(ui.joueurs, moi);
		const presents = new Set(candidats.map(joueur => joueur.id));
		for (const [id, { ligne }] of cases) {
			if (presents.has(id)) continue;
			ligne.remove();
			cases.delete(id);
		}
		for (const joueur of candidats) {
			const existante = cases.get(joueur.id);
			if (existante) {
				if (existante.pseudo.textContent !== joueur.pseudo) existante.pseudo.textContent = joueur.pseudo;
				continue;
			}
			const ligne = e('label', 'karaoke__invite'), choix = e('input'), pseudo = e('span', '', joueur.pseudo);
			choix.type = 'checkbox'; choix.value = joueur.id;
			ligne.append(choix, pseudo);
			groupe.append(ligne);
			cases.set(joueur.id, { ligne, choix, pseudo });
			ecouter(choix, 'change', limiter);
		}
		if (vider) for (const { choix } of cases.values()) choix.checked = false;
		groupe.disabled = desactiver;
		element.hidden = masquer || !cases.size;
		if (!cases.size) groupe.remove();
		else if (!element.contains(groupe)) element.append(groupe);
		limiter();
	}
	return { element, rendre, choisis };
}

// Une Chanson qu'on ne peut pas chanter ici reste visible, grisée, avec la raison (#280).
const refusParoles = { NON_SYNCHRONISEES: 'Paroles non synchronisées : impossible de la chanter ici.',
	ABSENTES: 'Sans paroles : impossible de la chanter ici.', SANS_VOIX: 'Version instrumentale : impossible de la chanter ici.' };
const RESULTATS_PAR_PAGE = 10;
let ordreCartes = 0;

export function creerCatalogue(ui, parent, { inscrire = false, replie = false, surInscription = () => {} } = {}) {
	const { e, bouton, ecouter } = ui;
	const titre = e('h2', '', replie ? 'Catalogue des Chansons' : 'Catalogue'); titre.tabIndex = -1;
	const formulaire = e('form', inscrire ? 'champ' : 'recherche');
	const label = e('label', '', 'Titre ou artiste'), champ = e('input'); champ.id = `karaoke-recherche-${inscrire ? 'joueur' : 'animateur'}`;
	label.setAttribute('for', champ.id); champ.type = 'search';
	const aide = e('p', 'champ__aide', 'Cherche un titre ou un artiste.'); aide.id = `${champ.id}-aide`;
	const erreur = e('p', 'champ--erreur'); erreur.id = `${champ.id}-erreur`; erreur.hidden = true;
	champ.setAttribute('aria-describedby', `${aide.id} ${erreur.id}`);
	const chercher = bouton('Chercher', () => {}); chercher.type = 'submit';
	formulaire.append(label, champ, chercher, aide, erreur);
	const etatLecture = e('p'); etatLecture.setAttribute('role', 'status');
	const CONSULTATION = 'Consultation en cours…';
	const resultats = e(inscrire ? 'ul' : 'table', `karaoke__resultats${inscrire ? '' : ' resultats'}`);
	// Dix résultats d'abord sur la Manette, puis « Voir plus » : la liste a une fin visible (#280).
	let visibles = RESULTATS_PAR_PAGE;
	const voirPlus = bouton('Voir plus', () => { visibles += RESULTATS_PAR_PAGE; dessinerResultats(); }, 'bouton karaoke__voir-plus');
	voirPlus.hidden = true;
	if (replie) {
		// Rarement utile à l'Animateur : la Console le replie sous son titre (#282).
		const repli = e('details', 'catalogue-replie'), resume = e('summary');
		resume.append(titre);
		repli.append(resume, formulaire, etatLecture, resultats);
		parent.append(repli);
	} else parent.append(titre, formulaire, etatLecture, resultats, ...(inscrire ? [voirPlus] : []));
	let composition = false, recherche, fiche, dialogue, boutonInscription, motif, etatAction, reessai, declencheur, invitations;
	let boutonFavori, statutFavori, reessaiFavori, favorisVus, lignesResultats = new Map();
	const estFavorite = chansonId => ui.bloc.chansonsFavorites?.includes(chansonId) ?? false;
	const envoiFavori = () => ui.dernierEnvoi(e => e.commande.type === 'DEFINIR_FAVORI_CHANSON'
		&& e.commande.chansonId === fiche?.chansonId);
	const machine = creerMachineRecherche({ envoyer: (...args) => ui.contexte.envoyer(...args), creerUuid,
		programmerDelai: (f, ms) => setTimeout(f, ms), annulerDelai: clearTimeout,
		surEtat(etat) {
			if (etat.genre === 'recherche') { if (etat !== recherche) visibles = RESULTATS_PAR_PAGE; recherche = etat; dessinerResultats(); }
			else {
				fiche = etat;
				if (etat.etat !== 'chargement') { etatLecture.textContent = ''; ouvrirFiche(); }
				else etatLecture.textContent = CONSULTATION;
			}
			if (etat.origineErreur === 'reseau' || etat.statut === 503) ui.contexte.resynchroniser();
			rendre();
		},
	});
	const contexteLecture = () => ({ soireeId: ui.contexte.soireeId, mancheId: ui.bloc.mancheId, configurationInterface: ui.bloc.configurationInterface });
	function consulter(chansonId, boutonSource) { declencheur = boutonSource; void machine.consulter(chansonId, contexteLecture()); }
	function dessinerResultats() {
		erreur.hidden = recherche?.origineErreur !== 'validation'; erreur.textContent = erreur.hidden ? '' : recherche.detail;
		if (erreur.hidden) champ.removeAttribute('aria-invalid'); else champ.setAttribute('aria-invalid', 'true');
		etatLecture.textContent = !recherche ? '' : recherche.etat === 'chargement' ? 'Recherche en cours…' :
			recherche.etat === 'vide' ? 'Aucune Chanson trouvée.' : recherche.etat === 'erreur' && erreur.hidden ? (recherche.detail ?? 'La recherche est indisponible.') : '';
		lignesResultats = new Map();
		const toutes = recherche?.donnees?.chansons ?? [];
		const montrees = inscrire ? toutes.slice(0, visibles) : toutes;
		voirPlus.hidden = !inscrire || montrees.length >= toutes.length;
		for (const chanson of montrees) {
			if (inscrire) {
				// Toute la carte s'ouvre : le titre en gras, l'artiste dessous, la durée à droite (#280).
				const ligne = e('li'), carte = bouton('', () => consulter(chanson.chansonId, carte), 'karaoke__carte');
				carte.setAttribute('data-chanson-id', chanson.chansonId);
				const refus = refusParoles[chanson.etatParoles];
				const details = [refus ?? libelleParoles(chanson.etatParoles), musiqueIncluse(chanson) ? 'Musique incluse' : '']
					.filter(Boolean).join(' · ');
				// Le titre nomme la carte ; l'artiste, la durée et l'état des paroles la décrivent.
				const base = `karaoke-carte-${++ordreCartes}`;
				const morceaux = [['strong', 'karaoke__carte-titre', chanson.titre], ['span', 'karaoke__carte-duree chiffres', formaterDuree(chanson.dureeMs)],
					['span', 'karaoke__carte-artiste', [chanson.artiste, chanson.album].filter(Boolean).join(' · ')],
					['span', 'karaoke__carte-paroles', details]].map(([balise, classe, texte], i) => {
					const element = e(balise, classe, texte); element.id = `${base}-${i}`; return element;
				});
				carte.append(...morceaux);
				carte.setAttribute('aria-labelledby', morceaux[0].id);
				carte.setAttribute('aria-describedby', morceaux.slice(1).map(m => m.id).join(' '));
				carte.disabled = Boolean(refus);
				ligne.append(carte); lignesResultats.set(chanson.chansonId, ligne);
				continue;
			}
			const ligne = e('tr'), cellule = e('td');
			const ouvrir = bouton(chanson.titre, () => consulter(chanson.chansonId, ouvrir), 'bouton bouton--lien titre');
			ouvrir.setAttribute('data-chanson-id', chanson.chansonId);
			cellule.append(ouvrir);
			if (musiqueIncluse(chanson)) cellule.append(e('p', 'karaoke__musique', 'Musique incluse'));
			cellule.append(e('p', 'artiste', chanson.artiste));
			if (chanson.album) cellule.append(e('p', '', chanson.album));
			cellule.append(e('p', 'duree', formaterDuree(chanson.dureeMs)), e('p', '', libelleParoles(chanson.etatParoles)));
			ligne.append(cellule);
			lignesResultats.set(chanson.chansonId, ligne);
		}
		const lignes = inscrire ? [...lignesResultats.values()] : lignesParFavori();
		if (recherche?.origineErreur === 'delai') {
			const ligne = e(inscrire ? 'li' : 'tr'), cellule = inscrire ? ligne : e('td');
			cellule.append(bouton('Réessayer', () => { void machine.chercher(champ.value, contexteLecture()); }));
			if (!inscrire) ligne.append(cellule); lignes.push(ligne);
		}
		ui.remplacerListe(resultats, lignes, titre);
	}
	function lignesParFavori() {
		const favorites = [], autres = [];
		const ordrePertinence = recherche?.donnees?.ordrePertinence ?? lignesResultats.keys();
		for (const chansonId of ordrePertinence) {
			(estFavorite(chansonId) ? favorites : autres).push(lignesResultats.get(chansonId));
		}
		return [...favorites, ...autres];
	}
	function trierResultatsAffiches() {
		const triees = lignesParFavori();
		if (triees.every((ligne, i) => ligne === resultats.children[i])) return;
		ui.remplacerListe(resultats, triees, titre);
	}
	function ouvrirFiche() {
		const courante = fiche;
		if (dialogue) dialogue.fermer();
		// fermer() invalide seulement l'ancienne lecture, pas le résultat reçu.
		dialogue = ui.dialogue({ titre: courante.donnees?.chanson.titre ?? 'Chanson indisponible', declencheur,
			fermer() {
				// fermerFiche annule la lecture sans émettre d'état : on retire nous-mêmes « Consultation en cours… ».
				machine.fermerFiche(); dialogue = null; fiche = null;
				if (etatLecture.textContent === CONSULTATION) etatLecture.textContent = '';
			} });
		fiche = courante;
		const contenu = dialogue.contenu;
		if (fiche.donnees) {
			const chanson = fiche.donnees.chanson;
			if (musiqueIncluse(chanson)) contenu.append(e('p', 'karaoke__musique', 'Musique incluse'));
			contenu.append(e('p', '', chanson.artiste));
			if (chanson.album) contenu.append(e('p', '', chanson.album));
			contenu.append(e('p', 'chiffres', formaterDuree(chanson.dureeMs)), e('p', '', libelleParoles(chanson.etatParoles)));
		}
		motif = e('p'); contenu.append(motif);
		if (fiche.etat === 'erreur') {
			motif.textContent = fiche.statut === 404 ? "Cette Chanson n'est plus disponible." : (fiche.detail ?? 'La recherche est indisponible.');
			if (fiche.statut === 404 && fiche.detail) contenu.append(e('p', '', fiche.detail));
			if (fiche.origineErreur === 'delai') contenu.append(bouton('Réessayer', () => consulter(courante.chansonId, declencheur)));
		} else if (inscrire) {
			invitations = creerChoixInvites(ui, ui.contexte.acteur.identifiant);
			contenu.append(invitations.element);
			boutonInscription = bouton("M'inscrire", () => {
				if (!fiche?.donnees || !etatInscription(fiche.donnees, ui.bloc, ui.mutationsPermises).possible) return;
				surInscription(fiche.chansonId);
				const invitesIds = invitations.choisis();
				// Sans invité, le corps reste celui d'une inscription seule.
				const corps = invitesIds.length ? { chansonId: fiche.chansonId, invitesIds } : { chansonId: fiche.chansonId };
				ui.commande({ methode: 'POST', chemin: `${ui.racine()}/passages`, corps,
					mancheId: ui.bloc.mancheId, acteurType: 'JOUEUR', chansonId: fiche.chansonId });
			}, 'bouton bouton--action bouton--grand');
			etatAction = e('p'); etatAction.setAttribute('role', 'status');
			reessai = bouton('Réessayer le même envoi', () => ui.reessayer(ui.envoiInscription(fiche.chansonId)?.cle));
			contenu.append(boutonInscription, etatAction, reessai);
		} else {
			boutonFavori = bouton('', () => {
				if (estInactif(boutonFavori)) return;
				const id = fiche.chansonId;
				ui.commande({ type: 'DEFINIR_FAVORI_CHANSON', methode: 'PUT', acteurType: 'ANIMATEUR',
					chemin: `${ui.racine()}/chansons/${encodeURIComponent(id)}/favori`,
					mancheId: ui.bloc.mancheId, chansonId: id, corps: { favorite: !estFavorite(id) } });
			});
			statutFavori = e('p'); statutFavori.setAttribute('role', 'status');
			reessaiFavori = bouton('Réessayer le favori', () => ui.reessayer(envoiFavori()?.cle));
			contenu.append(boutonFavori, statutFavori, reessaiFavori);
		}
		rendre();
	}
	function rendre() {
		chercher.disabled = !ui.bloc?.peutRechercher;
		if (!inscrire) {
			const precedents = favorisVus;
			favorisVus = JSON.stringify(ui.bloc?.chansonsFavorites ?? []);
			if (precedents != null && favorisVus !== precedents) trierResultatsAffiches();
		}
		if (!dialogue || !fiche?.donnees) return;
		const etat = etatInscription(fiche.donnees, ui.bloc, ui.mutationsPermises);
		motif.textContent = etat.motif ?? '';
		if (inscrire) {
			const cle = ui.inscription(fiche.chansonId), envoi = ui.envoiInscription(fiche.chansonId);
			boutonInscription.disabled = !etat.possible || Boolean(cle);
			// Les cases d'invitation suivent le bouton : on n'invite pas à un Passage qu'on ne peut pas créer (#280).
			invitations.rendre({ desactiver: boutonInscription.disabled });
			etatAction.textContent = texteEnvoi(envoi);
			reessai.hidden = !ui.reessaiPossible(envoi);
		} else {
			const recu = envoiFavori();
			const libelle = estFavorite(fiche.chansonId) ? 'Retirer des favoris' : 'Ajouter aux favoris';
			if (boutonFavori.textContent !== libelle) boutonFavori.textContent = libelle;
			marquerInactif(boutonFavori, !ui.mutationsPermises || !ui.bloc.peutRechercher
				|| recu?.etat === 'en-cours' || Boolean(peutReessayer(recu)));
			const texte = texteEnvoi(recu);
			if (statutFavori.textContent !== texte) statutFavori.textContent = texte;
			reessaiFavori.hidden = !ui.reessaiPossible(recu);
		}
	}
	ecouter(formulaire, 'submit', evenement => {
		evenement.preventDefault();
		if (composition || evenement.isComposing || !ui.bloc?.peutRechercher) return;
		void machine.chercher(champ.value, contexteLecture());
	});
	ecouter(champ, 'compositionstart', () => { composition = true; }); ecouter(champ, 'compositionend', () => { composition = false; });
	ecouter(champ, 'input', () => { if (!champ.value) { machine.invalider(); recherche = null; dessinerResultats(); } });
	return { rendre,
		// Fermée par la page (#280) : le focus ne revient pas à la carte, la page le place elle-même.
		fermerFiche() { dialogue?.oublierDeclencheur(); dialogue?.fermer(); },
		// Une fiche encore en chargement ne s'ouvrira plus (#277) : l'appel du Joueur passe avant.
		annulerConsultation() {
			if (fiche?.etat === 'chargement') { machine.fermerFiche(); fiche = null; }
			if (etatLecture.textContent === CONSULTATION) etatLecture.textContent = '';
		},
		reinitialiser() { machine.invalider(); dialogue?.fermer(); recherche = null; fiche = null; champ.value = ''; dessinerResultats(); },
		detruire() { machine.detruire(); dialogue?.fermer(); },
	};
}
