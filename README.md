# CroustyQuizz

[![Version : 0.2.0](https://img.shields.io/badge/version-0.2.0-blue)](https://github.com/Tibxla/croustyquizz/releases/tag/v0.2.0)
[![Licence MIT](https://img.shields.io/badge/licence-MIT-green)](LICENSE)
[![CI](https://github.com/Tibxla/croustyquizz/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/Tibxla/croustyquizz/actions/workflows/ci.yml)
[![Couverture des lignes (JaCoCo)](https://raw.githubusercontent.com/Tibxla/croustyquizz/mesures-qualite/develop/couverture.svg)](https://github.com/Tibxla/croustyquizz/actions/workflows/ci.yml?query=branch%3Adevelop)
[![Alertes PMD](https://raw.githubusercontent.com/Tibxla/croustyquizz/mesures-qualite/develop/qualite.svg)](https://github.com/Tibxla/croustyquizz/actions/workflows/ci.yml?query=branch%3Adevelop)

**Des soirées Quiz, Blind test, Karaoké et Freestyle pour les bars, jouées depuis le téléphone de chaque client.**

L'animateur pilote la soirée depuis un ordinateur, la salle suit sur la télé, et chaque client joue en scannant un QR code. Personne n'installe d'application ni ne crée de compte pour jouer.
Pour organiser une Soirée, l'Animateur se connecte au compte de son Lieu.

![L'Écran de salle pendant un Karaoké : les paroles défilent en mesure, la file d'attente et le QR code restent visibles.](docs/images/ecran-de-salle-karaoke.png)

## Comment ça marche

Une Soirée se joue sur trois écrans qui restent synchronisés en temps réel.

| La **Console d'animation** | La **Manette** | L'**Écran de salle** |
|---|---|---|
| Sur l'ordinateur du bar. L'animateur prépare le programme, lance les Manches, appelle les chanteurs et garde la main à tout moment. | Sur le téléphone de chaque client, ouvert par le QR code. On s'inscrit, on buzze, on vote. | Sur la télé du bar, lisible à cinq mètres dans la pénombre. Paroles, file d'attente, scores et podium. |

<table>
  <tr>
    <td valign="top" width="72%"><img src="docs/images/console-file-attente.png" alt="La Console d'animation : la file d'attente du Karaoké à gauche, le catalogue et le programme à droite."><br><sub>La Console d'animation pendant un Karaoké</sub></td>
    <td valign="top" width="28%"><img src="docs/images/manette-vote.png" alt="La Manette pendant le Vote du public : une note de 1 à 5 et le bouton « Envoyer ma note »."><br><sub>La Manette pendant le Vote du public</sub></td>
  </tr>
</table>

## Les Modes de jeu

| Mode | Le principe | État |
|---|---|---|
| **Karaoké** | Les clients choisissent une chanson depuis leur téléphone et prennent leur place dans la file d'attente, seuls ou à plusieurs. La télé affiche les paroles synchronisées, puis la salle note chaque passage. Palmarès en fin de Manche. | Jouable |
| **Blind test** | Un extrait démarre, le premier qui buzze propose le titre et l'artiste. Les fautes de frappe et les articles sont tolérés, et l'animateur peut trancher. | Jouable |
| **Freestyle** | Un instrumental, une grille de mots qui riment, et chacun son couplet. La salle vote pour le meilleur. | En cours d'intégration |
| **Quiz** | Des questions à choix sur les téléphones, des points pour les plus rapides. | En cours de développement |

Une Soirée enchaîne plusieurs Manches, du même mode ou non. À la fin, un Podium final récompense les meilleurs joueurs de toute la soirée.

> Certaines fonctions présentées ici (la Bibliothèque de base, le chant à plusieurs, le Podium final, le Pilotage Automatique complet) sont en cours de relecture et arrivent avec la version 1.0.0.

## Pensé pour un vrai bar

- **Rien à installer** : une page web sur le téléphone, ouverte par un QR code ou un code de six caractères.
- **Temps réel** : un buzz ou un vote apparaît à l'instant sur la télé et sur la Console, et un téléphone qui perd le réseau retrouve la partie en cours.
- **Pilotage manuel ou automatique** : en Pilotage Automatique, la soirée enchaîne seule les passages et les Manches, et le gérant peut servir au comptoir.
- **Musique libre fournie** : une Bibliothèque de base de morceaux sous licence libre (Musique d'attente, chansons de karaoké avec leurs paroles), avec le crédit de chaque titre affiché. Le bar peut aussi utiliser ses propres fichiers.
- **Tenue en charge** : le vote d'un passage est testé avec soixante téléphones à la fois.

<img src="docs/images/ecran-de-salle-podium.png" alt="Le Podium final sur l'Écran de salle." width="62%">

## Essayer

- **En ligne** : la version de développement tourne sur [croustyquizz-recette.onrender.com](https://croustyquizz-recette.onrender.com), la dernière version livrée sur [croustyquizz-prod.onrender.com](https://croustyquizz-prod.onrender.com). Ce sont des hébergements gratuits : la première page peut mettre une minute à répondre, le temps que le serveur se réveille.
- **Sur ta machine** : voir « Lancer le projet » ci-dessous. Une Soirée de démonstration se joue dans trois onglets, sans compte : la marche à suivre est dans [`docs/ecrans.md`](docs/ecrans.md).

## Sous le capot

```mermaid
flowchart LR
    Console["Console d'animation<br/>(ordinateur)"]
    Manettes["Manettes<br/>(téléphones)"]
    Salle["Écran de salle<br/>(télé)"]
    Serveur["Spring Boot<br/>HTTP + WebSocket STOMP"]
    Base[("PostgreSQL")]
    Console <--> Serveur
    Manettes <--> Serveur
    Salle <--> Serveur
    Serveur <--> Base
```

- **Back** : Java 21 et Spring Boot 4, en une seule application découpée par domaine (`karaoke`, `blindtest`, `quiz`, `freestyle`, `manche`…). Base PostgreSQL versionnée par Flyway.
- **Temps réel** : WebSocket et STOMP. Chaque écran reçoit sa propre vue, sans rien de ce qu'il ne doit pas voir : la réponse d'un Blind test ne quitte jamais la Console avant la Révélation.
- **Front** : HTML, CSS et JavaScript servis par Spring Boot, sans framework ni étape de build.
- **Contrats d'abord** : chaque échange HTTP et chaque événement est décrit dans [`docs/api/`](docs/api/README.md) (OpenAPI et AsyncAPI). Les tests comparent les réponses à ces contrats, et la CI valide leurs exemples.
- **Qualité** : près d'un millier de tests Java exécutés à chaque build (avec un PostgreSQL jetable par Testcontainers), plusieurs centaines de tests JavaScript, la couverture mesurée par JaCoCo et des alertes PMD bloquantes. Les décisions d'architecture sont consignées dans [`docs/adr/`](docs/adr/).

## Lancer le projet

Il faut **Git**, un **JDK 21** ou plus récent et **Docker** en marche. Maven n'est pas nécessaire : le projet fournit son lanceur `mvnw`.

```bash
git clone https://github.com/Tibxla/croustyquizz.git
cd croustyquizz
git config core.hooksPath .githooks   # une fois : vérifie le format des messages de commit
./mvnw spring-boot:run
```

L'application démarre sa base PostgreSQL toute seule et répond sur http://localhost:8080. Le premier lancement télécharge les dépendances, ce qui prend quelques minutes. Les tests se lancent avec `./mvnw verify`.

Installation pas à pas (Windows compris), tests des contrats et des écrans, indicateurs de qualité, livraison : tout est dans le [guide de développement](docs/developpement.md).

## L'équipe

Projet de groupe du M1 MIAGE de l'Université Paris Nanterre.

| Étudiant | Compte | Fonctionnalité majeure |
|---|---|---|
| Thibaud Thomas-Lamotte | [Tibxla](https://github.com/Tibxla) | Karaoké : file d'attente, passages, paroles synchronisées et Vote du public |
| Harris Hamadache | [Piyakabib](https://github.com/Piyakabib) | Quiz : questions, réponses, correction et calcul des points |
| Rayen Ndiaye | [nRayen](https://github.com/nRayen) | Blind test : morceaux, buzz, correction et calcul des points |

## Pour aller plus loin

- [`docs/developpement.md`](docs/developpement.md) : installer, tester, mesurer la qualité, livrer.
- [`CONTRIBUTING.md`](CONTRIBUTING.md) : branches, format des commits, pull requests. À lire avant le premier commit.
- [`GLOSSARY.md`](GLOSSARY.md) : le vocabulaire du projet (Soirée, Manche, Manette, Passage…).
- [`AGENTS.md`](AGENTS.md) : propriétaires des packages et façon de coder un Mode de jeu.
- [`docs/api/`](docs/api/README.md) : contrats HTTP et événements temps réel.
- [`docs/adr/`](docs/adr/) : décisions d'architecture.
- [`docs/conception/`](docs/conception/) : diagrammes de classes.
- [`docs/ecrans.md`](docs/ecrans.md) : fonctionnement des trois écrans et recettes à jouer dans un navigateur.
- [PRD (issue #2)](https://github.com/Tibxla/croustyquizz/issues/2) : user stories et décisions de conception.

<details>
<summary>Dossiers de rendu du cours</summary>

Les dossiers demandés par le cours sont dans `doc/` ; `docs/` garde la documentation technique.

- **Rendu 1, dossier de lancement** : [source Markdown](doc/rendu-1/dossier-lancement.md) et [PDF](doc/rendu-1/dossier-lancement.pdf).
- **Rendu 2, version v0.1.0** : [source Markdown](doc/rendu-2/dossier-v0.1.0.md), [PDF](doc/rendu-2/dossier-v0.1.0.pdf) et [release](https://github.com/Tibxla/croustyquizz/releases/tag/v0.1.0).
- **Rendu 3, version v0.2.0** : [source Markdown](doc/rendu-3/dossier-v0.2.0.md), [PDF](doc/rendu-3/dossier-v0.2.0.pdf) et [release](https://github.com/Tibxla/croustyquizz/releases/tag/v0.2.0).
- **Rendu final, préparation de la v1.0.0** : [dossier PDF](doc/rendu-final/dossier-v1.0.0.pdf), [diapositives PDF](Présentation/soutenance-v1.0.0.pdf) et [supports de soutenance](Présentation/).

La régénération des PDF est décrite dans le [guide de développement](docs/developpement.md#dossiers-de-rendu).

</details>

## Licence

Le code et la banque initiale de Questions de Quiz sont distribués sous [licence MIT](LICENSE). Le Freestyle utilise un extrait de Lexique 3.83 (CC BY-SA 4.0) : voir [`src/main/resources/freestyle/LISEZMOI.md`](src/main/resources/freestyle/LISEZMOI.md). Tout lot externe de Questions de Quiz importé depuis [OpenQuizzDB](https://www.openquizzdb.org) (Philippe Bresoux) est sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr), partagé dans les mêmes conditions (ADR 0008).
