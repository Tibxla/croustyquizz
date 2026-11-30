# CroustyQuizz

**Dossier final · M1 MIAGE, Université Paris Nanterre · 2026-2027**  
Rayen Ndiaye, Harris Hamadache et Thibaud Thomas-Lamotte

<div class="encadre">

**Version de remise** · v1.0.0. Le périmètre retenu comprend le Blind test en Solo ou en Équipe, le Karaoké et le Freestyle. Le Quiz reste en cours, hors v1.0.0.

**Remise au jury** · [Release et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0) · [Diapositives PDF dans Présentation](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf) · [Diapositives PDF de la release](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf).

**État des liens** · Au relevé du 30 novembre 2026, avant le gel, GitHub publiait les tags v0.1.0 et v0.2.0. La vérification des liens de remise reste à compléter après publication du tag final. Les mesures de ce dossier portent sur [develop au commit 5743b05a](https://github.com/Tibxla/croustyquizz/tree/5743b05a94ccab9e9f20bc5891867ff1f6dc0c82).

</div>

## Le besoin d’un Lieu

Un jeudi soir, le gérant d’un bar veut proposer un Blind test, puis laisser le micro aux clients qui veulent chanter. Il doit aussi tenir le comptoir. Comment accueillir une nouvelle table en cours de partie, passer au jeu suivant et garder les résultats de la Soirée ?

Le gérant choisit la Salle et prépare un programme de Manches. L’Animateur pilote le jeu depuis sa Console d’animation. Chaque Joueur scanne le QR code sur la télé ou saisit le code de la Soirée, choisit son pseudo et garde la même Manette sur son téléphone. L’Écran de salle donne au public les paroles, le nom de la personne qui a la main et les résultats, selon la Manche en cours. Le Freestyle, retenu lors de l’étude des activités d’un Lieu, réutilise ce matériel pour une improvisation que la salle peut départager. [Étude du projet](https://github.com/Tibxla/croustyquizz/pull/64)

## D’un jalon au suivant

| Jalon | Ce que le jury peut retrouver |
|---|---|
| Rendu 1 · 10 novembre | Les besoins des Lieux, les scénarios de jeu, la répartition initiale et le protocole d’usage de l’IA. |
| v0.1.0 · 18 novembre | Le fonctionnement commun des Manches, les premiers échanges entre écrans et la livraison de l’application. |
| v0.2.0 · 25 novembre | Une Chanson, un Passage et le Vote du public sur les trois écrans du Karaoké. Le Blind test dispose déjà de ses règles côté serveur. |
| v1.0.0 · périmètre final | Trois modes de jeu, le Format Équipe, les Salles d’un même Lieu, le Libre-service et l’Heure de fin. |

Les dossiers intermédiaires conservent les scénarios et les mesures de chaque jalon. Les tags permettent de retrouver le code correspondant. [Dossiers précédents](https://github.com/Tibxla/croustyquizz/tree/v0.2.0/doc) · [Release v0.1.0](https://github.com/Tibxla/croustyquizz/releases/tag/v0.1.0) · [Release v0.2.0](https://github.com/Tibxla/croustyquizz/releases/tag/v0.2.0)

<!-- page -->

# Une Soirée, du comptoir au Podium

## Préparer et accueillir

Le Lieu peut accueillir une Soirée dans la grande salle et une autre dans une box. En Pilotage Manuel, l’Animateur choisit quand avancer. En Automatique, les Manches s’enchaînent. En Libre-service, les Joueurs conduisent la séance. L’Animateur garde accès à la Console. Il peut fixer une Heure de fin pour une réservation. À l’heure prévue, la Manche s’arrête et la salle affiche le Podium. [Salles et Libre-service](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0014-salles-et-pilotage-libre-service.md) · [Heure de fin](https://github.com/Tibxla/croustyquizz/pull/320)

En Format Équipe, le Joueur choisit son Équipe à l’arrivée. Selon le réglage, les Joueurs peuvent aussi créer leur propre Équipe ou rejoindre l’une de celles que l’Animateur a préparées. Quand le jeu commence, chacun garde son Équipe. Un retardataire peut encore entrer et jouer pour sa table. [Choix à l’arrivée](https://github.com/Tibxla/croustyquizz/pull/348) · [Gestion des Équipes](https://github.com/Tibxla/croustyquizz/pull/351)

## Ce que voit le Joueur

| Mode | Geste du Joueur | Effet dans la salle |
|---|---|---|
| Blind test | Alizé reconnaît l’extrait, buzze et propose « Around the World » et « Daft Punk ». | Le titre vaut 60 points et les artistes se partagent 40 points. En Équipe, seule la personne qui a la main saisit la proposition. Si elle se trompe entièrement, toute sa table attend le Morceau suivant. |
| Karaoké | Le Joueur choisit sa Chanson, rejoint la File d’attente et confirme qu’il est prêt. | Les paroles suivent la musique. Après le Passage, les autres Joueurs donnent une note de 1 à 5. La salle peut retrouver le Palmarès du Karaoké à la fin de la Soirée. |
| Freestyle | L’Interprète choisit une Instrumentale et prend le micro. | La salle suit la Grille de rimes au tempo. Pour un Passage solo, le public donne une note. À plusieurs, il vote pour un Interprète. |

Le Classement général cumule les points du Blind test par Joueur ou par Équipe. Le Palmarès musical garde son propre résultat. Un Passage noté 5 sur 5 peut donc arriver en tête du Freestyle sans modifier le Podium des points. [Règles du Format Équipe](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0015-format-equipe.md) · [Palmarès du Karaoké](https://github.com/Tibxla/croustyquizz/pull/360)

**Après la Soirée.** Le Joueur peut donner son Consentement pour devenir Contact du Lieu. L’Animateur peut alors préparer une Campagne SMS. Le compte d’essai Twilio envoie un message type à un destinataire vérifié. Le texte composé et son lien de désinscription restent consultables dans l’aperçu. [Consentement](https://github.com/Tibxla/croustyquizz/pull/302) · [Choix du compte d’essai](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0013-prestataire-sms.md)

**Quiz en cours, hors v1.0.0.** Le choix est masqué pour la version finale. Harris a proposé des Questions chronométrées, une correction et des variantes à points fixes ou par élimination. Les deux demandes de fusion sont ouvertes au relevé. [Première Manche](https://github.com/Tibxla/croustyquizz/pull/147) · [Variantes](https://github.com/Tibxla/croustyquizz/pull/156) · [Masquage du choix](https://github.com/Tibxla/croustyquizz/pull/349)

<!-- page -->

# Contributions et travail collaboratif

| Fonctionnalité | Thibaud (Tibxla) | Harris (Piyakabib) | Rayen (nRayen) |
|---|---|---|---|
| Soirée et Équipes | Lieu, Salles et pilotage. [#183](https://github.com/Tibxla/croustyquizz/pull/183) · [#227](https://github.com/Tibxla/croustyquizz/pull/227) · [#318](https://github.com/Tibxla/croustyquizz/pull/318) · [#319](https://github.com/Tibxla/croustyquizz/pull/319) | | Accès, choix et gestion des Équipes. [#38](https://github.com/Tibxla/croustyquizz/pull/38) · [#348](https://github.com/Tibxla/croustyquizz/pull/348) · [#351](https://github.com/Tibxla/croustyquizz/pull/351) |
| Blind test | | | Buzz, arbitrage, écrans, jeu en Équipe. [#212](https://github.com/Tibxla/croustyquizz/pull/212) · [#297](https://github.com/Tibxla/croustyquizz/pull/297) · [#353](https://github.com/Tibxla/croustyquizz/pull/353) |
| Manches et temps réel | Règles communes et diffusion aux écrans. [#30](https://github.com/Tibxla/croustyquizz/pull/30) · [#83](https://github.com/Tibxla/croustyquizz/pull/83) | | |
| Karaoké et Freestyle | Passages, votes et Palmarès. [#129](https://github.com/Tibxla/croustyquizz/pull/129) · [#154](https://github.com/Tibxla/croustyquizz/pull/154) · [#200](https://github.com/Tibxla/croustyquizz/pull/200) · [#341](https://github.com/Tibxla/croustyquizz/pull/341) | | |
| Compte et contacts | Compte Animateur, Contacts, SMS. [#166](https://github.com/Tibxla/croustyquizz/pull/166) · [#302](https://github.com/Tibxla/croustyquizz/pull/302) · [#303](https://github.com/Tibxla/croustyquizz/pull/303) | | |
| Classement | Classement général et Podium. [#190](https://github.com/Tibxla/croustyquizz/pull/190) · [#193](https://github.com/Tibxla/croustyquizz/pull/193) | | Classement par Équipe. [#352](https://github.com/Tibxla/croustyquizz/pull/352) |
| Quiz · hors v1.0.0 | Premier contrat. [#37](https://github.com/Tibxla/croustyquizz/pull/37) | Questions et variantes, en cours. [#147](https://github.com/Tibxla/croustyquizz/pull/147) · [#156](https://github.com/Tibxla/croustyquizz/pull/156) | |

Les cellules renseignées indiquent les auteurs des PR fusionnées, à l’exception des deux propositions de Harris sur le Quiz. Au lancement, Harris avait aussi reçu la responsabilité du compte Animateur et du Classement général. Thibaud a porté leurs implémentations fusionnées. [Répartition initiale](https://github.com/Tibxla/croustyquizz/blob/v0.1.0/doc/rendu-1/dossier-lancement.md)

## Une correction avant la fusion

L’issue #178 confiait les écrans du Blind test à Rayen. Sur sa branche, il a relié Manette, Console et Écran de salle. Dans la PR #212, Thibaud a signalé qu’une erreur de lecture renvoyait vers un bouton « Activer le son » devenu invisible. Il a demandé des corrections puis approuvé. Les tests de construction et de contrats sont passés. La fusion a rendu ce travail disponible sur develop. [Issue #178](https://github.com/Tibxla/croustyquizz/issues/178) · [Relecture du Blind test](https://github.com/Tibxla/croustyquizz/pull/212)

Chaque issue a une branche de travail. Le tourniquet désigne le premier relecteur. Rayen relit Harris, Thibaud relit Rayen et Harris relit Thibaud. Une approbation et les vérifications automatiques, la CI, précèdent la fusion. Au relevé du 30 novembre avant le gel, GitHub comptait **174 issues**, dont 155 closes, et **179 PR fusionnées** sur l’ensemble du dépôt. [Règles de contribution](https://github.com/Tibxla/croustyquizz/blob/5743b05a/CONTRIBUTING.md) · [Issues](https://github.com/Tibxla/croustyquizz/issues) · [Demandes de fusion](https://github.com/Tibxla/croustyquizz/pulls)

## Usage déclaré de l’IA

Le dépôt donne les mêmes consignes aux assistants de code (`AGENTS.md`, skills partagés de `.agents/skills`), qu'ils s'appellent Claude Code, Codex ou Antigravity. Thibaud a construit l'essentiel de sa part avec des agents. Il fixe les priorités, tranche les décisions de produit et d'architecture, et donne seul son accord pour livrer sur `main`. Claude Code orchestre le travail : il découpe les issues, rédige les consignes de chaque lot, relit les modifications et les captures d'écran, intègre les PR et prépare les relectures de celles de l'équipe. Codex écrit l'essentiel du code, des tests et des textes de ces lots, et contre-relit les modifications importantes. Tout est committé sous le compte de Thibaud, qui en reste responsable. Les supports de cette soutenance ont été préparés de la même manière, puis relus par l'équipe. Rayen et Harris disposent des mêmes consignes ; chacun reste l'auteur et le responsable de ce qui est fusionné sous son compte.

<!-- page -->

# Architecture et choix du framework

Quand deux Joueurs reconnaissent le même morceau, une seule personne doit pouvoir répondre. La décision est prise dans une application Java commune à toutes les Manettes. La base PostgreSQL conserve les décisions de la Soirée. La télé peut ainsi afficher le nom du Joueur qui a la main pendant que lui seul voit les champs à remplir. [Règles du Blind test](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0009-deroulement-du-blind-test.md)

<figure class="architecture">
<div><strong>MANETTE</strong><br>Alizé appuie sur le Buzz. Son téléphone envoie sa demande au serveur.</div>
<p class="arrow">↓</p>
<div><strong>APPLICATION SPRING BOOT ET BASE POSTGRESQL</strong><br>Le serveur décide qui a la main, enregistre la décision et prépare les vues.</div>
<p class="arrow">↓</p>
<div><strong>CONSOLE, MANETTES ET ÉCRAN DE SALLE</strong><br>La connexion WebSocket reste ouverte. Chaque écran reçoit les informations qui le concernent.</div>
<figcaption>Sur la télé, le public voit les parties du Morceau à mesure que les Joueurs les trouvent. La Révélation dévoile ce qui reste.</figcaption>
</figure>

## Une application à lancer pour l’équipe

Spring Boot réunit le serveur Java et les pages HTML et JavaScript. L’équipe construit et lance une seule application. À l’intérieur, chaque mode porte ses règles. Karaoké et Freestyle réutilisent la File d’attente, l’appel de l’Interprète et la confirmation du Passage. Un changement sur l’ordre des Buzz reste propre au Blind test. [Choix du navigateur](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0001-front-sans-chaine-de-build.md) · [Socle des Manches](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0006-commandes-de-manche-et-vues-par-blocs.md)

## Se mettre d’accord avant d’écrire les deux côtés

Avant de modifier un échange, l’équipe consigne dans le dépôt ce que le Joueur envoie et ce que chaque appareil reçoit. OpenAPI décrit les commandes HTTP et leurs réponses. AsyncAPI décrit les événements diffusés aux écrans. L’exemple du Buzz prévoit ce qui arrive si quelqu’un d’autre a déjà la main. Il sert à la personne qui programme la Manette comme à celle qui vérifie le serveur. [Décision sur les contrats](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0003-contrats-api-http-et-evenements-stomp.md) · [Exemple du Blind test](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/api/exemples/parcours-blindtest.yaml)

Si le téléphone perd le réseau, les commandes sont suspendues. À la reconnexion, la Manette récupère l’état de la Soirée. Un numéro de révision lui permet d’écarter une ancienne vue qui arriverait en retard. Un identifiant par envoi évite de compter deux fois le même geste. [Reprise après coupure](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0004-revisions-et-derniere-vue-dans-tempsreel.md)

## Où trouver la musique ?

Le Blind test utilise des extraits du catalogue Deezer. Pour le Karaoké, la salle peut lire les titres de la Bibliothèque de base ou ceux fournis par le Lieu. Les paroles synchronisées peuvent venir de LRCLIB. L’Écran de salle affiche le crédit des titres fournis. [Catalogue Deezer](https://github.com/Tibxla/croustyquizz/pull/201) · [Bibliothèque et crédits](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/adr/0011-bibliotheque-de-base-de-musique-libre.md)

<!-- page -->

# Construire, essayer et livrer

## De la branche à la version du jury

Un membre de l’équipe part de develop, prend une issue et ouvre sa branche. Quand sa PR est relue et fusionnée, GitHub Actions teste le projet. Une exécution réussie sur develop déclenche la mise en recette. Les autres membres peuvent alors essayer exactement ce changement sur des navigateurs connectés à la même Soirée. [Intégration continue](https://github.com/Tibxla/croustyquizz/blob/5743b05a/.github/workflows/ci.yml)

À la fin du jalon, develop rejoint main. Le tag désigne le code de la livraison. L’automatisation vérifie que le commit appartient à main, relance les contrôles et publie le programme sur GitHub. Render déploie la révision du tag en production. La remise finale prévoit aussi le dossier et le diaporama PDF dans les fichiers de la release. [Procédure de livraison](https://github.com/Tibxla/croustyquizz/blob/5743b05a/docs/deploiement.md)

## Où tourne l’application ?

| Contexte | Usage | Données |
|---|---|---|
| Poste de développement | Maven démarre Spring Boot. Le développeur ouvre les pages dans son navigateur. | Docker Compose lance PostgreSQL et conserve les données entre deux démarrages. |
| Tests d’intégration | GitHub Actions ou le développeur vérifient les règles et les échanges. Une horloge contrôlée permet d’atteindre une échéance de jeu pendant le test. | Testcontainers démarre une base PostgreSQL jetable et y applique le schéma versionné. |
| Démo autonome | Docker Compose peut lancer ensemble une copie de l’application et une base. Les navigateurs se connectent à cette application. | La base locale conserve les données de la Soirée de démonstration. |
| Recette et production | Render héberge deux installations. La recette suit develop. La production suit la livraison taguée. | Chaque installation dispose de sa propre base PostgreSQL chez Neon. |

## Ce que contient une livraison

Maven assemble les pages, le programme Java et ses dépendances. Le fichier Dockerfile utilise le compilateur pour construire le programme, puis copie le résultat dans une image munie de Java pour l’exécuter. Cela donne à l’équipe un paquet qu’elle peut lancer sur une autre machine. Flyway applique dans l’ordre les changements de schéma de la base prévus pour cette version, avec prise en charge des migrations de branches intégrées tardivement. [Dockerfile](https://github.com/Tibxla/croustyquizz/blob/5743b05a/Dockerfile) · [Démo avec Docker Compose](https://github.com/Tibxla/croustyquizz/blob/5743b05a/compose.prod.yaml)

Le code est distribué sous licence MIT. Les titres musicaux gardent leurs propres crédits. Le guide de déploiement décrit comment retrouver les installations d’essai et de production. [Licence du code](https://github.com/Tibxla/croustyquizz/blob/5743b05a/LICENSE) · [Recette](https://croustyquizz-recette.onrender.com) · [Production](https://croustyquizz-prod.onrender.com)

<!-- page -->

# Qualité, démo et remise

## Mesures sur les révisions étudiées

| Indicateur | v0.1.0 | v0.2.0 | develop · 5743b05a |
|---|---:|---:|---:|
| Tests Java réussis | 308 | 777 | 1 568 |
| Tests Node réussis | 36 | 244 | 735 |
| Lignes couvertes (JaCoCo) | 94,6 % | 96,5 % | 95,9 % |
| Branches couvertes (JaCoCo) | 85,9 % | 87,7 % | 86,4 % |
| Alertes des règles PMD configurées | 0 | 0 | 0 |
| Migrations de la base | 4 | 18 | 45 |

Le dernier relevé porte sur les essais automatiques du 30 novembre avant le gel. Le taux de 95,9 % correspond à 9 903 lignes de code exécutées sur 10 326 mesurées. Les tests de charge utilisent des Manettes simulées. Le test de Buzz en fait agir 60 dans une seule Soirée. Il vérifie si le serveur départage les demandes et envoie les décisions dans le bon ordre. [CI du 30 novembre](https://github.com/Tibxla/croustyquizz/actions/runs/46411312980) · [Mesures de couverture](https://github.com/Tibxla/croustyquizz/blob/2218acf4/develop/mesures.json) · [Test des Buzz](https://github.com/Tibxla/croustyquizz/pull/194)

## Un essai qui a changé le jeu

En recette, recharger la télé en plein Karaoké faisait revenir les paroles, mais la musique restait muette. Après correction, l’Écran de salle retrouve son lecteur et reprend la Chanson à la position calculée par le serveur. Fermer entièrement le navigateur au milieu du Passage reste à éprouver. La portée du Wi-Fi, le son et la lisibilité depuis la dernière table restent aussi à essayer dans un établissement. [Essai et correction](https://github.com/Tibxla/croustyquizz/pull/350)

## La Manche filmée

Rayen commente en direct un film sans son. Au début, les Joueurs scannent le QR code et choisissent leur Équipe. Pendant le Morceau, un Joueur buzze et obtient la main. Sa réponse est entièrement fausse. Toute sa table doit attendre le Morceau suivant. Un Joueur de l’autre Équipe trouve le titre et l’artiste. Après la Révélation, le Classement général affiche les points par Équipe.

## Fichiers de remise

- [Release finale et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0)
- [Dossier PDF de la release](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/dossier-v1.0.0.pdf)
- [Diaporama PDF de la release](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf)
- [Même diaporama dans le répertoire Présentation du tag](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf)
