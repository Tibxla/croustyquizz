# CroustyQuizz

**Dossier final · M1 MIAGE, Université Paris Nanterre · 2026-2027**  
Rayen Ndiaye, Harris Hamadache et Thibaud Thomas-Lamotte

<div class="encadre">

**Version de remise** · v1.0.0. Le Lieu peut programmer quatre modes de jeu, le Quiz, le Blind test, le Karaoké et le Freestyle. Le Quiz et le Blind test se jouent en Solo ou en Équipe.

**Remise au jury** · [Release et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0) · [Diapositives PDF dans Présentation](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf) · [Diapositives PDF de la release](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf).

**Version livrée le 30 novembre 2026** · La v1.0.0 correspond au [commit 2fcab5d0 de develop](https://github.com/Tibxla/croustyquizz/tree/2fcab5d0779e8ca101837b6e9d7aa1b7ea82a159). Sa CI fait passer 1 610 tests Java et 753 tests Node.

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
| v1.0.0 · périmètre final | Quatre modes de jeu, le Format Équipe, les Salles, le Libre-service, l’Heure de fin, les Signalements et l’Assistant de l’Animateur. |

Les dossiers intermédiaires conservent les scénarios et les mesures de chaque jalon. Les tags permettent de retrouver le code correspondant. [Dossiers précédents](https://github.com/Tibxla/croustyquizz/tree/v0.2.0/doc) · [Release v0.1.0](https://github.com/Tibxla/croustyquizz/releases/tag/v0.1.0) · [Release v0.2.0](https://github.com/Tibxla/croustyquizz/releases/tag/v0.2.0)

<!-- page -->

# Une Soirée, du comptoir au Podium

## Préparer et accueillir

Le Lieu peut accueillir une Soirée dans la grande salle et une autre dans une box. En Pilotage Manuel, l’Animateur choisit quand avancer. En Automatique, les Manches s’enchaînent. En Libre-service, les Joueurs conduisent la séance. L’Animateur garde accès à la Console. Il peut fixer une Heure de fin pour une réservation. À l’heure prévue, la Manche s’arrête et la salle affiche le Podium. [Salles et Libre-service](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0014-salles-et-pilotage-libre-service.md) · [Heure de fin](https://github.com/Tibxla/croustyquizz/pull/320)

Le serveur de l’Assistant est actif par défaut. Depuis le menu de la Console, l’Animateur crée une Clé pour son Assistant. Ses sept outils lui permettent, par exemple, de créer une Soirée et d’y préparer les Morceaux d’un Blind test. [Guide de l’Assistant](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/assistant.md)

En Format Équipe, le Joueur choisit son Équipe à l’arrivée. Selon le réglage, les Joueurs peuvent aussi créer leur propre Équipe ou rejoindre l’une de celles que l’Animateur a préparées. Quand le jeu commence, chacun garde son Équipe. Un retardataire peut encore entrer et jouer pour sa table. [Choix à l’arrivée](https://github.com/Tibxla/croustyquizz/pull/348) · [Gestion des Équipes](https://github.com/Tibxla/croustyquizz/pull/351)

## Ce que voit le Joueur

| Mode | Geste du Joueur | Effet dans la salle |
|---|---|---|
| Quiz | Le Joueur choisit l’une des quatre propositions sur sa Manette avant la fin du délai. En Équipe, la première Réponse engage toute la table. | La salle découvre la Correction à la clôture des Réponses. Une bonne réponse rapporte de 50 à 100 points selon la rapidité. |
| Blind test | Alizé reconnaît l’extrait, buzze et propose « Around the World » et « Daft Punk ». | Le titre vaut 60 points et les artistes se partagent 40 points. En Équipe, seule la personne qui a la main saisit la proposition. Si elle se trompe entièrement, toute sa table attend le Morceau suivant. |
| Karaoké | Le Joueur choisit sa Chanson, rejoint la File d’attente et confirme qu’il est prêt. | Les paroles suivent la musique. Après le Passage, les autres Joueurs donnent une note de 1 à 5. La salle peut retrouver le Palmarès du Karaoké à la fin de la Soirée. |
| Freestyle | L’Interprète choisit une Instrumentale et prend le micro. | La salle suit la Grille de rimes au tempo. Pour un Passage solo, le public donne une note. À plusieurs, il vote pour un Interprète. |

En Pilotage Automatique, les Questions s’enchaînent. Le Quiz se programme depuis la Console : en Libre-service, la Manette propose seulement le Blind test et le Karaoké, qui n’ont pas besoin de réglages. Si le serveur redémarre, il retrouve la Question et les Réponses enregistrées. En Format Équipe, il refuse la Réponse d’un Joueur sans Équipe (HTTP 409). [Première Manche de Quiz](https://github.com/Tibxla/croustyquizz/pull/147)

Le Classement général cumule les points du Quiz et du Blind test par Joueur ou par Équipe. Le Palmarès musical garde son propre résultat. Un Passage noté 5 sur 5 peut donc arriver en tête du Freestyle sans modifier le Podium des points. [Règles du Format Équipe](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0015-format-equipe.md) · [Palmarès du Karaoké](https://github.com/Tibxla/croustyquizz/pull/360)

**Après la Soirée.** Le Joueur peut donner son Consentement pour devenir Contact du Lieu. L’Animateur peut alors préparer une Campagne SMS. Le compte d’essai Twilio envoie un message type à un destinataire vérifié. Le texte composé et son lien de désinscription restent consultables dans l’aperçu. [Consentement](https://github.com/Tibxla/croustyquizz/pull/302) · [Choix du compte d’essai](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0013-prestataire-sms.md)

<!-- page -->

# Contributions et travail collaboratif

| Auteur | Contributions à la v1.0.0 |
|---|---|
| **Rayen Ndiaye** (nRayen) | Accès, Équipes et Exclusion. [#38](https://github.com/Tibxla/croustyquizz/pull/38) · [#348](https://github.com/Tibxla/croustyquizz/pull/348) · [#351](https://github.com/Tibxla/croustyquizz/pull/351) · [#338](https://github.com/Tibxla/croustyquizz/pull/338). Blind test, arbitrage, classement par Équipe et pseudo à jour après un Buzz. [#212](https://github.com/Tibxla/croustyquizz/pull/212) · [#297](https://github.com/Tibxla/croustyquizz/pull/297) · [#353](https://github.com/Tibxla/croustyquizz/pull/353) · [#352](https://github.com/Tibxla/croustyquizz/pull/352) · [#361](https://github.com/Tibxla/croustyquizz/pull/361). Assistant de l’Animateur, avec ses Clés, son serveur MCP, ses sept outils et son accès depuis la Console. [#366](https://github.com/Tibxla/croustyquizz/pull/366) · [#368](https://github.com/Tibxla/croustyquizz/pull/368) · [#370](https://github.com/Tibxla/croustyquizz/pull/370). |
| **Harris Hamadache** (Piyakabib) | Première Manche de Quiz en Solo ou en Équipe. [#147](https://github.com/Tibxla/croustyquizz/pull/147). Un Joueur peut en signaler un autre depuis sa Manette. L’Animateur peut demander un changement de pseudo, classer sans suite ou utiliser l’Exclusion. [#356](https://github.com/Tibxla/croustyquizz/pull/356). Harris a rédigé l’ADR 0008 sur le choix d’une banque locale de Questions en français. [#105](https://github.com/Tibxla/croustyquizz/pull/105). |
| **Thibaud Thomas-Lamotte** (Tibxla) | Lieu, Salles et pilotage. [#183](https://github.com/Tibxla/croustyquizz/pull/183) · [#227](https://github.com/Tibxla/croustyquizz/pull/227) · [#318](https://github.com/Tibxla/croustyquizz/pull/318) · [#319](https://github.com/Tibxla/croustyquizz/pull/319). Manches et temps réel. [#30](https://github.com/Tibxla/croustyquizz/pull/30) · [#83](https://github.com/Tibxla/croustyquizz/pull/83). Karaoké et Freestyle. [#129](https://github.com/Tibxla/croustyquizz/pull/129) · [#154](https://github.com/Tibxla/croustyquizz/pull/154) · [#200](https://github.com/Tibxla/croustyquizz/pull/200) · [#341](https://github.com/Tibxla/croustyquizz/pull/341). Compte Animateur, Contacts et SMS. [#166](https://github.com/Tibxla/croustyquizz/pull/166) · [#302](https://github.com/Tibxla/croustyquizz/pull/302) · [#303](https://github.com/Tibxla/croustyquizz/pull/303). Classement et Podium. [#190](https://github.com/Tibxla/croustyquizz/pull/190) · [#193](https://github.com/Tibxla/croustyquizz/pull/193). Premier contrat du Quiz, masquage provisoire du mode puis son affichage à l’intégration. [#37](https://github.com/Tibxla/croustyquizz/pull/37) · [#349](https://github.com/Tibxla/croustyquizz/pull/349) · [#371](https://github.com/Tibxla/croustyquizz/pull/371). Correctif du JAR pour le serveur MCP. [#372](https://github.com/Tibxla/croustyquizz/pull/372). |

**Variantes du Quiz, hors v1.0.0.** Harris a proposé les points fixes, l’élimination et le choix des thèmes. [#156](https://github.com/Tibxla/croustyquizz/pull/156). Au lancement, Harris avait aussi reçu le compte Animateur et le Classement général. Thibaud en a livré les implémentations. [Répartition initiale](https://github.com/Tibxla/croustyquizz/blob/v0.1.0/doc/rendu-1/dossier-lancement.md)

## Une correction avant la fusion

L’issue #178 confiait les écrans du Blind test à Rayen. Sur sa branche, il a relié Manette, Console et Écran de salle. Dans la PR #212, Thibaud a signalé qu’une erreur de lecture renvoyait vers un bouton « Activer le son » devenu invisible. Il a demandé des corrections puis approuvé. Les tests de construction et de contrats sont passés. La fusion a rendu ce travail disponible sur develop. [Issue #178](https://github.com/Tibxla/croustyquizz/issues/178) · [Relecture du Blind test](https://github.com/Tibxla/croustyquizz/pull/212)

Chaque issue a une branche de travail. Le tourniquet désigne le premier relecteur. Rayen relit Harris, Thibaud relit Rayen et Harris relit Thibaud. Une approbation et les vérifications automatiques, la CI, précèdent la fusion. Au soir de la livraison, le 30 novembre, GitHub comptait **175 issues**, dont 165 closes, et **194 PR fusionnées** sur l’ensemble du dépôt. [Règles de contribution](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/CONTRIBUTING.md) · [Issues](https://github.com/Tibxla/croustyquizz/issues) · [Demandes de fusion](https://github.com/Tibxla/croustyquizz/pulls)

## Usage déclaré de l’IA

Toute l'équipe a travaillé avec des assistants de code (Claude Code, Codex, Antigravity), guidés par les mêmes consignes du dépôt (`AGENTS.md` et skills partagés). Ils ont écrit une grande partie du code, des tests et de la documentation. Chacun décide, relit le résultat et répond de ce qu'il fusionne sous son compte, et chaque PR est relue par un autre membre. Les supports de la soutenance ont été préparés de la même façon.

<!-- page -->

# Architecture et choix du framework

Quand deux Joueurs reconnaissent le même morceau, une seule personne doit pouvoir répondre. La décision est prise dans une application Java commune à toutes les Manettes. La base PostgreSQL conserve les décisions de la Soirée. La télé peut ainsi afficher le nom du Joueur qui a la main pendant que lui seul voit les champs à remplir. [Règles du Blind test](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0009-deroulement-du-blind-test.md)

<figure class="architecture">
<div><strong>MANETTE</strong><br>Alizé appuie sur le Buzz. Son téléphone envoie sa demande au serveur.</div>
<p class="arrow">↓</p>
<div><strong>APPLICATION SPRING BOOT ET BASE POSTGRESQL</strong><br>Le serveur décide qui a la main, enregistre la décision et prépare les vues.</div>
<p class="arrow">↓</p>
<div><strong>CONSOLE, MANETTES ET ÉCRAN DE SALLE</strong><br>La connexion WebSocket reste ouverte. Chaque écran reçoit les informations qui le concernent.</div>
<figcaption>Sur la télé, le public voit les parties du Morceau à mesure que les Joueurs les trouvent. La Révélation dévoile ce qui reste.</figcaption>
</figure>

## Une application à lancer pour l’équipe

Spring Boot réunit le serveur Java et les pages HTML et JavaScript. L’équipe construit et lance une seule application. À l’intérieur, chaque mode porte ses règles. Karaoké et Freestyle réutilisent la File d’attente, l’appel de l’Interprète et la confirmation du Passage. Un changement sur l’ordre des Buzz reste propre au Blind test. [Choix du navigateur](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0001-front-sans-chaine-de-build.md) · [Socle des Manches](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0006-commandes-de-manche-et-vues-par-blocs.md)

## Se mettre d’accord avant d’écrire les deux côtés

Avant de modifier un échange, l’équipe consigne dans le dépôt ce que le Joueur envoie et ce que chaque appareil reçoit. OpenAPI décrit les commandes HTTP et leurs réponses. AsyncAPI décrit les événements diffusés aux écrans. L’exemple du Buzz prévoit ce qui arrive si quelqu’un d’autre a déjà la main. Il sert à la personne qui programme la Manette comme à celle qui vérifie le serveur. [Décision sur les contrats](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0003-contrats-api-http-et-evenements-stomp.md) · [Exemple du Blind test](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/api/exemples/parcours-blindtest.yaml)

Si le téléphone perd le réseau, les commandes sont suspendues. À la reconnexion, la Manette récupère l’état de la Soirée. Un numéro de révision lui permet d’écarter une ancienne vue qui arriverait en retard. Un identifiant par envoi évite de compter deux fois le même geste. [Reprise après coupure](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0004-revisions-et-derniere-vue-dans-tempsreel.md)

## Où trouver la musique ?

Le Blind test utilise des extraits du catalogue Deezer. Pour le Karaoké, la salle peut lire les titres de la Bibliothèque de base ou ceux fournis par le Lieu. Les paroles synchronisées peuvent venir de LRCLIB. L’Écran de salle affiche le crédit des titres fournis. [Catalogue Deezer](https://github.com/Tibxla/croustyquizz/pull/201) · [Bibliothèque et crédits](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/adr/0011-bibliotheque-de-base-de-musique-libre.md)

<!-- page -->

# Construire, essayer et livrer

## De la branche à la version du jury

Un membre de l’équipe part de develop, prend une issue et ouvre sa branche. Quand sa PR est relue et fusionnée, GitHub Actions teste le projet. Une exécution réussie sur develop déclenche la mise en recette. Les autres membres peuvent alors essayer exactement ce changement sur des navigateurs connectés à la même Soirée. [Intégration continue](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/.github/workflows/ci.yml)

À la fin du jalon, develop rejoint main. Le tag désigne le code de la livraison. L’automatisation vérifie que le commit appartient à main, relance les contrôles et publie le programme sur GitHub. Render déploie la révision du tag en production. La remise finale prévoit aussi le dossier et le diaporama PDF dans les fichiers de la release. [Procédure de livraison](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/docs/deploiement.md)

## Où tourne l’application ?

| Contexte | Usage | Données |
|---|---|---|
| Poste de développement | Maven démarre Spring Boot. Le développeur ouvre les pages dans son navigateur. | Docker Compose lance PostgreSQL et conserve les données entre deux démarrages. |
| Tests d’intégration | GitHub Actions ou le développeur vérifient les règles et les échanges. Une horloge contrôlée permet d’atteindre une échéance de jeu pendant le test. | Testcontainers démarre une base PostgreSQL jetable et y applique le schéma versionné. |
| Démo autonome | Docker Compose peut lancer ensemble une copie de l’application et une base. Les navigateurs se connectent à cette application. | La base locale conserve les données de la Soirée de démonstration. |
| Recette et production | Render héberge deux installations. La recette suit develop. La production suit la livraison taguée. | Chaque installation dispose de sa propre base PostgreSQL chez Neon. |

## Ce que contient une livraison

Maven assemble les pages, le programme Java et ses dépendances. Le fichier Dockerfile utilise le compilateur pour construire le programme, puis copie le résultat dans une image munie de Java pour l’exécuter. Cela donne à l’équipe un paquet qu’elle peut lancer sur une autre machine. Flyway applique dans l’ordre les changements de schéma de la base prévus pour cette version, avec prise en charge des migrations de branches intégrées tardivement. [Dockerfile](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/Dockerfile) · [Démo avec Docker Compose](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/compose.prod.yaml)

Le code est distribué sous licence MIT. Les titres musicaux gardent leurs propres crédits. Le guide de déploiement décrit comment retrouver les installations d’essai et de production. [Licence du code](https://github.com/Tibxla/croustyquizz/blob/2fcab5d0/LICENSE) · [Recette](https://croustyquizz-recette.onrender.com) · [Production](https://croustyquizz-prod.onrender.com)

<!-- page -->

# Qualité, démo et remise

## Mesures sur les révisions étudiées

| Indicateur | v0.1.0 | v0.2.0 | v1.0.0 |
|---|---:|---:|---:|
| Tests Java réussis | 308 | 777 | 1 610 |
| Tests Node réussis | 36 | 244 | 753 |
| Lignes couvertes (JaCoCo) | 94,6 % | 96,5 % | 95,0 % |
| Branches couvertes (JaCoCo) | 85,9 % | 87,7 % | 84,8 % |
| Alertes des règles PMD configurées | 0 | 0 | 0 |
| Migrations de la base | 4 | 18 | 50 |

La CI de la v1.0.0 a exécuté 10 768 des 11 329 lignes mesurées par JaCoCo et couvert 5 256 des 6 200 branches. Les tests de charge utilisent des Manettes simulées. Le test de Buzz en fait agir 60 dans une seule Soirée. Il vérifie si le serveur départage les demandes et envoie les décisions dans le bon ordre. [CI de la v1.0.0](https://github.com/Tibxla/croustyquizz/actions/runs/46496957235) · [Mesures de couverture](https://github.com/Tibxla/croustyquizz/blob/1d518e66544bafa0a83edebbe67a5caa272b26b8/develop/mesures.json) · [Test des Buzz](https://github.com/Tibxla/croustyquizz/pull/194)

## Un essai qui a changé le jeu

En recette, recharger la télé en plein Karaoké faisait revenir les paroles, mais la musique restait muette. Après correction, l’Écran de salle retrouve son lecteur et reprend la Chanson à la position calculée par le serveur. Fermer entièrement le navigateur au milieu du Passage reste à éprouver. La portée du Wi-Fi, le son et la lisibilité depuis la dernière table restent aussi à essayer dans un établissement. [Essai et correction](https://github.com/Tibxla/croustyquizz/pull/350)

## Les trois Manches filmées

**Blind test en Équipe, 1 min 15 s.** Rayen lance « Get Lucky » sur sa Console. Alizé tente « Nightcall » de Kavinsky. Le Comptoir est bloqué pour ce Morceau. Même Camille, sa coéquipière, perd le Buzz. Noé trouve le titre et Daft Punk. Table 4 marque 74 points. Rayen révèle les deux autres artistes, finit la Manche, puis termine la Soirée. La salle affiche le Podium de Table 4.

**Quiz, 1 min 10 s.** Harris programme deux Questions. À la première, sur la capitale de l’Australie, Alizé et Sami répondent Canberra. Alizé répond plus vite et gagne 97 points, Sami en gagne 80. La salle découvre la bonne réponse à la fin du délai. Harris passe à la Question sur « La Vie en rose ». Noé trouve Édith Piaf. Harris clôt la Question et termine la Manche. Au Classement général, Alizé et Noé ont 97 points chacun, Sami en a 80.

**Freestyle, 1 min 10 s.** Thibaud commente le film muet. Il suit le Passage de Camille sur « Dernier métro » (CroustyQuizz, licence MIT). Une fois appelée, elle confirme sur sa Manette. La salle suit la Grille de rimes au tempo. Noé lui donne cinq sur cinq. À la fin de la Manche, la note de Camille apparaît au Palmarès.

## Fichiers de remise

- [Release finale et tag v1.0.0](https://github.com/Tibxla/croustyquizz/releases/tag/v1.0.0)
- [Dossier PDF de la release](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/dossier-v1.0.0.pdf)
- [Diaporama PDF de la release](https://github.com/Tibxla/croustyquizz/releases/download/v1.0.0/soutenance-v1.0.0.pdf)
- [Même diaporama dans le répertoire Présentation du tag](https://github.com/Tibxla/croustyquizz/blob/v1.0.0/Pr%C3%A9sentation/soutenance-v1.0.0.pdf)
