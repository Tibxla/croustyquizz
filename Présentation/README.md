# Présenter CroustyQuizz en visio

Ouvrir le [diaporama HTML](index.html) dans Chrome depuis le dépôt. Une personne partage cet onglet et avance les pages pour le groupe. Les trois films sont muets : chaque intervenant commente le sien en direct. Sur l’écran privé, garder le conducteur oral de l’équipe, qui n’est pas versionné dans le dépôt. Le [PDF de projection](soutenance-v1.0.0.pdf) compte seize pages en 16:9. Le [dossier final](../doc/rendu-final/dossier-v1.0.0.pdf) donne les sources et les attributions.

Les flèches changent de page, les touches Début et Fin vont à la première et à la dernière. Le bouton « Plein écran » agrandit la présentation. Les images, les polices et les trois films sont dans le dépôt.

| Chrono | Intervenant | Repère |
|---|---|---|
| 0:00 à 5:00 | Rayen · diapos 1 à 5 | Arrivée d’un Joueur, Blind test en Solo puis en Équipe, préparation avec l’Assistant. |
| 5:00 à 10:00 | Harris · diapos 6 à 10 | Quiz, Signalement depuis la Manette, versions et relecture d’une PR. |
| 10:00 à 15:00 | Thibaud · diapos 11 à 16 | Pilotage, Karaoké et Freestyle, architecture, contributions de chacun et usage de l’IA. |

## Projeter les trois films

Ouvrir le diaporama en plein écran. Cliquer sur le bouton de lecture au repère convenu. Le film occupe la diapositive entière. À la dernière image, le titre et le pied de page réapparaissent. La flèche droite passe à la suite. Les temps ci-dessous partent de la première image de chaque film.

| Diapo 4 · Rayen · départ à 3:00 · 1 min 15 s | Diapo 7 · Harris · départ à 6:00 · 1 min 10 s | Diapo 13 · Thibaud · départ à 11:25 · 1 min 10 s |
|---|---|---|
| 0:00 à 0:10 · QR code, choix de la table sur les Manettes | 0:00 à 0:12 · ajout de deux Questions de 14 s, arrivée de Sami | 0:00 à 0:15 · « Dernier métro » au programme, Camille entre avec le code |
| 0:10 à 0:20 · Rayen lance la Soirée, seule sa Console affiche « Get Lucky » | 0:12 à 0:25 · Harris lance le Quiz, Alizé choisit Canberra | 0:15 à 0:26 · Thibaud lance la Manche, Camille s’inscrit |
| 0:20 à 0:39 · Alizé buzze et tente « Nightcall », Le Comptoir est bloqué, Camille perd le Buzz | 0:25 à 0:41 · Noé choisit Melbourne, Sami Canberra. À la fin du délai, la salle découvre les votes | 0:26 à 0:37 · appel, puis « Je suis prêt » |
| 0:39 à 0:49 · Noé trouve le titre et Daft Punk, 74 points pour Table 4 | 0:41 à 0:48 · même réponse, 97 points pour Alizé et 80 pour Sami | 0:37 à 0:51 · Grille de rimes sur les quatre temps |
| 0:49 à 0:56 · Rayen révèle aussi Pharrell Williams et Nile Rodgers | 0:48 à 0:54 · Harris passe à la Question sur « La Vie en rose » | 0:51 à 0:58 · Noé met 5 sur 5 |
| 0:56 à 1:02 · Rayen finit la Manche, Table 4 en tête du Classement | 0:54 à 1:01 · Noé choisit Édith Piaf, Harris clôt la Question | 0:58 à 1:03 · fin du vote |
| 1:02 à 1:15 · Rayen termine la Soirée et confirme, Podium de Table 4 | 1:01 à 1:10 · Harris termine la Manche. Au Classement, Alizé et Noé ont 97 points, Sami en a 80 | 1:03 à 1:10 · Palmarès, Camille en tête |

Après chaque film, garder le même intervenant au micro. À 4:15, Rayen présente l’Assistant (diapo 5). À 7:15, Harris montre le Signalement (diapo 8). À 12:40, Thibaud reprend le Buzz pour expliquer l’architecture (diapo 14).

Si la vidéo ne démarre pas, ouvrir le film local. Si le partage saccade, utiliser l’affiche du PDF. En page 4, Rayen peut montrer ce que voit chacun quand Alizé buzze. En page 7, Harris peut montrer la Question sur la capitale de l’Australie et les quatre propositions affichées en salle. En page 13, Thibaud peut désigner le deuxième temps de la mesure, puis raconter le vote de Noé. [Film du Blind test](demo-soutenance.mp4) · [Film du Quiz](demo-quiz.mp4) · [Film du Freestyle](demo-freestyle.mp4)

## Remettre les PDF

La v1.0.0 correspond au [commit 2fcab5d0](https://github.com/Tibxla/croustyquizz/commit/2fcab5d0) de develop, livré sur main le 30 novembre. Le workflow de livraison joint le dossier et les diapositives à la release du tag.

- [Release et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0)
- [Diapositives dans Présentation au tag](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf)
- [Diapositives PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf)
- [Dossier PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/dossier-v1.0.0.pdf)

Pour mettre à jour le PDF des diapositives, imprimer `index.html` depuis Chrome avec les arrière-plans, sans en-têtes ni pieds de page : la feuille de style fixe le format 16:9. Pour le dossier, modifier la [source Markdown](../doc/rendu-final/dossier-v1.0.0.md), puis lancer `python3 tools/generer-dossier.py rendu-final`.

## Crédits

Les captures de Karaoké montrent « Talons aiguilles » de Law’, avec les paroles synchronisées par CroustyQuizz. Le film de Freestyle montre « Dernier métro » de CroustyQuizz, à 120 BPM, sous licence MIT. Les films sont muets. Les polices sont Barlow Condensed et Atkinson Hyperlegible. [Licence de la Chanson](https://creativecommons.org/licenses/by-sa/3.0/) · [Fichiers et licences des polices](../src/main/resources/static/fonts/)

## Lancer une partie de Karaoké ou de Freestyle en direct

**Avant la visio.** Ouvrir le site quelques minutes avant le passage. La première requête peut être lente pendant le réveil du service gratuit de Render. Utiliser la production après livraison de v1.0.0, ou la recette. Prévoir deux Manettes indépendantes, l’une pour l’Interprète, l’autre pour le vote. Deux navigateurs distincts conviennent, ou un navigateur et un téléphone. En visio, partager l’onglet de l’Écran de salle avec son audio. [Production](https://croustyquizz-prod.onrender.com) · [Recette](https://croustyquizz-recette.onrender.com)

1. **Préparer le Lieu.** Depuis l’accueil, créer le compte du Lieu ou se connecter. Dans « Soirées du Lieu », cliquer sur « Préparer une Soirée ». Utiliser la Salle commune créée à l’inscription. Si le Lieu a plusieurs Salles, en choisir une disponible.
2. **Ouvrir la Soirée.** Donner un titre, choisir « Solo » et « Manuel », puis « Créer la Soirée » et « Ouvrir aux Joueurs ». Depuis la préparation, ouvrir l’Écran de salle. Dans cet onglet, cliquer sur « Activer le son » si nécessaire, garder la Bibliothèque de base et cliquer sur « Terminer l’installation ». Laisser l’onglet ouvert. Depuis la préparation, ouvrir la Console d’animation.
3. **Programmer une Manche.** Dans « Programme », choisir le Karaoké et garder les réglages par défaut. Pour le Freestyle, choisir le thème « Soirée », le schéma AABB, tous les mots visibles, 8 mesures et 4 mesures par Couplet. Cocher « Dernier métro ». Si le titre manque, vérifier le son de l’Écran de salle, puis cliquer sur « Actualiser le catalogue ». Dans les deux cas, valider avec « Ajouter une Manche ».
4. **Faire entrer les deux Joueurs.** Sur chaque Manette, scanner le QR code de la salle ou ouvrir « Rejoindre une Soirée » sur le même site et saisir le code affiché. Choisir deux pseudos distincts. Quand les deux apparaissent sur la Console, cliquer sur « Lancer la Soirée ».
5. **Faire un Passage en solo.** Sur la première Manette, choisir « Talons aiguilles » au Karaoké ou « Dernier métro » au Freestyle et s’inscrire seul. Dans la Console, cliquer sur « Appeler le suivant ». Sur la Manette appelée, cliquer sur « Je suis prêt ». L’Écran de salle joue le titre et affiche les paroles ou la Grille de rimes.
6. **Voter et finir.** Laisser le Passage aller à son terme. Dès l’ouverture du vote, donner une note de 1 à 5 sur la seconde Manette. Attendre la clôture du vote, terminer la Manche depuis la Console et montrer le Palmarès. Cliquer ensuite sur « Terminer la Soirée » pour afficher le Podium final.

Les deux enregistrements sont fournis dans la Bibliothèque de base. « Talons aiguilles » de Law’ est sous licence CC BY-SA 3.0, avec son fichier de paroles synchronisées. L’Instrumentale « Dernier métro » de CroustyQuizz est sous licence MIT. La télé affiche le crédit pendant la lecture. [Catalogue et licences](../src/main/resources/static/bibliotheque/catalogue.json) · [Parcours de vérification des écrans](../docs/ecrans.md)
