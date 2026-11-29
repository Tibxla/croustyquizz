import { creerUuid } from '../karaoke/commun.mjs';
import { creerSocle, ecrire, rendreParties } from './commun.mjs';
import { creerEnvoiBrouillon, formaterSecondes, libellesArtistes, nommerArtistes, tempsRestantMs, texteNumero,
	verdictPersonnel } from './logique.mjs';

const INCONNU = 'Confirmation à vérifier.';

/**
 * Manette du Blind test : le Buzz, puis la Proposition de titre du Joueur qui a la main. Le verdict est lu dans la
 * vue publiée, jamais déduit de l'accusé ni de la saisie.
 */
export function monter(zones, contexte, dependances = {}) {
	const socle = creerSocle(zones, contexte, { classe: 'blindtest--manette', intervalle: dependances.intervalle });
	const { e } = socle;
	const programmerDelai = dependances.programmerDelai ?? ((f, ms) => setTimeout(f, ms));
	const annulerDelai = dependances.annulerDelai ?? (id => clearTimeout(id));
	// Sur un téléphone en http:// (réseau local), crypto.randomUUID n'existe pas : creerUuid a un repli.
	const creerId = dependances.creerUuid ?? (() => creerUuid());

	const numero = e('p', 'blindtest__numero chiffres');
	const titre = e('h2', 'blindtest__titre');
	// Reçoit le focus quand le formulaire ou le Buzz qui l'avait disparaît.
	titre.setAttribute('tabindex', '-1');
	const parties = e('ul', 'blindtest__parties');
	parties.hidden = true;
	const verdict = e('p', 'blindtest__verdict');
	verdict.setAttribute('aria-live', 'polite');
	const revelation = e('div', 'blindtest__revelation');
	const revelationTitre = e('p', 'blindtest__revele-titre'), revelationArtiste = e('p', 'blindtest__revele-artiste');
	revelation.append(revelationTitre, revelationArtiste);

	const formulaire = e('form', 'blindtest__proposition');
	formulaire.setAttribute('novalidate', '');
	const temps = e('p', 'blindtest__temps chiffres');
	const champTitre = champ('Titre', 'blindtest-titre');
	// Un champ par artiste encore à trouver, interchangeables (ADR 0009, point 6, #327).
	const zoneArtistes = e('div', 'blindtest__artistes');
	let champsArtistes = [];
	const valider = e('button', 'bouton bouton--action bouton--grand', 'Valider');
	valider.type = 'submit';
	// Le serveur juge le dernier brouillon reçu à l'échéance : un échec se dit près des champs.
	const brouillon = e('div', 'blindtest__brouillon');
	brouillon.hidden = true;
	const brouillonTexte = e('p', '', 'Ta saisie n’est pas enregistrée : valide-la, ou enregistre-la avant la fin du temps.');
	const renvoyer = e('button', 'bouton', 'Enregistrer ma saisie');
	renvoyer.type = 'button';
	brouillon.append(brouillonTexte, renvoyer);
	formulaire.append(temps, champTitre.conteneur, zoneArtistes, brouillon, valider);

	const statut = e('p', 'blindtest__statut');
	statut.setAttribute('role', 'status');
	const buzz = e('button', 'bouton bouton--action bouton--grand blindtest__buzz', 'Buzzer');
	buzz.type = 'button';
	socle.principale.append(numero, titre, parties, verdict, revelation, formulaire, statut, buzz);

	let vue, bloc, detruit = false;
	let buzzEnVol, buzzEnvoiId, buzzEtape;
	let main, validation;

	function champ(libelle, id) {
		const conteneur = e('div', 'champ');
		const label = e('label', '', libelle);
		const entree = e('input');
		entree.id = id;
		entree.type = 'text';
		entree.setAttribute('maxlength', '200');
		entree.setAttribute('autocomplete', 'off');
		entree.setAttribute('autocapitalize', 'off');
		entree.setAttribute('spellcheck', 'false');
		label.setAttribute('for', id);
		conteneur.append(label, entree);
		return { conteneur, label, entree };
	}

	const racine = () => `/api/soirees/${encodeURIComponent(contexte.soireeId)}/manches/${encodeURIComponent(bloc.mancheId)}`
		+ `/morceaux/${encodeURIComponent(bloc.etapeId)}`;
	const demandes = () => bloc.champsDemandes;
	const saisie = () => ({
		titre: demandes().includes('TITRE') ? champTitre.entree.value : '',
		artistes: demandes().includes('ARTISTE') && champsArtistes.length
			? champsArtistes.map(({ entree }) => entree.value) : [''],
	});

	/**
	 * Autant de champs Artiste que le formulaire en demande. Quand un arbitrage en retire, les champs remplis restent,
	 * dans leur ordre, puis le champ qui a le focus : une saisie n'est perdue que si le formulaire en a moins que de
	 * champs remplis. Les champs gardés ne sont jamais recréés ni déplacés, pour garder leur valeur et le focus. Si le
	 * champ actif disparaît, le focus passe au premier champ Artiste restant, sinon au titre encore demandé.
	 */
	function ajusterArtistes(nombre) {
		const libelles = libellesArtistes(nombre);
		if (libelles.length === champsArtistes.length
			&& libelles.every((libelle, i) => champsArtistes[i].label.textContent === libelle)) return;
		const actif = socle.document.activeElement;
		const priorite = ({ entree }) => (entree.value.trim() ? 0 : entree === actif ? 1 : 2);
		const gardes = new Set([...champsArtistes].sort((a, b) => priorite(a) - priorite(b)).slice(0, nombre));
		const retires = champsArtistes.filter(existant => !gardes.has(existant));
		for (const retire of retires) retire.conteneur.remove();
		champsArtistes = champsArtistes.filter(existant => gardes.has(existant));
		if (retires.some(({ entree }) => entree === actif)) {
			(champsArtistes[0] ?? (demandes().includes('TITRE') ? champTitre : undefined))?.entree.focus();
		}
		while (champsArtistes.length < libelles.length) {
			const nouveau = champ('', '');
			socle.ecouter(nouveau.entree, 'input', surSaisie);
			zoneArtistes.append(nouveau.conteneur);
			champsArtistes.push(nouveau);
		}
		champsArtistes.forEach(({ label, entree }, i) => {
			ecrire(label, libelles[i]);
			entree.id = `blindtest-artiste-${i + 1}`;
			label.setAttribute('for', entree.id);
		});
	}
	// Même règle que la coquille : un 503, ou un 5xx sans code du contrat, peut suivre une commande appliquée.
	const inconnu = (code, corps) => code === 503 || (code >= 500 && !corps?.code);
	// Un reçu arrivé après la vue suivante ne s'affiche plus : cette vue a déjà dit la suite.
	const instant = () => `${bloc.etapeId}:${bloc.phase}`;
	const recu = (depuis, texte) => ecrire(statut, depuis === instant() ? texte : '');

	/** Une main par Morceau : à sa première vue, la saisie repart du brouillon retenu par le serveur. */
	function suivreMain(origine) {
		const cle = bloc.phase === 'PROPOSITION' && bloc.aLaMain ? bloc.etapeId : null;
		if (cle === main?.cle) return;
		main?.envoi.detruire();
		main?.requetes.abort();
		main = undefined;
		validation = undefined;
		if (!cle) return;
		const requetes = new AbortController();
		const url = racine();
		const envoi = creerEnvoiBrouillon({ programmer: programmerDelai, annuler: annulerDelai,
			envoyer: corps => contexte.envoyer('PUT', `${url}/brouillon`, corps, { signal: requetes.signal, annoncer: false }),
			surEchec: () => rendre() });
		main = { cle, envoi, requetes, url, differe: false };
		const retenu = bloc.monBrouillon;
		envoi.reprendre(retenu?.numero);
		champTitre.entree.value = retenu?.titre ?? '';
		ajusterArtistes(bloc.champsArtiste ?? 0);
		champsArtistes.forEach(({ entree }, i) => { entree.value = retenu?.artistes?.[i] ?? ''; });
		// Le Buzz vient d'être accepté : la saisie prend le focus ; une capture ne déplace rien.
		if (origine?.source === 'evenement') {
			queueMicrotask(() => {
				if (main?.cle === cle) (demandes().includes('TITRE') ? champTitre : champsArtistes[0])?.entree.focus();
			});
		}
	}

	function surSaisie() {
		// Pendant la pause, la saisie est figée : le serveur refuserait le brouillon (#334).
		if (!main || validation || bloc.etat === 'EN_PAUSE') return;
		// Pendant une coupure, rien ne part : la saisie courante partira au retour de la synchronisation.
		if (!socle.synchronisee) { main.differe = true; return; }
		main.envoi.saisir(saisie());
	}

	/**
	 * Pendant la pause, la file de brouillons est suspendue, saisie gardée (#334) : un délai lancé juste avant la pause
	 * ou une reconnexion sur une capture en pause n'envoient rien que le serveur refuserait.
	 */
	function suivrePause() {
		if (main && bloc.etat === 'EN_PAUSE' && main.envoi.suspendre()) main.differe = true;
	}

	/**
	 * De retour sur une vue EN_COURS synchronisée, ce qui restait part aussitôt, sans attendre le délai : l'échéance a
	 * repris, et le serveur doit juger ce que le Joueur voit.
	 */
	function relancerEnvoi() {
		if (!main || validation || !socle.synchronisee || bloc.etat !== 'EN_COURS') return;
		main.envoi.relancer();
		if (!main.differe) return;
		main.differe = false;
		main.envoi.renvoyer(saisie());
	}

	/** Les champs passent en lecture seule ou s'ouvrent sous le focus : la région de statut le dit, une fois. */
	function annoncerPause(precedent) {
		if (!main || precedent?.etapeId !== bloc.etapeId || precedent.etat === bloc.etat) return;
		if (bloc.etat === 'EN_PAUSE') ecrire(statut, 'Pause : ta saisie est gardée, tu pourras la compléter à la reprise.');
		else if (precedent.etat === 'EN_PAUSE' && bloc.etat === 'EN_COURS') ecrire(statut, 'Reprise : tu peux compléter ta saisie.');
	}

	function surConnexion() {
		relancerEnvoi();
		rendre();
	}

	function renvoyerBrouillon() {
		if (renvoyer.disabled || !main || validation) return;
		main.differe = false;
		main.envoi.renvoyer(saisie());
	}

	async function proposer(evenement) {
		evenement.preventDefault();
		if (valider.disabled || !main) return;
		const courante = main, depuis = instant();
		// Après une confirmation inconnue, le même envoiId repart avec exactement le même corps : un arbitrage qui a
		// changé le nombre de champs entre-temps ne doit pas en faire un autre contenu (409 ENVOI_REUTILISE).
		const envoiId = validation?.envoiId ?? creerId();
		validation = { envoiId, corps: validation?.corps ?? { envoiId, ...saisie() }, enVol: true };
		const tentative = validation;
		ecrire(statut, 'Envoi en cours…');
		rendre();
		try {
			const { statut: code, corps } = await contexte.envoyer('POST', `${courante.url}/proposition`,
				tentative.corps, { signal: courante.requetes.signal, annoncer: false });
			if (validation !== tentative) return;
			if (code >= 200 && code < 300) {
				// Jugée : la saisie s'arrête là, la vue publiée apportera le verdict.
				tentative.acceptee = true;
				courante.envoi.detruire();
				recu(depuis, 'Proposition envoyée.');
			} else if (inconnu(code, corps)) {
				douter();
			} else {
				validation = undefined;
				ecrire(statut, corps?.detail ?? `Proposition refusée (HTTP ${code}).`);
			}
		} catch (erreur) {
			if (validation !== tentative || erreur.name === 'AbortError') return;
			douter();
		} finally {
			if (validation === tentative) tentative.enVol = false;
			if (!detruit) rendre();
		}
	}

	/**
	 * Confirmation inconnue : la saisie se fige, pour qu'un nouvel essai reparte avec le même envoiId et le même contenu
	 * (le serveur refuserait le même envoiId avec un autre contenu).
	 */
	function douter() {
		ecrire(statut, `${INCONNU} Ta réponse reste celle envoyée.`);
		contexte.resynchroniser();
	}

	async function buzzer() {
		if (buzz.disabled) return;
		buzzEnvoiId ??= creerId();
		const depuis = instant();
		const requete = buzzEnVol = new AbortController();
		const corps = { envoiId: buzzEnvoiId, mancheId: bloc.mancheId, etapeId: bloc.etapeId };
		// annoncer: false : la coquille se tait, le module annonce lui-même l'envoi puis le reçu, près du Buzz.
		ecrire(statut, 'Envoi du Buzz…');
		rendre();
		try {
			const reponse = await contexte.envoyer('POST', `/api/soirees/${encodeURIComponent(contexte.soireeId)}/buzz`,
				corps, { signal: requete.signal, annoncer: false });
			if (reponse.statut >= 200 && reponse.statut < 300) {
				buzzEnvoiId = undefined;
				// Le reçu ne dit pas qui a la main : la vue publiée le dira.
				recu(depuis, 'Buzz reçu.');
			} else if (inconnu(reponse.statut, reponse.corps)) {
				ecrire(statut, INCONNU);
				contexte.resynchroniser();
			} else {
				buzzEnvoiId = undefined;
				ecrire(statut, reponse.corps?.detail ?? `Buzz refusé (HTTP ${reponse.statut}).`);
			}
		} catch (erreur) {
			if (erreur.name !== 'AbortError') {
				ecrire(statut, INCONNU);
				contexte.resynchroniser();
			}
		} finally {
			if (buzzEnVol === requete) buzzEnVol = undefined;
			if (!detruit) rendre();
		}
	}

	function rafraichirTemps() {
		if (!bloc?.main || !main) return;
		ecrire(temps, `${formaterSecondes(tempsRestantMs(bloc.main, contexte.maintenantServeur()))} pour répondre`);
	}

	function texteTitre() {
		if (bloc.etat === 'EN_PAUSE') return 'Pause';
		switch (bloc.phase) {
			case 'PREPARATION': return 'Le Morceau arrive…';
			case 'EXTRAIT': return bloc.bloque ? 'Écoute la suite' : 'Écoute et buzze !';
			case 'PROPOSITION': return bloc.aLaMain ? 'À toi !' : `${bloc.main.pseudo} a la main`;
			default: return 'C’était…';
		}
	}

	/** Un élément qui disparaît avec le focus le rend au titre, pas au corps de la page. */
	function masquer(element, cache) {
		const avaitFocus = element.contains(socle.document.activeElement);
		element.hidden = cache;
		if (cache && avaitFocus) titre.focus();
	}

	function rendre() {
		if (!bloc || detruit) return;
		ecrire(numero, texteNumero(bloc));
		ecrire(titre, texteTitre());
		rendreParties(socle, parties, bloc.partiesTrouvees, bloc.artistesRestants);
		const personnel = verdictPersonnel(bloc, vue.joueurId);
		ecrire(verdict, personnel?.texte ?? '');
		verdict.hidden = !personnel;
		verdict.className = `blindtest__verdict${personnel ? ` blindtest__verdict--${personnel.ton}` : ''}`;
		revelation.hidden = !bloc.revelation;
		ecrire(revelationTitre, bloc.revelation?.titre ?? '');
		ecrire(revelationArtiste, nommerArtistes(bloc.revelation));

		masquer(formulaire, !main);
		// Une Proposition envoyée fige la saisie : jugée, ou à confirmation inconnue, elle ne change plus.
		const figee = Boolean(validation) || bloc.etat === 'EN_PAUSE';
		if (main) ajusterArtistes(bloc.champsArtiste ?? 0);
		champTitre.conteneur.hidden = !main || !demandes().includes('TITRE');
		zoneArtistes.hidden = !main || !demandes().includes('ARTISTE');
		for (const { entree } of [champTitre, ...champsArtistes]) entree.readOnly = figee;
		valider.disabled = !main || !socle.synchronisee || bloc.etat !== 'EN_COURS'
			|| Boolean(validation?.enVol || validation?.acceptee);
		masquer(brouillon, !main?.envoi.echec || figee);
		renvoyer.disabled = !socle.synchronisee;
		rafraichirTemps();
		temps.hidden = !main;

		if (buzzEtape !== bloc.etapeId) { buzzEtape = bloc.etapeId; buzzEnvoiId = undefined; }
		masquer(buzz, bloc.phase !== 'EXTRAIT' || bloc.bloque);
		buzz.disabled = !bloc.peutBuzzer || !socle.synchronisee || Boolean(buzzEnVol);
		ecrire(buzz, buzzEnvoiId && !buzzEnVol ? 'Réessayer le Buzz' : 'Buzzer');
		socle.animer(Boolean(main) && bloc.etat === 'EN_COURS', rafraichirTemps);
	}

	socle.ecouter(buzz, 'click', buzzer);
	socle.ecouter(formulaire, 'submit', proposer);
	socle.ecouter(champTitre.entree, 'input', surSaisie);
	socle.ecouter(renvoyer, 'click', renvoyerBrouillon);
	socle.surConnexion = surConnexion;

	return {
		afficher(nouvelle, origine) {
			if (detruit) return;
			const precedent = bloc;
			vue = nouvelle;
			bloc = nouvelle.blindtest;
			// Un reçu ou un doute ne vaut que pour la phase où il a été écrit : la vue suivante dit la suite.
			if (precedent && (precedent.etapeId !== bloc.etapeId || precedent.phase !== bloc.phase)) ecrire(statut, '');
			suivreMain(origine);
			suivrePause();
			relancerEnvoi();
			annoncerPause(precedent);
			rendre();
		},
		demonter() {
			if (detruit) return;
			detruit = true;
			buzzEnVol?.abort();
			main?.envoi.detruire();
			main?.requetes.abort();
			socle.detruire();
		},
	};
}
