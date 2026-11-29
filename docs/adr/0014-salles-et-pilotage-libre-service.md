---
status: accepted
---

# Salles du Lieu et Pilotage Libre-service

## Contexte

Un Lieu peut avoir une salle commune et des box privatisées. Dans la salle commune, l'Animateur décide quand lancer chaque Manche et les Joueurs choisissent leurs Chansons. Dans une box louée par un groupe, personne du Lieu n'est présent : le groupe doit pouvoir tout faire lui-même, et l'Animateur intervenir depuis le comptoir. Le logiciel de karaoké étudié sépare d'ailleurs ces deux usages en deux offres.

Jusqu'ici, l'Écran de salle s'ouvrait à chaque Soirée avec une clé, et ses commandes de mise en route (dossier de musique, activation du son) restaient affichées à toute la salle.

## Décision

1. **Un troisième Pilotage, Libre-service.** Il s'ajoute à Manuel et Automatique, se choisit à la création de la Soirée et vaut pour toute la Soirée. Ce n'est pas une propriété de la Salle : une même Salle peut accueillir une Soirée animée un soir et une Soirée en Libre-service le lendemain.
2. **Les gestes du groupe.** En Libre-service, tout Joueur présent peut, depuis sa Manette, lancer la Soirée et la Manche suivante, ajouter une Manche au programme avec les réglages par défaut de son Mode de jeu, mettre en pause et reprendre, passer le Passage en cours, terminer la Manche, couper et relancer la Musique d'attente. Tous les Joueurs ont les mêmes droits : il n'y a pas d'hôte. Les gestes concurrents passent par les mêmes commandes que ceux de l'Animateur et sont départagés de la même façon (ADR 0006). L'Exclusion, l'Avertissement, les Délégations, les réglages du Lieu et la fin de la Soirée restent à l'Animateur.
3. **La Salle.** Un Lieu a des Salles. Chaque Salle a un Écran de salle installé une seule fois. Une Soirée se joue dans une Salle, et l'Écran de cette Salle affiche la Soirée en cours sans que personne n'y touche. L'Animateur crée la Soirée depuis la Console en choisissant la Salle : une box ne peut pas être occupée sans passer par le Lieu.
4. **L'Écran de salle est réservé aux Joueurs.** Il n'affiche aucune commande ni aucun réglage, quel que soit le Pilotage. Le seul geste que le navigateur exige sur la machine qui joue, autoriser le son, se fait une fois, à l'installation de l'Écran dans sa Salle. Le guide fournit un lancement en plein écran avec le son autorisé. Tout réglage passe ensuite par la Console, qui montre aussi l'état du son et de la musique de chaque Salle.
5. **La musique d'une Salle.** La Bibliothèque de base joue par défaut. Le dossier de musique du Lieu se choisit à l'installation de l'Écran, sur la machine qui joue, puis il est mémorisé pour les Soirées suivantes.
6. **L'heure de fin.** À la création, l'Animateur peut fixer une heure de fin, qu'il peut repousser depuis la Console. À l'heure dite, la Manche en cours se termine, le Podium final s'affiche et la Soirée se clôt. Les Joueurs ne terminent jamais la Soirée.

## Options écartées

- **Le Libre-service comme propriété de la Salle** : une box utilisée pour un anniversaire animé par le Lieu devrait changer de type.
- **Un hôte du groupe, premier Joueur arrivé** : la box se bloquerait s'il partait, et il faudrait gérer la transmission du rôle.
- **Ajouter « lancer la Manche » aux pouvoirs de la Délégation** : la Délégation reste un relais ponctuel dans une Soirée animée. Un Lieu qui veut laisser une salle se gérer seule choisit le Libre-service.
- **Une Soirée créée par le premier scan d'une box** : n'importe qui pourrait occuper une box sans passer au comptoir.

## Conséquences

Le contrat ajoute les Salles, la valeur `LIBRE_SERVICE` du Pilotage, l'heure de fin et l'installation de l'Écran d'une Salle. La clé d'Écran par Soirée est remplacée par l'Écran installé dans la Salle. Les commandes de Manche et de Soirée acceptent un Joueur comme acteur quand la Soirée est en Libre-service. La Manette affiche les commandes de la Soirée dans ce seul Pilotage. Les packages `soiree` et `animateur` changent : chaque PR le signale à leur propriétaire.
