# Présenter CroustyQuizz en visio

Pour projeter, ouvrir le [diaporama HTML](index.html) dans Chrome depuis le dépôt. Sur l’écran privé, garder le [conducteur oral](script-oral.md). Le [PDF des diapositives](soutenance-v1.0.0.pdf) compte douze pages au format 16:9. Le [dossier final](../doc/rendu-final/dossier-v1.0.0.pdf) reprend les sources, les attributions et les mesures de qualité.

Une personne partage l’onglet avec son audio et avance les diapos pour le groupe. Les flèches changent de page. Les touches Début et Fin vont à la première et à la dernière. Le bouton « Plein écran » agrandit la présentation. Les images, les polices et la vidéo sont locales.

| Chrono | Intervenant | Repère |
|---|---|---|
| 0:00 à 5:00 | Rayen · diapos 1 à 3 | Du bar au premier Buzz en Équipe. |
| 5:00 à 10:00 | Harris · diapos 4 à 7 | Les résultats, le Quiz hors v1.0.0, les versions et la relecture. |
| 10:00 à 15:00 | Thibaud · diapos 8 à 12 | Les pilotages, le serveur, le micro, la démo et les contributions. |

## Lancer le film à 13:00

À la **diapo 11**, cliquer sur lecture. Le film occupe toute la diapo et revient à son emplacement au bout de 55 secondes. Il reste quinze secondes pour commenter le résultat avant la dernière diapo. En cas de difficulté avec l’onglet, partager le [MP4 local](demo-soutenance.mp4). Si la vidéo saccade, afficher la même page dans le PDF et raconter les trois gestes à partir de l’image fixe.

| Temps du film | Ce que le jury doit suivre |
|---|---|
| 0 à 13 s | L’Animateur programme l’Instrumentale « Dernier métro ». Camille rejoint la Soirée. |
| 13 à 27 s | Camille s’inscrit depuis sa Manette. L’Animateur l’appelle. Elle confirme. |
| 27 à 40 s | Sur l’Écran de salle, les rimes changent en rythme. Laisser entendre la musique. |
| 40 à 55 s | Noé vote depuis une autre Manette. La salle affiche Camille à 5 sur 5 pour un vote. |

La captation suit une seule Soirée en Format Solo et Pilotage Manuel sur la révision `5743b05a`. Les navigateurs utilisaient la même application locale et la même base. Le montage raccourcit l’attente de clôture du vote et recale l’Instrumentale. Les titres de séquence permettent de suivre le film sans son.

## Remettre les PDF

La release finale doit réunir le dossier et les diapositives. Au contrôle du 30 novembre avant le gel, les deux tags publics étaient v0.1.0 et v0.2.0. Vérification des quatre destinations ci-dessous à compléter après publication de v1.0.0.

- [Release et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0)
- [Diapositives dans Présentation au tag](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf)
- [Diapositives PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf)
- [Dossier PDF en pièce jointe](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/dossier-v1.0.0.pdf)

Après une retouche, imprimer le diaporama depuis Chrome, avec les arrière-plans, sans en-têtes ni pieds de page du navigateur. La feuille de style définit le format. Pour le dossier, modifier la [source Markdown](../doc/rendu-final/dossier-v1.0.0.md), puis lancer `python3 tools/generer-dossier.py rendu-final` à la racine du dépôt.

## Crédits

« Dernier métro », CroustyQuizz, licence MIT. Les captures du Karaoké montrent « Talons aiguilles » de Law’, avec les paroles synchronisées par CroustyQuizz. Les polices sont Barlow Condensed et Atkinson Hyperlegible. [Licence de la Chanson](https://creativecommons.org/licenses/by-sa/3.0/) · [Fichiers et licences des polices](../src/main/resources/static/fonts/)
