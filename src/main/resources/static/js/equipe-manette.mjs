// Choix de l'Équipe sur la Manette, en Format Équipe (#342, ADR 0015). Sans Équipe, le Joueur suit la Soirée sans
// jouer : la zone l'invite à en créer une ou à en rejoindre une. Il en change librement tant que la Soirée est
// ouverte ; une fois la Soirée lancée, son Équipe est figée et la zone ne fait plus que la nommer. La liste des
// Équipes vient de la vue : un envoi accepté n'anticipe rien, la vue joueurs-modifies suit.

export function monterEquipeManette(zone, contexte) {
	const document = zone.ownerDocument;
	const route = `/api/soirees/${encodeURIComponent(contexte.soireeId)}`;
	const cycle = new AbortController();
	const titre = document.createElement('h2');
	titre.textContent = 'Ton Équipe';
	const statut = document.createElement('p');
	statut.className = 'equipe__statut';
	// Reçoit le focus quand les choix disparaissent sous lui : l'Équipe vient d'être figée.
	statut.tabIndex = -1;
	const liste = document.createElement('ul');
	liste.className = 'equipe__liste';
	const formulaire = document.createElement('form');
	formulaire.className = 'equipe__creation';
	const champ = document.createElement('div');
	champ.className = 'champ';
	const libelle = document.createElement('label');
	libelle.textContent = 'Nom d’une nouvelle Équipe';
	libelle.setAttribute('for', 'equipe-nom');
	const nom = document.createElement('input');
	nom.id = 'equipe-nom';
	nom.setAttribute('name', 'nom');
	nom.setAttribute('maxlength', '30');
	nom.setAttribute('autocomplete', 'off');
	const creer = document.createElement('button');
	creer.type = 'submit';
	creer.className = 'bouton';
	creer.textContent = 'Créer l’Équipe';
	champ.append(libelle, nom);
	formulaire.append(champ, creer);
	zone.replaceChildren(titre, statut, liste, formulaire);
	zone.hidden = true;

	let vue;
	let synchronisee = false;
	let envoi;
	const boutons = new Map();

	const peutEnvoyer = () => synchronisee && !envoi;

	function actualiserBoutons() {
		const desactive = String(!peutEnvoyer());
		creer.setAttribute('aria-disabled', desactive);
		for (const bouton of boutons.values()) bouton.setAttribute('aria-disabled', desactive);
	}

	function afficher() {
		const enEquipe = vue?.soiree?.format === 'EQUIPE' && Array.isArray(vue.equipes) && vue.soiree.etat !== 'TERMINEE';
		zone.hidden = !enEquipe;
		if (!enEquipe) return;
		const moi = vue.joueurs.find(joueur => joueur.id === vue.joueurId);
		const actuelle = vue.equipes.find(equipe => equipe.id === moi?.equipeId);
		const figee = Boolean(actuelle) && vue.soiree.etat === 'EN_COURS';
		// Réglage ANIMATEUR (#343) : le Joueur ne fait que rejoindre ; un délégué EQUIPES prépare les Équipes depuis
		// le panneau de gestion, sans en devenir membre.
		const peutCreer = vue.soiree.creationEquipes !== 'ANIMATEUR';
		if (actuelle) statut.textContent = `Tu joues avec ${actuelle.nom}.`;
		else if (!peutCreer && !vue.equipes.length) statut.textContent = 'L’Animateur prépare les Équipes. Patiente un instant.';
		else statut.textContent = 'Choisis ton Équipe pour jouer.';
		liste.hidden = figee;
		formulaire.hidden = figee || !peutCreer;
		const focus = document.activeElement;
		const focusDansZone = focus !== zone && zone.contains(focus);
		const autres = figee ? [] : vue.equipes.filter(equipe => equipe !== actuelle);
		for (const id of [...boutons.keys()]) if (!autres.some(equipe => equipe.id === id)) boutons.delete(id);
		liste.replaceChildren(...autres.map(equipe => {
			let bouton = boutons.get(equipe.id);
			if (!bouton) {
				bouton = document.createElement('button');
				bouton.type = 'button';
				bouton.className = 'bouton';
				bouton.addEventListener('click', () => void rejoindre(equipe.id), { signal: cycle.signal });
				boutons.set(equipe.id, bouton);
			}
			const membres = vue.joueurs.filter(joueur => joueur.equipeId === equipe.id).length;
			bouton.textContent = `Rejoindre ${equipe.nom} (${membres})`;
			const li = document.createElement('li');
			li.append(bouton);
			return li;
		}));
		// Une ligne gardée garde son focus ; celle qui disparaît le rend au champ du nom, ou au statut si les choix
		// se masquent (Équipe figée) : il ne tombe jamais sur la page.
		const perdu = focusDansZone && (!focus.isConnected || formulaire.hidden);
		if (focus && focus.isConnected && [...boutons.values()].includes(focus) && document.activeElement !== focus) {
			focus.focus();
		} else if (perdu) {
			(formulaire.hidden ? statut : nom).focus();
		}
		actualiserBoutons();
	}

	async function envoyer(methode, chemin, corps, recu) {
		if (!peutEnvoyer()) return null;
		const annulation = new AbortController();
		envoi = annulation;
		actualiserBoutons();
		try {
			const reponse = await contexte.envoyer(methode, chemin, corps, { signal: annulation.signal, recu });
			// Un refus est dit par la coquille ; la vue suivante, ou une capture, remet la zone à jour.
			if (!annulation.signal.aborted && reponse.statut >= 400) contexte.resynchroniser();
			return reponse;
		} catch {
			if (!annulation.signal.aborted) contexte.resynchroniser();
			return null;
		} finally {
			if (envoi === annulation) envoi = undefined;
			if (!annulation.signal.aborted) actualiserBoutons();
		}
	}

	async function rejoindre(equipeId) {
		const equipe = vue?.equipes?.find(trouvee => trouvee.id === equipeId);
		if (!equipe) return;
		await envoyer('PUT', `${route}/equipe`, { equipeId }, `Tu as rejoint ${equipe.nom}.`);
	}

	formulaire.addEventListener('submit', async evenement => {
		evenement.preventDefault();
		const saisi = nom.value.trim();
		if (!saisi) {
			nom.focus();
			return;
		}
		const reponse = await envoyer('POST', `${route}/equipes`, { nom: saisi }, `Équipe ${saisi} créée.`);
		if (reponse && reponse.statut < 300) nom.value = '';
	}, { signal: cycle.signal });

	const desabonner = contexte.surEtatConnexion(etat => {
		synchronisee = etat === 'synchronisee';
		actualiserBoutons();
	});

	return {
		afficher(nouvelleVue) {
			vue = nouvelleVue;
			afficher();
		},
		demonter() {
			envoi?.abort();
			cycle.abort();
			desabonner();
			zone.replaceChildren();
			zone.hidden = true;
		},
	};
}
