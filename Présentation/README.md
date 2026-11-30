# Présenter CroustyQuizz en visio

Ouvrir le [diaporama HTML](index.html) dans Chrome depuis le dépôt. Une personne partage cet onglet et avance les pages pour le groupe. Sur l’écran privé, garder le [conducteur oral](script-oral.md). Le [PDF de projection](soutenance-v1.0.0.pdf) compte treize pages en 16:9. Le [dossier final](../doc/rendu-final/dossier-v1.0.0.pdf) donne les sources et les attributions.

Les flèches changent de page, les touches Début et Fin vont à la première et à la dernière. Le bouton « Plein écran » agrandit la présentation. Les images, les polices et la vidéo sont locales.

| Chrono | Intervenant | Repère |
|---|---|---|
| 0:00 à 5:00 | Rayen · diapos 1 à 4 | Du QR code au Classement par Équipe, film compris. |
| 5:00 à 10:00 | Harris · diapos 5 à 8 | Les résultats, le Quiz hors v1.0.0, les versions et la relecture. |
| 10:00 à 15:00 | Thibaud · diapos 9 à 13 | Le pilotage, l’architecture, les frameworks, les deux jeux au micro, les contributions et l’IA. |

## Lancer le film à 3:50

À la **diapo 4**, cliquer sur lecture. Rayen commente la minute de Blind test en Équipe en direct, micro ouvert. Le film est muet. À la fin, avancer à la diapo 5 pour Harris. Le [tableau de régie du conducteur](script-oral.md#4--rayen--345-à-500--blind-test-en-équipe) donne les sept repères du film, de 0:00 à 0:50.

En cas de problème de lecture dans le diaporama, ouvrir le [MP4 local](demo-soutenance.mp4). Si la vidéo saccade pendant le partage, rester sur la page 4 du PDF. Rayen peut y raconter le Buzz, la réponse entièrement fausse et les points de la seconde table.

## Remettre les PDF

La release finale doit réunir le dossier et les diapositives. Au contrôle du 30 novembre avant le gel, les deux tags publics étaient v0.1.0 et v0.2.0. Vérification des quatre destinations ci-dessous à compléter après publication de v1.0.0.

- [Release et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0)
- [Diapositives dans Présentation au tag](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf)
- [Diapositives PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf)
- [Dossier PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/dossier-v1.0.0.pdf)

Pour mettre à jour le PDF des diapositives, imprimer `index.html` depuis Chrome avec les arrière-plans, sans en-têtes ni pieds de page : la feuille de style fixe le format 16:9. Pour le dossier, modifier la [source Markdown](../doc/rendu-final/dossier-v1.0.0.md), puis lancer `python3 tools/generer-dossier.py rendu-final`.

## Crédits

Les captures de Karaoké montrent « Talons aiguilles » de Law’, avec les paroles synchronisées par CroustyQuizz. Les polices sont Barlow Condensed et Atkinson Hyperlegible. [Licence de la Chanson](https://creativecommons.org/licenses/by-sa/3.0/) · [Fichiers et licences des polices](../src/main/resources/static/fonts/)

## Lancer une partie de Karaoké ou de Freestyle en direct

**Avant la visio.** Ouvrir le site quelques minutes avant le passage. La première requête peut être lente pendant le réveil du service gratuit de Render. Utiliser la production après livraison de v1.0.0, ou la recette. Prévoir deux Manettes indépendantes, l’une pour l’Interprète, l’autre pour le vote. Deux navigateurs distincts conviennent, ou un navigateur et un téléphone. En visio, partager l’onglet de l’Écran de salle avec son audio. [Production](https://croustyquizz-prod.onrender.com) · [Recette](https://croustyquizz-recette.onrender.com)

1. **Préparer le Lieu.** Depuis l’accueil, créer le compte du Lieu ou se connecter. Dans « Soirées du Lieu », cliquer sur « Préparer une Soirée ». Utiliser la Salle commune créée à l’inscription. Si le Lieu a plusieurs Salles, en choisir une disponible.
2. **Ouvrir la Soirée.** Donner un titre, choisir « Solo » et « Manuel », puis « Créer la Soirée » et « Ouvrir aux Joueurs ». Depuis la préparation, ouvrir l’Écran de salle. Dans cet onglet, cliquer sur « Activer le son » si nécessaire, garder la Bibliothèque de base et cliquer sur « Terminer l’installation ». Laisser l’onglet ouvert. Depuis la préparation, ouvrir la Console d’animation.
3. **Programmer une Manche.** Dans « Programme », choisir le Karaoké et garder les réglages par défaut. Pour le Freestyle, choisir le thème « Soirée », le schéma AABB, tous les mots visibles, 8 mesures et 4 mesures par Couplet. Cocher « Dernier métro ». Si le titre manque, vérifier le son de l’Écran de salle, puis cliquer sur « Actualiser le catalogue ». Dans les deux cas, valider avec « Ajouter une Manche ».
4. **Faire entrer les deux Joueurs.** Sur chaque Manette, scanner le QR code de la salle ou ouvrir « Rejoindre une Soirée » sur le même site et saisir le code affiché. Choisir deux pseudos distincts. Quand les deux apparaissent sur la Console, cliquer sur « Lancer la Soirée ».
5. **Faire un Passage en solo.** Sur la première Manette, choisir « Talons aiguilles » au Karaoké ou « Dernier métro » au Freestyle et s’inscrire seul. Dans la Console, cliquer sur « Appeler le suivant ». Sur la Manette appelée, cliquer sur « Je suis prêt ». L’Écran de salle joue le titre et affiche les paroles ou la Grille de rimes.
6. **Voter et finir.** Laisser le Passage aller à son terme. Dès l’ouverture du vote, donner une note de 1 à 5 sur la seconde Manette. Attendre la clôture du vote, terminer la Manche depuis la Console et montrer le Palmarès. Cliquer ensuite sur « Terminer la Soirée » pour afficher le Podium final.

Les deux enregistrements sont fournis dans la Bibliothèque de base. « Talons aiguilles » de Law’ est sous licence CC BY-SA 3.0, avec son fichier de paroles synchronisées. L’Instrumentale « Dernier métro » de CroustyQuizz est sous licence MIT. La télé affiche le crédit pendant la lecture. [Catalogue et licences](../src/main/resources/static/bibliotheque/catalogue.json) · [Parcours de vérification des écrans](../docs/ecrans.md)
