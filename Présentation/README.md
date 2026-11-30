# Présenter CroustyQuizz en visio

Ouvrir le [diaporama HTML](index.html) dans Chrome depuis le dépôt. Une personne partage cet onglet **avec son audio** et avance les pages pour le groupe. Sur l’écran privé, garder le [conducteur oral](script-oral.md). Le [PDF de projection](soutenance-v1.0.0.pdf) compte quinze pages en 16:9. Le [dossier final](../doc/rendu-final/dossier-v1.0.0.pdf) donne les sources et les attributions.

Les flèches changent de page, les touches Début et Fin vont à la première et à la dernière. Le bouton « Plein écran » agrandit la présentation. Les images, les polices et les trois films sont dans le dépôt.

| Chrono | Intervenant | Repère |
|---|---|---|
| 0:00 à 5:00 | Rayen · diapos 1 à 4 | La Console et l’Assistant, puis le Blind test en Équipe filmé. |
| 5:00 à 10:00 | Harris · diapos 5 à 9 | Les résultats, les Signalements, le Quiz en Solo filmé et la relecture. |
| 10:00 à 15:00 | Thibaud · diapos 10 à 15 | Le pilotage, l’architecture, les frameworks, le Freestyle en vidéo, les contributions et l’IA. |

## Projeter les trois films

Ouvrir le diaporama en plein écran. Au repère convenu, cliquer sur le bouton de lecture de la vidéo. Le film occupe alors la diapositive entière. À la dernière image, le titre et le pied de page réapparaissent. Une pression sur la flèche droite suffit pour poursuivre.

| Diapo 4 · Rayen · départ à 3:50 | Diapo 7 · Harris · départ à 6:45 | Diapo 14 · Thibaud · départ à 12:45 |
|---|---|---|
| 0:00 · QR code et choix de la table | 0:00 · deux Questions, trois Joueurs | 0:00 · ajout de la Manche avec « Dernier métro » |
| 0:10 · lancement du Morceau | 0:08 · Alizé et Noé répondent | 0:06 · code et pseudo de Camille |
| 0:20 · réponse d’Alizé | 0:19 · Sami répond, ses boutons se verrouillent | 0:13 · ouverture et inscription |
| 0:27 · Camille perd aussi le Buzz | 0:23 · Correction en salle | 0:20 · appel et confirmation |
| 0:35 · Noé prend la main | 0:32 · même Réponse, 91 et 63 points | 0:27 · Grille de rimes sur la mesure |
| 0:44 · Révélation | 0:42 · Question de musique, Noé choisit Queen | 0:40 · note de Noé |
| 0:50 · classement, puis Podium par Équipe | 0:52 · Alizé en tête du Classement général | 0:47 · fin du vote, puis Palmarès |

Rayen et Harris commentent chacun 60 secondes de film muet. À 4:50, Rayen passe à la diapo 5 pour Harris. À 7:45, Harris passe à la diapo 8 sur les versions. Thibaud commente les 55 secondes de Freestyle et laisse entendre l’Instrumentale pendant la Grille. À 13:40, passer au tableau des contributions. [Commentaire de Rayen](script-oral.md#repères-du-blind-test) · [Commentaire de Harris](script-oral.md#repères-du-quiz) · [Commentaire de Thibaud](script-oral.md#repères-du-freestyle)

En cas de problème de lecture, ouvrir le film local correspondant. Si le partage saccade, montrer l’affiche du PDF. En page 4, Rayen peut expliquer pourquoi Camille perd le Buzz quand Alizé se trompe. En page 7, Harris peut montrer les deux votes pour « 5 » en salle et les 91 points sur la Manette d’Alizé. En page 14, Thibaud peut désigner le deuxième temps de la mesure, puis raconter le vote de Noé. [Film du Blind test](demo-soutenance.mp4) · [Film du Quiz](demo-quiz.mp4) · [Film du Freestyle](demo-freestyle.mp4)

## Remettre les PDF

Utiliser ces supports à quatre modes si la première Manche de Quiz entre dans la livraison et que l’Animateur peut la programmer depuis la Console. [Première Manche de Quiz](https://github.com/Tibxla/croustyquizz/pull/147) · [Choix du Quiz dans la Console](https://github.com/Tibxla/croustyquizz/pull/371)

Les mesures du gel du 30 novembre correspondent au [commit a3b23a23](https://github.com/Tibxla/croustyquizz/commit/a3b23a23). Le tag v1.0.0 attend l’accord de Thibaud pour la livraison sur main. Les quatre liens de remise pourront être vérifiés après la publication des deux PDF sur la release.

- [Release et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0)
- [Diapositives dans Présentation au tag](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf)
- [Diapositives PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf)
- [Dossier PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/dossier-v1.0.0.pdf)

Pour mettre à jour le PDF des diapositives, imprimer `index.html` depuis Chrome avec les arrière-plans, sans en-têtes ni pieds de page : la feuille de style fixe le format 16:9. Pour le dossier, modifier la [source Markdown](../doc/rendu-final/dossier-v1.0.0.md), puis lancer `python3 tools/generer-dossier.py rendu-final`.

## Crédits

Les captures de Karaoké montrent « Talons aiguilles » de Law’, avec les paroles synchronisées par CroustyQuizz. Le film de Freestyle utilise « Dernier métro » de CroustyQuizz, à 120 BPM, sous licence MIT. La musique a été synchronisée au montage. Les polices sont Barlow Condensed et Atkinson Hyperlegible. [Licence de la Chanson](https://creativecommons.org/licenses/by-sa/3.0/) · [Fichiers et licences des polices](../src/main/resources/static/fonts/)

## Lancer une partie de Karaoké ou de Freestyle en direct

**Avant la visio.** Ouvrir le site quelques minutes avant le passage. La première requête peut être lente pendant le réveil du service gratuit de Render. Utiliser la production après livraison de v1.0.0, ou la recette. Prévoir deux Manettes indépendantes, l’une pour l’Interprète, l’autre pour le vote. Deux navigateurs distincts conviennent, ou un navigateur et un téléphone. En visio, partager l’onglet de l’Écran de salle avec son audio. [Production](https://croustyquizz-prod.onrender.com) · [Recette](https://croustyquizz-recette.onrender.com)

1. **Préparer le Lieu.** Depuis l’accueil, créer le compte du Lieu ou se connecter. Dans « Soirées du Lieu », cliquer sur « Préparer une Soirée ». Utiliser la Salle commune créée à l’inscription. Si le Lieu a plusieurs Salles, en choisir une disponible.
2. **Ouvrir la Soirée.** Donner un titre, choisir « Solo » et « Manuel », puis « Créer la Soirée » et « Ouvrir aux Joueurs ». Depuis la préparation, ouvrir l’Écran de salle. Dans cet onglet, cliquer sur « Activer le son » si nécessaire, garder la Bibliothèque de base et cliquer sur « Terminer l’installation ». Laisser l’onglet ouvert. Depuis la préparation, ouvrir la Console d’animation.
3. **Programmer une Manche.** Dans « Programme », choisir le Karaoké et garder les réglages par défaut. Pour le Freestyle, choisir le thème « Soirée », le schéma AABB, tous les mots visibles, 8 mesures et 4 mesures par Couplet. Cocher « Dernier métro ». Si le titre manque, vérifier le son de l’Écran de salle, puis cliquer sur « Actualiser le catalogue ». Dans les deux cas, valider avec « Ajouter une Manche ».
4. **Faire entrer les deux Joueurs.** Sur chaque Manette, scanner le QR code de la salle ou ouvrir « Rejoindre une Soirée » sur le même site et saisir le code affiché. Choisir deux pseudos distincts. Quand les deux apparaissent sur la Console, cliquer sur « Lancer la Soirée ».
5. **Faire un Passage en solo.** Sur la première Manette, choisir « Talons aiguilles » au Karaoké ou « Dernier métro » au Freestyle et s’inscrire seul. Dans la Console, cliquer sur « Appeler le suivant ». Sur la Manette appelée, cliquer sur « Je suis prêt ». L’Écran de salle joue le titre et affiche les paroles ou la Grille de rimes.
6. **Voter et finir.** Laisser le Passage aller à son terme. Dès l’ouverture du vote, donner une note de 1 à 5 sur la seconde Manette. Attendre la clôture du vote, terminer la Manche depuis la Console et montrer le Palmarès. Cliquer ensuite sur « Terminer la Soirée » pour afficher le Podium final.

Les deux enregistrements sont fournis dans la Bibliothèque de base. « Talons aiguilles » de Law’ est sous licence CC BY-SA 3.0, avec son fichier de paroles synchronisées. L’Instrumentale « Dernier métro » de CroustyQuizz est sous licence MIT. La télé affiche le crédit pendant la lecture. [Catalogue et licences](../src/main/resources/static/bibliotheque/catalogue.json) · [Parcours de vérification des écrans](../docs/ecrans.md)
