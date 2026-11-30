---
status: accepted
---

# Lire les Instrumentales de Freestyle sur l’ordinateur de l’Écran de salle

Le 24 novembre 2026, Tibxla amende le catalogue prévu dans [#70](https://github.com/Tibxla/croustyquizz/issues/70). Le Freestyle suit l’[ADR 0007](0007-source-audio-du-karaoke.md) pour la musique. Les fichiers audio du Lieu restent sur l’ordinateur de l’Écran de salle et hors du dépôt.

L’Écran de salle cherche un sous-dossier direct « Instrumentales » dans le dossier de musique choisi, sans tenir compte de la casse ni des accents. Il lit le titre et le tempo dans un nom comme `Titre [92 bpm].mp3`, avec un départ du beat à 0 ms par défaut. Une entrée de `instrumentales.json`, associée au nom exact du fichier audio, a priorité sur ces valeurs. La fiche déclare un titre, un tempo entier en battements par minute et un départ du beat en millisecondes depuis le début du fichier. Un fichier sans fiche exploitable est écarté.

L’Écran de salle déclare les fiches disponibles au serveur, dans la Soirée. Chaque fiche porte un identifiant opaque qui permet à l’écran de retrouver le fichier local. La déclaration transporte cet identifiant, les trois champs de la fiche et la durée mesurée du fichier (voir plus bas). Le serveur compose la Grille de rimes et garde la fin du Passage avec l’`Horloge`. La balle et l’affichage des mots suivent la position de lecture locale de l’Instrumentale, selon la décision du 15 novembre.

## Durée et lecteur désigné

Le 25 novembre 2026, la relecture de #200 complète cette décision.

La fiche déclarée porte aussi la durée du fichier, que l’Écran de salle mesure en lisant ses métadonnées. Un fichier de durée inconnue est écarté. Le serveur refuse une Manche ou une inscription dont la Grille, départ du beat compris, finit après la fin de l’Instrumentale, et ne tire jamais une telle Instrumentale au hasard.

L’identifiant opaque est une empreinte du chemin relatif au sous-dossier « Instrumentales », de la taille du fichier et de sa fiche. Il ne dépend ni du nom du dossier choisi, ni de la date de modification, ni de la durée mesurée, qui peut varier d’un navigateur à l’autre.

Comme au Karaoké, un seul Écran de salle joue la musique. La fenêtre qui déclare son dossier devient le lecteur désigné de la Soirée : c’est donc la dernière à avoir choisi son dossier. Les autres Écrans de salle affichent la Grille sans jouer. La désignation accompagne la déclaration, et non une commande de Manche comme `DesignerLecteurChanson`, parce que les fiches sont déclarées avant que la Manche existe.

## Bibliothèque de base (#270)

La [Bibliothèque de base](0011-bibliotheque-de-base-de-musique-libre.md) livre trois Instrumentales originales. L’Écran de salle déclare leur fiche avec le tempo, le départ du beat et la durée du catalogue. Sans dossier du Lieu, il envoie la déclaration dès que le son est autorisé et que la connexion est synchronisée. Avec un dossier, ses fiches s’ajoutent à celles de la Bibliothèque de base. En cas de même titre ou de même nom de fichier, le fichier lisible du Lieu l’emporte dans les choix proposés. Le rapprochement ignore les accents, la casse, la ponctuation et le tempo écrit entre crochets dans le nom de fichier.

L’identifiant d’une Instrumentale de base dépend du chemin dans le catalogue, de la taille et de la fiche. Un Passage déjà inscrit garde son identifiant, son fichier et sa Grille lorsqu’un homonyme du Lieu arrive. L’Écran désigné lit les fichiers de base par leur URL, les fichiers du Lieu depuis le dossier. Le pied affiche le crédit d’une Instrumentale de base pendant sa lecture et en pause. La dernière fenêtre qui déclare ses fiches reste le lecteur désigné.
