# Contrats du Quiz, du Blind test, du Karaoké et du Freestyle

Issues de référence : [#34](https://github.com/Tibxla/croustyquizz/issues/34), [#82](https://github.com/Tibxla/croustyquizz/issues/82), tranche de contrat de [#21](https://github.com/Tibxla/croustyquizz/issues/21), [#98](https://github.com/Tibxla/croustyquizz/issues/98), tranche de contrat de [#22](https://github.com/Tibxla/croustyquizz/issues/22), et [#174](https://github.com/Tibxla/croustyquizz/issues/174), tranche de contrat de [#17](https://github.com/Tibxla/croustyquizz/issues/17). Ces fichiers décrivent une **cible à relire par les propriétaires**, pas des contrôleurs déjà déployés. L’application Spring Boot et les pages HTML/JavaScript restent dans le même projet.

| Fichier | Contenu |
|---|---|
| [openapi.yaml](openapi.yaml) | HTTP JSON : accès, préparation, pilotage, Réponses, vues et résultats |
| [asyncapi.yaml](asyncapi.yaml) | Événements du serveur vers les trois destinations STOMP |
| [schemas.yaml](schemas.yaml) | Schémas JSON partagés pour éviter une divergence entre les vues HTTP et les messages |
| [exemples/parcours-ecran-installe.yaml](exemples/parcours-ecran-installe.yaml) | Appairage, suivi de la Salle et révocation de son Écran |
| [exemples/parcours-quiz.yaml](exemples/parcours-quiz.yaml) | Échanges fictifs, événements, refus de données sensibles et exemple de reconnexion |
| [exemples/parcours-karaoke.yaml](exemples/parcours-karaoke.yaml) | Recherche, inscription, File d’attente, refus, reçus et reconnexion du Karaoké |
| [exemples/parcours-passage-karaoke.yaml](exemples/parcours-passage-karaoke.yaml) | Cycle du Passage : appel, « Je suis prêt », lecture de l’Écran de salle, calage, erreur, fin, refus, reçus et reconnexion de la salle |
| [exemples/parcours-pilotage-manuel.yaml](exemples/parcours-pilotage-manuel.yaml) | Lancement, enchaînement des Manches et fin de la Soirée sur les trois écrans |
| [exemples/parcours-heure-de-fin.yaml](exemples/parcours-heure-de-fin.yaml) | Création, prolongation, refus au Joueur et fin à la nouvelle échéance |
| [exemples/parcours-vote-karaoke.yaml](exemples/parcours-vote-karaoke.yaml) | Vote du public, pause, refus, rejeu et reconnexion de la Manette |
| [exemples/parcours-invitations-karaoke.yaml](exemples/parcours-invitations-karaoke.yaml) | Passage à plusieurs, trois Joueurs : Invitations, limite de l’invité, acceptation, refus, départ d’un invité, confidentialité et expiration à l’appel |
| [exemples/parcours-enregistrement-karaoke.yaml](exemples/parcours-enregistrement-karaoke.yaml) | Enregistrement d’un Passage : accord de l’Interprète, interdiction pour la Soirée, rejeu, refus et cas sans son |
| [exemples/parcours-pilotage-automatique.yaml](exemples/parcours-pilotage-automatique.yaml) | Capture et reconnexion de la Console, appel et saut de Passages, fin de Manche sur File vide après un appel expiré ou le dernier vote, transitions entre Manches et vers la fin de la Soirée (#121, #122, #123) |
| [exemples/parcours-blindtest.yaml](exemples/parcours-blindtest.yaml) | Blind test : extrait, Buzz, brouillon et Proposition de titre, partie trouvée, blocage, Révélation, refus, confidentialité et reconnexion de la salle |
| [exemples/parcours-freestyle.yaml](exemples/parcours-freestyle.yaml) | Déclaration des fiches, inscription, appel, Grille, fin, Vote du public et reconnexion du Freestyle |
| [exemples/parcours-freestyle-a-plusieurs.yaml](exemples/parcours-freestyle-a-plusieurs.yaml) | Passage de Freestyle à trois Interprètes : Invitations, ordre des Couplets, annonce du suivant, vote du meilleur Interprète et Palmarès par victoires |
| [exemples/parcours-delegation.yaml](exemples/parcours-delegation.yaml) | Délégation : attribution, commandes du Joueur délégué, commande périmée de l’Animateur, refus hors pouvoir, retrait et confidentialité |

Les opérations HTTP sont identifiées par leur `operationId` : les exemples utilisent ces identifiants pour rester vérifiables lorsque les routes évoluent. OpenAPI 3.1 et AsyncAPI 3.1 sont retenus ; les schémas partagés sont compatibles avec JSON Schema 2020-12. Les références de schéma restent locales au dépôt.

## Pilotage Libre-service (#315)

L’Animateur choisit `LIBRE_SERVICE` à la création. Une fois la Soirée ouverte, tout Joueur présent peut la piloter avec son jeton de reconnexion. Les routes de l’Animateur restent les mêmes. Sa session exige le CSRF sur chaque mutation. En Pilotage Manuel ou Automatique, ces gestes sont accessibles à l’Animateur et, pour les seuls pouvoirs détaillés dans « Délégation (#67) », aux Joueurs délégués.

| Route | Corps envoyé par la Manette | Reçu |
|---|---|---|
| `POST /api/soirees/{soireeId}/commandes` | `LANCER` ou `MANCHE_SUIVANTE` avec `mancheId`, la première Manche en attente de la vue | `200 AccuseCommande` |
| `POST /api/soirees/{soireeId}/manches` | Le `mode` seul. Karaoké : limite initiale configurée. Blind test : dix Morceaux du genre Deezer `132` | `201 Manche` |
| `POST /api/soirees/{soireeId}/manches/{mancheId}/commandes` | `METTRE_EN_PAUSE`, `REPRENDRE`, `TERMINER` ou `PASSER_ETAPE` au Karaoké et au Freestyle, avec l’`etapeId` courant quand il existe | `200 AccuseCommande` |
| `PUT /api/soirees/{soireeId}/musique-attente` | `etat` souhaité et `etatAttendu`, l’état affiché au moment du geste | `200` avec `etat` |

La Manette ajoute `Idempotency-Key` aux quatre requêtes. Le même acteur et la même clé sur la même route retrouvent le reçu initial pour un corps identique. Un corps différent donne `409 ENVOI_REUTILISE`. Pour arbitrer des gestes concurrents, la cible est comparée sous le verrou de la Soirée, sans utiliser la révision STOMP. Deux envois distincts qui visent la même Manche suivante donnent un succès et un `409 COMMANDE_PERIMEE`. Un Passage dépassé, une Manche terminée, une pause ou une reprise déjà appliquée et un état musical changé donnent également `409 COMMANDE_PERIMEE` en Libre-service.

Les quatre routes refusent un Joueur exclu de cette Soirée avec `403 ACCES_REFUSE`, y compris pour le rejeu d’un reçu.

L’ajout se fait en fin de programme, y compris pendant la Soirée. La Soirée accepte au plus deux Manches en attente ajoutées par des Joueurs, tous Joueurs confondus. Au-delà, un nouvel ajout par un Joueur donne `409 LIMITE_ATTEINTE` sans modifier le programme. Une place se libère au démarrage ou au retrait de l’une de ces Manches. Le retrait et le réordonnancement restent accessibles à l’Animateur avant le lancement. Pendant la Soirée, l’Animateur peut aussi retirer les Manches en attente ajoutées par des Joueurs.

Quand le programme est épuisé, la Soirée reste en cours jusqu’à son Heure de fin éventuelle ou jusqu’à la commande `TERMINER` de l’Animateur. L’Animateur conserve l’Exclusion, l’Avertissement, les Délégations et les réglages du Lieu. Les Passages du Karaoké et du Freestyle et les Morceaux du Blind test s’enchaînent dans leur Manche. Le lancement de chaque Manche reste un geste explicite en Libre-service.

La vue privée d’une Manette porte `libreService` avec `prochaineMancheId`, `musiqueAttente` et `peutAjouterManche` quand la Soirée est ouverte ou en cours en Libre-service. La Console reçoit `manchesRetirables` pendant une Soirée en cours en Libre-service. Les vues synchronisées actualisent le programme après chaque ajout, retrait ou démarrage de Manche. Les événements `programme-modifie` et `musique-attente-modifiee` mettent à jour le bloc `libreService`. Les événements de l’Écran de salle peuvent porter `annoncePilotage` avec le pseudo public du Joueur et le geste `LANCER_MANCHE` ou `PASSER_PASSAGE`. Les captures et les rejeux de commande ne réémettent pas l’annonce.

## Heure de fin (#316)

`POST /api/soirees` accepte `heureFin` facultative, au format RFC 3339. L’Animateur peut fixer ou modifier cette heure avec `PUT /api/soirees/{soireeId}/heure-fin` jusqu’à la fin de la Soirée, avec sa session, le CSRF et un `Idempotency-Key`. Un Joueur ou un Écran de salle reçoit `403 ACCES_REFUSE`, y compris en Libre-service. Une heure renseignée doit être dans le futur selon l’Horloge du serveur.

L’heure enregistrée figure dans `soiree.heureFin` dans les captures et les événements des trois destinations. Une modification diffuse `heure-fin-modifiee`. L’Écran de salle et les Manettes affichent « Fin de la Soirée dans 5 minutes » pendant les cinq dernières minutes, en se calant sur l’heure du serveur fournie dans la capture.

Le serveur relit les échéances au démarrage et termine les Soirées échues. À l’échéance, il clôt aussi la Manche active, même en pause, et diffuse `soiree-terminee` avec le Classement général final et sans Manche active, comme pour une fin demandée par l’Animateur. Si la Soirée se termine avant son ouverture, son code d’accès reste nul.

## Périmètre

Le premier parcours commence par l’inscription du premier Animateur d’un Lieu, qui ouvre sa session. Il se poursuit par la création d’une Soirée **Solo / Manuel**, la préparation d’une Manche de **Quiz**, l’ouverture aux Joueurs, le lancement, trois Questions et le Classement général final. Les Questions de ce parcours sont rédigées par l’Animateur. La banque française et l’import relèvent des extensions du Quiz.

Le code d’accès est créé à l’ouverture, reste utilisable pour les arrivées tardives et n’est pas une preuve d’identité. La préparation et le programme restent modifiables en `PREPARATION` et `OUVERTE`, conformément à #9. Le lancement vérifie que le programme est non vide, que chaque Manche de Quiz dispose du nombre de Questions prévu et que chaque Manche de Blind test de source `SELECTION` a au moins un Morceau, sinon `409 PROGRAMME_INCOMPLET`. Les Manches de Karaoké et de Freestyle n’ont pas de Questions : `preparerQuestions` sur une telle Manche répond `409 ETAT_INCOMPATIBLE`, sans modification. Chaque Question a quatre propositions distinctes et une seule solution.

Le [parcours de pilotage manuel](exemples/parcours-pilotage-manuel.yaml) illustre le refus d’un programme vide, la répétition d’un envoi, l’enchaînement de deux Manches dans l’ordre du programme et la fin de la Soirée. La fin publie `soiree-terminee` aux trois types d’écran. La vue finale ne porte aucune Manche active. `consulterClassement` rend le Classement général. `consulterPalmaresKaraoke` rend le Palmarès complet des votes clos, pendant et après la Soirée, à l’Animateur connecté du Lieu. La réponse vaut `{ soireeId, lignes: [] }` sans vote clos et porte `Cache-Control: no-store`. Le Palmarès du Karaoké ne contribue pas au Classement général.

Le Karaoké, le Freestyle et le Blind test étendent ce parcours. Une Soirée peut être créée en Format `EQUIPE` et en Pilotage `AUTOMATIQUE` (#6), qui sont enregistrés et restitués tels quels. Le déroulement en Équipe relève de #26 et l’enchaînement automatique est décrit dans « Transition entre Manches en Pilotage Automatique ». La modération et le serveur MCP étendront ce contrat. Le Buzz sert au scénario du socle #7/#8, avant le lancement d’une Manche, et au Blind test. Il est refusé pendant le Quiz. Les contrats n’imposent aucune formule de points. Les règles de dégressivité et de départage du PRD restent à implémenter dans `quiz` et `classement`.

## Accès aux vues

| Acteur | Identité HTTP | Abonnements STOMP autorisés | Vues HTTP |
|---|---|---|---|
| Animateur | Cookie de session `JSESSIONID`, Lieu déduit par le serveur | Salle et Console des Soirées de son Lieu | Salle, Console, Questions de préparation et résultats de son Lieu |
| Joueur | `Authorization: Bearer <jetonReconnexion>` | Salle de sa Soirée et son propre canal Joueur | Salle, sa Manette et résultats de sa Soirée |
| Écran installé | `Authorization: Bearer <jetonEcranDeSalle>` | Salle de la Soirée à afficher dans sa Salle | Vue de salle, QR code, photo à l’affiche et commandes de son lecteur |
| Écran par Soirée | `Authorization: Bearer <cleEcran>` | Salle de la Soirée associée à cette capacité | Salle et résultats de cette Soirée ; il n’envoie que les commandes de son lecteur, sans aucune action de jeu |

Les jetons sont opaques. Le serveur en déduit l’identité et la portée ; une route ou un corps contenant un UUID ne confère aucun droit. Un Joueur ne peut agir pour un autre, un Animateur ne peut accéder à un autre Lieu et une clé d’Écran n’envoie que les commandes de son lecteur (désignation, déclaration, fin, erreur et relevé de position), sans aucune action de jeu. Les ressources hors de la portée autorisée répondent `404`, les identités absentes ou expirées `401`.

Pour un jeton de reconnexion de Joueur ou une clé d’Écran, le nom du schéma `Bearer` est insensible à la casse dans l’en-tête `Authorization` en HTTP et en STOMP. La casse du secret est conservée.

Si le résolveur d’Acteur doit lire un `soireeId` de chemin mal formé, il répond `404 RESSOURCE_INTROUVABLE`. Sur une route où Spring convertit d’abord le paramètre de chemin en UUID, la conversion répond `400 REQUETE_INVALIDE`.

Le pare-feu HTTP Spring Security contrôle les requêtes qui lui parviennent sur les routes de compte et sous `/api/soirees` et `/api/test/soirees`, y compris les routes publiques et les accès Bearer. Un rejet à ce stade, par exemple pour un chemin comportant un paramètre de segment, donne `400 REQUETE_INVALIDE` au format `Probleme` avec `Cache-Control: no-store`.

Le jeton Joueur doit rester utilisable pour la reconnexion pendant la Soirée. La page d’arrivée conserve le jeton et l’UUID du Joueur renvoyés par le serveur pour la Soirée concernée. La Manette utilise le jeton pour ses requêtes HTTP et le CONNECT STOMP, et l’UUID pour choisir son canal. La clé d’Écran indique sa propre expiration. Une clé expirée nécessite un nouvel accès depuis la préparation. Les capacités ne sont transmises ni dans les événements, ni dans une chaîne de requête, ni dans les journaux. La préparation ouvre `ecran.html?soiree=<UUID>#cle=<clé>` ; l’Écran de salle conserve sa clé dans le stockage de l’onglet et retire le fragment après lecture. Tous les secrets et vues sont servis avec `Cache-Control: no-store` ; HTTPS est requis hors développement local.

Les opérations sans Soirée, comme la création, reçoivent l’identité de session `AnimateurConnecte` (`animateurId`, `lieuId`) côté serveur. La création enregistre ce Lieu, et `listerSoirees` ne rend que les Soirées de ce Lieu, de la plus récemment créée à la plus ancienne. Pour une opération sur une Soirée, le serveur résout un Acteur Animateur pour cette Soirée après avoir vérifié son Lieu. Les anciennes Soirées sans Lieu donnent aussi `404 RESSOURCE_INTROUVABLE` aux Animateurs connectés.

### Salles du Lieu

`GET /api/salles` liste les Salles actives du Lieu de la session, dans leur ordre de création. À l’inscription, le Lieu reçoit « Salle commune ». La première Salle active est celle par défaut. `POST /api/salles` déclare une Salle, `PATCH /api/salles/{salleId}` la renomme et `DELETE /api/salles/{salleId}` la retire. Les mutations exigent le jeton CSRF de la session. Un identifiant inconnu, retiré ou d’un autre Lieu donne `404 RESSOURCE_INTROUVABLE`.

À la création d’une Soirée, `salleId` choisit une Salle active du Lieu. En son absence ou s’il vaut `null`, le serveur utilise la Salle par défaut. Les descriptions HTTP des Soirées, y compris dans la liste du Lieu, contiennent `salle: { id, nom }`. La migration rattache les Soirées existantes de chaque Lieu à sa Salle par défaut. Pour les anciennes Soirées sans Lieu, `salle` vaut `null`.

Le retrait est refusé si une Soirée y est en préparation, ouverte ou en cours (`409 SALLE_OCCUPEE`) ou si c’est la dernière Salle active (`409 DERNIERE_SALLE`). S’il y a des Soirées en préparation dans la Salle, le `detail` du refus indique leur nombre. Les Soirées terminées conservent le nom de leur Salle après son retrait.

Une seule Soirée par Salle peut être ouverte ou en cours. Une nouvelle ouverture dans une Salle occupée donne `409 SALLE_OCCUPEE` et laisse la Soirée en préparation. Une Soirée en préparation dont la Salle a été retirée avant l’ajout de la règle de retrait donne toujours `409 SALLE_RETIREE` à l’ouverture.

### Écran installé dans une Salle (#314)

La Console et les Salles du Lieu lisent `GET /api/salles/ecrans`. Le champ `sonAutorise` est commun aux deux types d’accès. La Console lit les deux états toutes les cinq secondes et utilise ces mêmes données pour l’alerte de sa barre de pilotage. Un Écran est connecté si son dernier signal date de moins de 15 secondes. Le dernier état du lecteur reste disponible hors connexion. Il est inconnu avant le premier signal. `DOSSIER_DU_LIEU` indique qu’un dossier du Lieu s’ajoute à la Bibliothèque de base. Si un dossier mémorisé est inaccessible, l’Écran revient à `BIBLIOTHEQUE_DE_BASE` et signale `etatDossier: INACCESSIBLE`. Un dossier sélectionné sans morceau d’attente lisible donne `ATTENTE_ILLISIBLE`, même si la Bibliothèque de base joue. `incidentManche` décrit un incident de lecture ou de déclaration. `instrumentalesDeclarees` compte les fiches dont le serveur a confirmé la déclaration. Ces champs optionnels peuvent être omis ou remis à `null` au prochain signal. Ils ne sont envoyés à aucune destination STOMP.

La création d'un appairage exige une session Animateur avec CSRF et une Salle active du même Lieu. Un seul lien d'appairage est valable par Salle, pendant 15 minutes. La clé est ouverte dans le fragment `/ecran.html#appairage=…`, retirée aussitôt et envoyée dans le corps JSON de `POST /api/ecrans-de-salle/appairage`. Une clé inconnue, périmée ou déjà utilisée donne `404 RESSOURCE_INTROUVABLE`. L'échange est atomique et délivre le jeton durable `ecran-salle.…` qui remplace l'éventuel jeton précédent. Le retrait de la Salle, le remplacement de l'Écran ou sa révocation invalide le jeton et ferme les WebSockets associées. La révocation annule aussi tout appairage en attente.

L'Écran garde le jeton dans le stockage local du navigateur. Il l'envoie uniquement comme Bearer HTTP ou dans le CONNECT STOMP. Le serveur ne garde que les empreintes des secrets. Le jeton est exclu des URL de requête, des événements et des journaux. Toute réponse de ces routes porte `Cache-Control: no-store`.

`PUT /api/ecrans-de-salle/suivi` communique l'état du lecteur et rend le nom du Lieu et l'identifiant de la Soirée à afficher, ou `null`. Le navigateur l'appelle toutes les cinq secondes. La dernière Soirée ouverte dans la Salle est prioritaire tant qu'elle est ouverte ou en cours. À sa fin, le Podium final reste disponible 30 secondes si aucune Soirée active ne prend le relais. À chaque changement, l'Écran rejoint le canal STOMP de salle de la Soirée choisie et reprend sa vue par la capture habituelle. Le jeton donne accès à cette vue, à son QR code, à sa photo à l'affiche et aux commandes de son lecteur, y compris la déclaration des Instrumentales du Freestyle. La clé d'Écran par Soirée reste acceptée pendant la transition.

L’Écran ouvert avec une ancienne clé appelle `PUT /api/soirees/{soireeId}/suivi-ecrans` toutes les cinq secondes avec le même `EtatLecteurDeSalle`. Une clé expirée ou invalide reçoit 401 et une clé valide présentée sur une autre Soirée reçoit 404. Le `GET` de la même route, réservé à la session d’un Animateur du Lieu, renvoie l’état des accès valides qui ont déjà signalé leur présence. La liste est ordonnée par création et ne contient aucun secret. Les deux réponses portent `Cache-Control: no-store`.

Pour la session Animateur, obtenir un jeton par `GET /api/csrf`, puis envoyer `X-CSRF-TOKEN` avec les opérations mutantes. L’inscription et la connexion sont également protégées contre les requêtes intersites. Après inscription, connexion ou déconnexion, récupérer un nouveau jeton. Le cookie de session est `HttpOnly`, `SameSite=Lax` et `Secure` en HTTPS.

Sur les routes de compte, un en-tête `Authorization: Bearer …` entraîne un refus sans contrôle CSRF : `403 ACCES_REFUSE` pour l’inscription et la connexion, `401 AUTHENTIFICATION_REQUISE` pour la consultation et la déconnexion. Pour les requêtes de la session navigateur, un jeton CSRF absent ou invalide entraîne `403 CSRF_INVALIDE`. La déconnexion invalide la session et ferme les connexions STOMP de la Console qui en dépendent (voir plus bas) ; une connexion ouverte avec un Bearer n’en dépend pas.

Un Animateur connecté peut créer une invitation à son Lieu par `creerInvitationAnimateur`, avec l’e-mail de l’invité et le CSRF de la session. Il transmet lui-même le lien `/invitation.html#cle=…`. La clé expire au bout de sept jours et le serveur conserve uniquement son empreinte. `consulterInvitationAnimateur` restitue le nom du Lieu, sa ville et l’e-mail de l’invité. `accepterInvitationAnimateur` reçoit la clé, le nom et le mot de passe avec un CSRF, accessible avant connexion. Il crée le compte au Lieu de l’invitation et ouvre la session. Tous les Animateurs du Lieu ont les mêmes droits.

Les deux opérations publiques reçoivent la clé dans leur corps JSON. La clé est exclue de l’URL des requêtes, des journaux et des événements. Les trois opérations répondent avec `Cache-Control: no-store` et refusent un en-tête Bearer en `403 ACCES_REFUSE`. Une clé expirée, inconnue ou déjà utilisée donne `404 INVITATION_INVALIDE`. L’e-mail est unique sans distinction de casse et un compte existant donne `409 EMAIL_DEJA_UTILISE` à la création ou à l’acceptation. La création du compte consomme l’invitation dans la même transaction. Chaque création d’invitation efface les invitations expirées du Lieu, qui en garde vingt en cours au plus (`409 LIMITE_ATTEINTE` au-delà).

Après un `403 CSRF_INVALIDE` sur une mutation par session, la Console relit `GET /api/csrf` et refait une seule tentative avec le même corps et la même `Idempotency-Key` lorsqu’elle était fournie. Ce refus du contrôle CSRF intervient avant l’exécution de la mutation.

Pour STOMP 1.2, le sous-protocole est `v12.stomp`. Dans `CONNECT`, la Console en session envoie le jeton CSRF associé au cookie du handshake. Un Joueur ou un Écran de salle envoie `Authorization: Bearer …`. À chaque `SUBSCRIBE` d’un Animateur connecté, le serveur vérifie le Lieu de la Soirée visée par le canal. Il s’agit de **headers STOMP de CONNECT**, pas d’un header HTTP arbitraire ajouté par le constructeur WebSocket du navigateur. Si un jeton Bearer est présent, l’identité est celle de ce jeton ; une session Animateur présente dans le même navigateur ne permet pas d’élargir ses droits. Le serveur vérifie l’origine, l’identité et chaque `SUBSCRIBE`, refuse les commandes métier `SEND`, et ferme les connexions dont l’accès a expiré ou été invalidé. L’utilisation de l’accès de l’Écran est limité au canal et aux vues décrits dans le tableau, et aux commandes HTTP de son lecteur décrites dans « Passage : appel, lecture et calage ».

Un `CONNECT` refusé (identité ou accès rejetés) reçoit une trame `ERROR` dont l’en-tête `message` porte un motif affichable en français et l’en-tête `code` le code du refus (`AUTHENTIFICATION_REQUISE`, `JOUEUR_EXCLU`…), puis le serveur ferme la WebSocket (code 1002). Le serveur répond `CONNECTED` uniquement à un `CONNECT` accepté. Avant `CONNECTED`, la coquille affiche le motif et attend que l’utilisateur actionne le bouton de reprise. Une trame `ERROR` reçue après `CONNECTED` reste une coupure ordinaire, suivie de la reconnexion habituelle. Une panne du serveur pendant le `CONNECT` ne produit pas de trame `ERROR`, et le client réessaie comme après une coupure.

Lorsqu’un secret Bearer opaque de forme valide ne permet pas d’identifier son porteur, le serveur renvoie le même motif pour une clé d’Écran invalide ou expirée et pour un jeton de Manette inconnu. Le motif conseille de rouvrir l’Écran de salle depuis la préparation de la Soirée pour obtenir une nouvelle clé ou de rejoindre la Soirée avec son code depuis la Manette.

Si le jeton de reconnexion correspond à un Joueur exclu, le serveur répond « Tu ne fais plus partie de cette Soirée. », avec le code `JOUEUR_EXCLU` (« Exclusion d’un Joueur »).

Le cookie de session ne suffit pas à faire d’une connexion STOMP celle de l’Animateur : il faut aussi `X-CSRF-TOKEN` dans `CONNECT`. Avec cet en-tête, un jeton invalide pour la session du handshake donne le motif « Le jeton CSRF est absent ou invalide. Resynchronise la Console d’animation. » Si le handshake n’a trouvé aucune session Animateur, le motif est « La session Animateur n’est plus active. Reconnecte-toi. » Si le serveur ne peut pas rattacher la session à la WebSocket, par exemple après une déconnexion entre le handshake et `CONNECT`, le motif est « La session Animateur ne peut pas être utilisée sur cette connexion. Resynchronise la Console d’animation. » Après `CONNECTED`, un second `CONNECT` est une erreur de protocole qui donne aussi une trame `ERROR` et une fermeture. Sans Bearer ni jeton CSRF, le serveur ignore la session du navigateur : en `dev` et `recette`, la connexion reste anonyme (Écran de salle d’une Soirée fictive, prototype), et en production elle est refusée. Un Écran de salle ouvert dans un navigateur déjà connecté en Animateur se connecte donc comme ailleurs.

La Console en session appelle `GET /api/csrf` avant chaque `CONNECT` STOMP, dès la première connexion et à chaque reconnexion.

La session expire après 30 minutes sans requête HTTP, et le trafic STOMP ne la prolonge pas. La Console connectée consulte donc `GET /api/animateurs/session` toutes les cinq minutes tant qu’elle est ouverte : la session tient toute la Soirée, Pilotage Automatique compris. À la déconnexion ou à l’expiration, le serveur ferme les connexions STOMP de cette session.

Sous `/api/soirees`, toute méthode non sûre (`POST`, `PUT`, `PATCH`, `DELETE`) envoyée avec le cookie de session et sans Bearer passe par le contrôle CSRF, y compris une route qui n’existe pas encore au contrat. Seule l’opération publique `rejoindreSoiree` y échappe, pour qu’un navigateur connecté puisse rejoindre une Soirée.

## Vues et événements

Les vues publiques ne contiennent aucune solution pendant `QUESTION_OUVERTE` ou `EN_PAUSE`. Les résultats personnels et les Points visibles sont publiés **après correction**. Les Questions privées de préparation ont leur propre schéma et une route réservée à l’Animateur ; elles ne sont jamais sérialisées directement sur un canal public.

Les événements portent `type`, `soireeId`, `revision`, `emisLe` et `donnees`. `donnees` est la **projection complète** de la vue concernée ; le navigateur la remplace atomiquement. Cela facilite la reprise après coupure et évite d’exiger la relecture de tous les deltas. Le `type` décrit la cause du changement. La version initiale `{type, donnees}` de la PR #30 devra donc être enrichie.

La salle suit `/topic/soirees/{soireeId}/salle`, la Console `/topic/soirees/{soireeId}/console` et la Manette `/topic/joueurs/{joueurId}`. La Manette utilise son canal personnel comme source complète de sa vue ; elle n’a pas besoin de combiner deux flux pour retrouver son état. La diffusion du serveur met à jour les projections concernées par chaque mutation, notamment tous les canaux Joueur lorsque le Quiz avance.

L’ordre est garanti **par destination et par Soirée**, avec une révision contiguë croissante pour chaque événement publié sur cette destination. Deux destinations ont des compteurs indépendants : une révision de salle n’est pas comparable à une révision de Manette. Les captures HTTP, mutations et attributions de révision doivent être cohérentes avec la sérialisation d’une même Soirée. Les messages ne constituent pas un journal durable ; un écran resynchronise sa vue après toute coupure, erreur d’application ou rupture dans la suite des révisions. Les heartbeats STOMP détectent les connexions inactives ; le rythme prévu dans le contrat est de dix secondes.

La salle et la Console reçoivent le champ facultatif `palmaresKaraoke` hors du bloc `karaoke`. Avant la fin de la Soirée, le serveur le renseigne dans les captures et les événements lorsque la dernière Manche terminée est de Karaoké et qu’aucune Manche n’est en cours ni en pause. Il émet `null` dans les autres cas. Le Palmarès réunit les Passages aux votes clos des Manches de Karaoké de la Soirée. Il les trie par moyenne exacte décroissante, puis par nombre de votes décroissant et enfin par numéro croissant. Les Passages sans vote viennent à la fin, par numéro, sans rang ni moyenne. Chaque ligne reprend le même `ResumeChanson` que la File d’attente et le Vote du public, avec l’origine et les données de la Bibliothèque de base selon le catalogue. Avant la fin de la Soirée, la salle et la Console reçoivent la même liste complète. L’Écran de salle en affiche les trois premiers Passages classés, puis « et N autres Passages », où N compte les Passages non affichés, sans vote compris. Cette ligne s’affiche si au moins un Passage est classé et si d’autres Passages restent dans la liste (#236). Quand la Soirée se termine (#118), dès qu’une Manche de Karaoké a été terminée, la Console reçoit le Palmarès complet quel que soit le dernier Mode joué, et la salle reçoit jusqu’à trois Passages classés, qu’elle affiche à côté du Podium final. Sans Manche de Karaoké terminée, le champ vaut `null`. La Manette ne reçoit pas ce champ.

## Transition entre Manches en Pilotage Automatique

En Pilotage Automatique, la fin d’une Manche ouvre une transition de quinze secondes (réglage `croustyquizz.manche.dureeTransitionSecondes`). La fin naturelle et `piloterManche` `TERMINER` l’ouvrent de la même façon. Au Karaoké, cela inclut la fin automatique quand le dernier Passage est clos, la File d’attente est vide et aucun vote n’est ouvert. La clôture d’une Manche par `piloterSoiree` `TERMINER` n’en ouvre aucune : la Soirée se termine aussitôt.

Pendant la transition, les vues de la salle, de la Console et de chaque Manette portent `transitionManche`, avec `finPrevueLe`, l’échéance, et `modeSuivant`, le Mode de jeu de la première Manche encore prête dans l’ordre du programme. `modeSuivant` vaut `null` après la dernière Manche : la transition annonce alors la fin de la Soirée. Le champ vaut `null` dès qu’une Manche est en cours ou en pause, que la Soirée n’est plus `EN_COURS`, que son Heure de fin est atteinte ou qu’aucune transition n’est enregistrée. Chaque écran calcule le compte à rebours depuis `finPrevueLe` et l’heure du serveur, sans publication à chaque seconde.

À l’échéance, le serveur fait l’équivalent de `MANCHE_SUIVANTE` : il démarre la Manche suivante (`manche-demarree`), ou termine la Soirée si le programme est épuisé (`soiree-terminee`). Ces deux vues portent `transitionManche` nul. L’Animateur peut abréger la transition par `MANCHE_SUIVANTE`, qui l’efface au démarrage de la Manche, ou terminer la Soirée par `TERMINER` ; l’échéance ne fait alors plus rien. Aucune pause n’existe pendant la transition, faute de Manche active. Si l’enchaînement échoue, le serveur republie les trois vues par `manche-terminee`, `transitionManche` nul, et l’Animateur garde `MANCHE_SUIVANTE`. Si la base est indisponible à l’échéance, le serveur réessaie toutes les cinq secondes : d’ici là, les vues gardent la transition échue.

À l’Heure de fin, la Soirée se clôt et une transition éventuelle disparaît. L’Heure de fin prime sur l’enchaînement, même si les deux échéances coïncident ou sont déjà passées au redémarrage. Toute nouvelle commande de lancement de la Soirée ou de passage à la Manche suivante peut alors recevoir `409 ETAT_INCOMPATIBLE`.

Après un enchaînement réussi, si la suppression de la transition échoue, le serveur réessaie uniquement cette suppression toutes les cinq secondes, sans publier de nouvel événement.

La transition est enregistrée, et n’est effacée qu’avec la Manche qu’elle démarre ou après la fin de la Soirée : après un redémarrage, même survenu pendant l’enchaînement, le serveur la reprend pour le temps qui restait, ou aussitôt si l’échéance est passée. Une Soirée qui n’est plus en Pilotage Automatique au redémarrage (Soirée de démonstration) perd sa transition. En Pilotage Manuel, rien ne change : `transitionManche` reste `null` et l’Animateur enchaîne les Manches.

## Vues par blocs

Selon l’[ADR 0006](../adr/0006-commandes-de-manche-et-vues-par-blocs.md), les trois vues partagent une partie commune : Soirée, Manche active, Joueurs, Classement général et dernier Buzz ; la Console porte aussi le programme et la Manette ses informations personnelles. Le champ obligatoire `modeEnCours` vaut `QUIZ`, `BLIND_TEST`, `KARAOKE`, `FREESTYLE` ou `null` hors Manche.

La Manche en cours remplit le seul bloc de son Mode de jeu (`quiz`, `blindtest`, `karaoke` ou `freestyle`). Ce bloc peut rester `null` sans fournisseur ou après la fin. Les autres blocs valent `null` ou sont absents. Hors Manche, `modeEnCours` vaut `null` et tous les blocs sont nuls ou absents ; les anciens exemples `quiz: {phase: ATTENTE}` hors Manche deviennent donc `quiz: null`. Une vue porte au plus un bloc non nul, correspondant à `modeEnCours` : cette règle est validée par le schéma partagé `BlocsDeMode` sur les trois destinations. Le serveur compose une vue dont `modeEnCours` correspond à la Manche active.

`quiz` est facultatif, de type `EtatQuiz` ou `null`. `blindtest` est facultatif, de type `BlocBlindTestSalle`, `BlocBlindTestConsole` ou `BlocBlindTestManette` selon la destination, ou `null`. `karaoke` et `freestyle` sont facultatifs, avec un schéma par destination (`BlocKaraokeSalle`, `BlocKaraokeConsole` ou `BlocKaraokeManette` ; `BlocFreestyleSalle`, `BlocFreestyleConsole` ou `BlocFreestyleManette`), ou `null`. Un bloc Karaoké, Blind test ou Freestyle non nul exige une Manche active de son Mode en `EN_COURS` ou `EN_PAUSE`. La création et la description des Manches acceptent `QUIZ`, `BLIND_TEST`, `KARAOKE` et `FREESTYLE`, avec les réglages propres à chaque mode (section Blind test pour `ReglagesBlindTest`). La confidentialité du Quiz reste inchangée : si le bloc `quiz` est présent et non nul, aucun résultat personnel n’est révélé en `ATTENTE`, `QUESTION_OUVERTE` ou `EN_PAUSE`. En `KARAOKE` et `FREESTYLE`, `derniereReponse` et `resultatPersonnel` restent obligatoires et nuls, même sans bloc fourni.

Dans la partie commune de la Manette, `eligiblePourMancheActive` dit si le Joueur prend part à la Manche active. Pour un Joueur arrivé pendant une Manche, le serveur le met à `true` quand le Mode de jeu admet les arrivées en cours (Quiz, décision de #14 ; Blind test, ADR 0009 ; Karaoké ; Freestyle), à `false` sinon. Au Blind test, le retardataire peut buzzer dès le Morceau en cours. Les pages n’en déduisent rien d’autre : le message « Tu participeras à la prochaine Manche » s’appuie sur ce seul champ, sans regarder `modeEnCours`. La règle de jeu reste au serveur, et un futur Mode de jeu n’a rien à ajouter côté navigateur.

Dans `joueurs`, `connecte` dit si la Manette du Joueur est en ligne (#8). Un Joueur est connecté dès son arrivée et le reste tant qu’il n’a ouvert aucune connexion STOMP. Il passe à `false` quand se ferme la dernière connexion STOMP ouverte avec son jeton, et revient à `true` au `CONNECTED` suivant d’une connexion encore ouverte. Une Manette déconnectée garde sa place, son pseudo, son canal et ses points dans la Soirée et revient avec son jeton de reconnexion.

Chaque changement de présence publie `joueurs-modifies` uniquement à la salle et à la Console, sous le verrou de la Soirée. Une connexion de plus ou de moins qui ne change pas l’état ne déclenche aucune publication. Les Manettes voient la présence à jour à la prochaine vue publiée vers elles pour une autre cause. Une capture rend la dernière vue publiée (ADR 0004), où la présence peut être en retard. L’arrivée d’un nouveau Joueur continue de publier `joueurs-modifies` sur les trois destinations.

Le serveur tient la présence en mémoire par Soirée. Après un redémarrage, tous les Joueurs sont de nouveau réputés connectés jusqu’à la fermeture d’une connexion. La vue `soiree-terminee` garde la présence constatée à la fin. Le serveur oublie alors la présence des Joueurs de cette Soirée et cesse de suivre et de publier leurs changements de présence (#266). Une vue assemblée plus tard, à la suite d’un `musique-attente-modifiee` ou d’un redémarrage, répute tous les Joueurs connectés.

Les captures HTTP et les messages STOMP utilisent les mêmes schémas de vue. Les trois canaux restent inchangés et chaque message remplace toujours la vue complète, partie commune et blocs compris.

## Exclusion d’un Joueur (#11)

L’Animateur exclut un Joueur depuis la liste des Joueurs de la Console, après confirmation : `exclureJoueur` (`PUT /api/soirees/{soireeId}/exclusions/{joueurId}`, sans corps). L’Exclusion est définitive, pour la Soirée et pour la Manette du Joueur ; elle est réglée par valeur, si bien qu’exclure un Joueur déjà exclu réussit sans publication. Elle reste à l’Animateur, même en Libre-service ou avec une Délégation (`403 ACCES_REFUSE`), et exige une Soirée `OUVERTE` ou `EN_COURS` (`409 ETAT_INCOMPATIBLE`).

Dans une seule transaction, sous le verrou de la Soirée, le serveur marque le Joueur exclu et efface sa Délégation, puis publie `joueurs-modifies` à la salle, à la Console et aux Manettes des autres Joueurs. Le Joueur disparaît de `joueurs` et du Classement général ; son pseudo reste pris dans la Soirée, pour que personne ne se fasse passer pour lui. Après ce commit, toujours sous le verrou, le Départ le retire des Manches actives (Passages en attente, Invitations ; voir « Passages à plusieurs ») : un échec de ce retrait est journalisé sans annuler l’Exclusion. Enfin le serveur ferme les connexions STOMP de sa Manette.

Le jeton du Joueur exclu ne donne plus accès à rien. Toute requête HTTP qui le porte reçoit `403 JOUEUR_EXCLU`, et chaque `CONNECT` une trame `ERROR` de code `JOUEUR_EXCLU`, avec le motif « Tu ne fais plus partie de cette Soirée. ». La Manette distingue ainsi l’Exclusion d’un jeton inconnu (`401`), qu’elle oublierait : elle affiche un écran d’Exclusion, sans bouton de reprise, et ne reprend plus cette Soirée d’elle-même, même par son QR code. Elle garde le jeton : elle l’envoie en Bearer à `rejoindreSoiree` quand elle revient avec le code de la même Soirée, et le serveur répond `403 JOUEUR_EXCLU`, quel que soit le pseudo. Vider les données du navigateur efface ce jeton : sans compte, l’Exclusion ne suit pas une personne au-delà de sa Manette.

## Signalements et Avertissement (#31)

Un Joueur présent signale depuis sa Manette le pseudo ou le comportement d’un autre Joueur présent de la Soirée : `signalerJoueur` (`PUT /api/soirees/{soireeId}/signalements/{joueurId}`, avec un `motif` facultatif de 1 à 120 caractères). Un Joueur ne peut pas se signaler lui-même (`409 SIGNALEMENT_INTERDIT`), ni signaler deux fois le même Joueur (`409 SIGNALEMENT_DEJA_ENVOYE`). La Console reçoit `signalements-modifies` et affiche `signalements`, la liste des Signalements ouverts regroupés par Joueur visé (`joueurId`, `pseudo`, `nombre`, `motifs`). Ni l’Écran de salle ni les Manettes ne reçoivent les Signalements.

Depuis un Signalement ou la liste des Joueurs, l’Animateur choisit :
- **Classer sans suite** : `classerSignalements` (`DELETE /api/soirees/{soireeId}/signalements/{joueurId}`, réglée par valeur, `204`), qui classe les Signalements ouverts visant ce Joueur (ils restent en base : leurs auteurs ne peuvent pas les renvoyer, `409 SIGNALEMENT_DEJA_ENVOYE`) et publie `signalements-modifies` sur la Console.
- **Avertissement** : `avertirJoueur` (`PUT /api/soirees/{soireeId}/avertissements/{joueurId}`, réglée par valeur, `204`), réservée à l’Animateur (`403 ACCES_REFUSE` pour un Joueur, même délégué). Sous le verrou de la Soirée, le serveur marque le Joueur averti (`averti: true` dans `VueManette`), classe ses Signalements ouverts et publie `joueurs-modifies` à la Console et à la Manette du Joueur visé. La Manette du Joueur averti se bloque sur un écran « Change de pseudo » jusqu’à ce qu’il choisisse un nouveau pseudo.
- **Exclusion** : `exclureJoueur` (#11), qui efface aussi les Signalements concernant le Joueur exclu.

Le Joueur averti choisit un nouveau pseudo par `changerPseudo` (`PUT /api/soirees/{soireeId}/pseudo`, corps `ChangementPseudo` avec `pseudo` de 1 à 30 caractères). Le nouveau pseudo doit différer de l’ancien (`422 PSEUDO_REFUSE` s’il garde la même clé normalisée), passer par `FiltreDePseudos` (`422 PSEUDO_REFUSE`) et ne pas être déjà pris dans la Soirée (`409 PSEUDO_DEJA_PRIS`). Une fois accepté (`200`, corps `JoueurPublic`), l’Avertissement est levé (`averti: false`), le Joueur conserve ses Points et reprend la partie là où il en était, et le serveur publie `joueurs-modifies` à la salle, à la Console et aux Manettes : le nouveau pseudo remplace l’ancien sur l’Écran de salle et dans le Classement général.

Tant qu’un Joueur est averti dans une Soirée ouverte ou en cours, toute commande de sa Manette autre que `changerPseudo` (Buzz, Réponses, Libre-service, inscription à un Passage, Signalement…) et toute nouvelle arrivée avec son jeton gardé (`rejoindreSoiree`) reçoivent `409 JOUEUR_AVERTI` : le serveur applique l’Avertissement sous le verrou de la Soirée, pas seulement la page. Les lectures (capture de la Manette) restent permises pour afficher l’Avertissement. L’Avertissement cesse à la clôture de la Soirée (`averti: false` en `TERMINEE`), ce qui permet au Joueur de s’inscrire comme Contact après la fin.

## Format Équipe (#342)

En Format Équipe (ADR 0015), chaque vue porte `equipes`, de la plus ancienne à la plus récente, et chaque Joueur de `joueurs` son `equipeId`, null tant qu’il n’a pas choisi. En Format Solo, ces deux champs sont absents. Les écrans groupent la liste des Joueurs par Équipe, puis « Sans Équipe ». L’Écran de salle, dont la liste tient en quatre lignes, met « Sans Équipe » en tête, et son accueil montre l’Équipe de chaque arrivée.

Après son pseudo, la Manette propose de créer une Équipe (`creerEquipe`, le créateur en devient membre) ou d’en rejoindre une (`choisirEquipe`). Le nom suit les règles du pseudo : de 1 à 30 caractères, filtre des noms injurieux (`422 NOM_REFUSE`), unique dans la Soirée sans tenir compte des accents, de la casse ni des espaces (`409 NOM_DEJA_PRIS`). Chaque changement publie `joueurs-modifies` à la salle, à la Console et aux Manettes. Recréer le nom de son Équipe et rejoindre son Équipe actuelle réussissent sans publication.

Le Joueur change librement d’Équipe tant que la Soirée est `OUVERTE`. Une fois la Soirée `EN_COURS`, son Équipe est figée : un retardataire sans Équipe en choisit une, puis son choix est figé à son tour (`409 ETAT_INCOMPATIBLE` ensuite). Tant qu’il n’a pas d’Équipe, un Joueur suit la Soirée sans jouer : son Buzz ou sa Réponse de Quiz reçoit `409 EQUIPE_REQUISE`, un refus retenu pour son `envoiId` comme les autres refus de jeu. Avant le lancement, une Équipe que son dernier membre quitte disparaît, et une Soirée compte au plus 30 Équipes (`409 LIMITE_ATTEINTE`) : un Joueur ne peut pas en créer sans fin.

**Création et gestion des Équipes (#343).** Le réglage `creationEquipes` de la Soirée, en Format Équipe seulement, dit qui crée les Équipes : `JOUEURS` (par défaut) ou `ANIMATEUR`. L’Animateur le choisit à la création de la Soirée, dans la même transaction, ou par `reglerCreationEquipes`, en préparation et tant que la Soirée est ouverte ; les Équipes existantes restent. Avec `JOUEURS`, chaque Joueur crée son Équipe (`creerEquipe`) et en devient membre. Avec `ANIMATEUR`, l’Animateur prépare les Équipes depuis la Console (`creerEquipePreparee`, dédupliquée par `Idempotency-Key`), dès la préparation et sans en être membre, et la Manette ne propose plus que de les rejoindre ; un Joueur délégué `EQUIPES` (#67) peut les préparer à sa place, notamment en Libre-service, sans en devenir membre lui non plus. Chaque Équipe garde la règle sous laquelle elle est née : une Équipe créée par un Joueur disparaît, avant le lancement, quand son dernier membre la quitte ; une Équipe préparée reste, même si le réglage change. Quel que soit le réglage, l’Animateur ou le délégué `EQUIPES` renomme une Équipe (`renommerEquipe`) ou la supprime (`supprimerEquipe`, après confirmation) ; ses membres sont alors « sans Équipe » et en choisissent une de nouveau, même la Soirée lancée. Le délégué ne supprime pas sa propre Équipe. Une fois la Soirée lancée, une Équipe qui a des Points ne se supprime pas (`409 ETAT_INCOMPATIBLE`). Chaque changement publie `joueurs-modifies` aux trois destinations.

**Classement par Équipe (#344).** En Format Équipe, le Classement général classe les Équipes : chaque ligne porte l’identifiant de l’Équipe (`concurrentId`) et son nom. Les Modes de jeu attribuent leurs Points au Joueur, et le serveur les compte à l’Équipe dont il est membre : l’Équipe étant figée au lancement et un Joueur sans Équipe ne marquant rien, chaque Point a une seule Équipe. Un Joueur exclu disparaît des listes, mais son Équipe garde ses Points. Le Classement de la salle, de la Console et des Manettes, comme le Podium final, montrent donc les Équipes. Le départage reste celui du Solo (bonnes réponses, puis temps cumulé) ; le Quiz et le Blind test en Équipe (#345, #346) n’y comptent qu’une action par Équipe.

**Blind test en Équipe (#346).** Le Buzz d’un membre donne la main à ce seul Joueur, qui saisit la Proposition ; ses coéquipiers voient « Tom a la main », comme les autres Joueurs. Une Proposition jugée vaut pour toute l’Équipe sur ce Morceau : si un champ demandé est faux ou vide, `bloque` passe à vrai pour chacun de ses membres, et dans tous les cas l’Équipe ne reprend plus la main (`peutBuzzer` faux, `409 BUZZ_NON_AUTORISE`). Un Morceau compte donc au plus une bonne réponse par Équipe (ADR 0009, point 12). Les Points vont au Joueur qui a proposé et comptent à son Équipe (#344) ; un arbitrage les rend ou les retire de la même façon. `joueursBloques` de la Console reste la liste des Joueurs jugés faux.

## Reconnexion sans fenêtre de perte

Un simple « lire l’état puis s’abonner » peut perdre un événement entre les deux opérations. Le contrat utilise la séquence suivante pour chaque écran :

1. Ouvrir la connexion authentifiée, générer un UUID neuf pour l’abonnement et envoyer `SUBSCRIBE` avec cet UUID dans le header `id`. Le serveur rattache l’abonnement installé à cette connexion, à son acteur et à sa destination.
2. Mettre immédiatement les messages reçus en tampon. Appeler la route `/etat/salle`, `/etat/console` ou `/etat/manette` avec `?abonnementId=<cet UUID>`.
3. Tant que l’abonnement n’est pas installé ou autorisé pour cet acteur et cette vue, le serveur répond `409 ABONNEMENT_INACTIF`. Réessayer après une courte attente, avec un nombre de tentatives borné ; si la connexion tombe, recommencer avec un nouvel UUID. On ne suppose pas que le broker simple Spring implémente les `RECEIPT` de STOMP.
4. Après vérification de l’abonnement, le serveur capture une vue et sa révision au même point cohérent. La réponse restitue l’UUID d’abonnement, cette révision et l’heure du serveur.
5. Installer la vue reçue, ignorer les événements de révision inférieure ou égale à la capture, puis appliquer dans l’ordre ceux qui la suivent. Ignorer également les doublons. Si une révision manque, abandonner cette synchronisation et récupérer une nouvelle vue cohérente.
6. Une réponse HTTP appartenant à un ancien abonnement ne peut remplacer la vue du nouvel abonnement. Borner le tampon ; si sa capacité est dépassée, recommencer la synchronisation. L’écran reste en état de reconnexion tant que cette procédure n’a pas réussi.

Après le délai de conservation des vues d’une Soirée terminée (24 h par défaut), les captures reconstruisent la vue en révision `0` et le serveur cesse de publier sur les destinations de la Soirée.

L’ordre « abonnement effectivement installé avant capture » empêche la fenêtre de perte, y compris lorsque la réponse HTTP est retardée et qu’un événement plus récent arrive avant elle. Les détails de registre d’abonnement appartiennent à l’adaptateur temps réel ; l’interface promise aux écrans est la vérification de l’UUID et la capture cohérente. Sans paramètre `abonnementId`, les routes d’état restent des lectures ponctuelles, sans garantie de raccordement à un flux.

La Manette retrouve ainsi ses points et sa Réponse déjà enregistrée. Les Questions manquées ne sont pas rejouées ; un Joueur arrivé au milieu d’une Manche de Quiz voit `eligiblePourMancheActive: true` et joue aussitôt, y compris la Question en cours s’il reste du temps. Au Karaoké, le serveur met ce champ à `true` pour le retardataire, qui s’inscrit dès son arrivée (voir « Vues par blocs »). Les actions périmées ne sont jamais rejouées automatiquement.

## Réponses, délais et envois répétés

Le corps d’une Réponse contient uniquement `envoiId` et `propositionId`. L’identité vient du jeton, et l’étape est identifiée dans la route. Le serveur horodate et ordonne les actions ; une date ou un nombre de points transmis par le téléphone est refusé par le schéma.

Après contrôle d’identité et de portée, le serveur traite les répétitions **avant** de vérifier si la Question est encore ouverte :

| Cas | Résultat attendu |
|---|---|
| Première Réponse éligible, reçue strictement avant l’échéance | `200`, accusé immuable sans indication de justesse |
| Même auteur, même route, même `envoiId` et même contenu | Même statut et même accusé initial ; aucun nouveau point ou événement, même après clôture |
| Même envoi réutilisé avec un autre contenu | `409 ENVOI_REUTILISE` |
| Nouvel envoi tentant de modifier une Réponse acceptée | `409 REPONSE_DEJA_ENREGISTREE` |
| Première réception à l’échéance ou après | `409 HORS_DELAI` |
| Autre étape, Manche inactive ou Joueur non éligible | `409 ETAPE_INACTIVE` ou `ETAT_INCOMPATIBLE` |

Un retry après perte de confirmation réutilise donc l’UUID et le corps conservés avant le premier envoi. La déduplication reste disponible jusqu’à expiration de l’accès Joueur, au minimum jusqu’à la fin de la Soirée ; les garanties après clôture supposent une identité encore valide. Les commandes de pilotage et d’ouverture utilisent le même principe via le header `Idempotency-Key`. Les codes et corps d’erreur sont décrits par `Probleme` dans `schemas.yaml`.

Une commande visant un objet porte sa cible et la version sur laquelle l’acteur a décidé : si la cible a changé et rend la commande sans objet, le serveur répond `409 COMMANDE_PERIMEE` sans mutation ([ADR 0006](../adr/0006-commandes-de-manche-et-vues-par-blocs.md)). La Révision d’un écran ne sert jamais de garde de commande. Le Quiz conserve sa garde `etapeId` : absent ou non courant, il entraîne `409 ETAPE_INACTIVE`. Ce champ est facultatif dans `CommandeManche`, mais seulement quand la Manche n’a pas d’étape courante : un Passage actif de Karaoké ou de Freestyle en a une, créée à l’appel, que le pilotage doit citer.

Pour `PASSER_ETAPE`, le champ facultatif `phase` de `CommandeManche` contient la valeur de la phase dans la Vue synchronisée affichée par la Console au clic pour l’étape visée. Après validation de `etapeId`, si le Mode de jeu déclare une phase courante différente de celle fournie, `piloterManche` répond `409 COMMANDE_PERIMEE` sans mutation de la Manche ni publication. `METTRE_EN_PAUSE`, `REPRENDRE` et `TERMINER` ignorent la phase lors du pilotage. Une `phase` omise ou à `null` a le même effet et la même empreinte d’idempotence. Pour toute action, une chaîne vide ou composée uniquement de blancs donne `400 REQUETE_INVALIDE`.

Une base ou une transaction indisponible produit `503 SERVICE_INDISPONIBLE` au format `Probleme`, décrit par la réponse réutilisable `Erreur503`. L’envoi peut être réessayé avec le même `envoiId`, ou la même clé `Idempotency-Key` pour les commandes de pilotage et d’ouverture, et le même contenu.

Un accusé HTTP retrouvé après répétition est un reçu de l’opération initiale : il ne doit pas remplacer une projection temps réel plus récente. Les écrans prennent leur état courant dans les captures cohérentes et événements révisés, même lorsqu’une ancienne réponse HTTP finit par arriver.

Le Buzz du socle est disponible dans une Soirée ouverte ou en cours hors Manche active. Son UUID peut être envoyé comme `envoiId` JSON ou comme `Idempotency-Key` ; les deux formes désignent le même envoi. Un Buzz accepté reçoit un rang croissant à partir de 1 dans la Soirée. Le reçu est conservé, et `buzz-recu` transporte ce Buzz dans `dernierBuzz` des vues complètes de la salle, de la Console et des Manettes. Les captures et événements ultérieurs conservent le dernier Buzz accepté.

La pause gèle le temps restant ; la reprise crée une nouvelle échéance serveur. En Manuel, `PASSER_ETAPE` clôt d’abord une Question ouverte et montre sa correction ; un nouvel appel, avec un nouvel identifiant d’envoi, passe à la Question suivante. Après la dernière correction, la Manche est terminée. L’Animateur demande ensuite `MANCHE_SUIVANTE`, qui clôt la Soirée si le programme est épuisé. L’arrêt explicite d’une Manche abandonne l’étape non corrigée sans lui attribuer de points.

## Limite de requêtes

Avant toute exposition publique (#4), le serveur limite le Buzz, les Réponses, l’accès à une Soirée, la connexion et l’inscription de l’Animateur (#238), l’inscription comme Contact du Lieu (#32) et le serveur MCP de l’Assistant (#363). Au-delà du seuil, il répond `429 TROP_DE_REQUETES` au format `Probleme` (réponse réutilisable `Erreur429`), avec `Cache-Control: no-store` et `Retry-After` en secondes. Le refus ne crée aucun reçu ni mutation. La Manette affiche le `detail` et attend une nouvelle action du Joueur.

Chaque seuil a un compteur par clé. Les routes limitées par jeton donnent à chaque Manette son propre compteur. Sur les routes limitées par adresse IP, les appareils qui partagent une adresse utilisent la même rafale. Le tableau donne les seuils par défaut, réglables comme décrit dans [le guide de déploiement](../deploiement.md#limite-de-requêtes).

| Routes | Clé | Rafale, puis rythme |
|---|---|---|
| `envoyerBuzz` | jeton (`Authorization`) | 10, puis 5 par seconde |
| `envoyerReponse`, `deposerBrouillonProposition`, `validerProposition`, `voterPassage` | jeton | 20, puis 10 par seconde |
| `designerMeilleurInterprete` | jeton, même seau que `voterPassage` | 20, puis 10 par seconde |
| `rejoindreSoiree`, codes inconnus (`404 CODE_ACCES_INVALIDE`) | adresse IP | 20, puis 1 toutes les 3 s |
| `rejoindreSoiree`, toutes les arrivées | adresse IP | 120, puis 1 toutes les 3 s |
| `creerAccesEcran` | adresse IP | 10, puis 1 toutes les 6 s |
| `consulterQrCodeSoiree` | jeton | 10, puis 1 par seconde |
| `connecterAnimateur` | adresse IP | 20, puis 1 toutes les 3 s |
| `connecterAnimateur`, échecs d’identification (`401 IDENTIFIANTS_INVALIDES`) | couple e-mail normalisé et adresse IP | 5, puis 1 toutes les 30 s |
| `inscrireAnimateur` | adresse IP | 20, puis 1 toutes les 30 s |
| `inscrireContact` | adresse IP, toutes Soirées confondues | 60, puis 1 toutes les 6 s |
| serveur MCP de l’Assistant (`/mcp`, schéma `cleDAssistant`), avant toute recherche de la Clé | adresse IP | 120, puis 2 par seconde |

Le seuil par adresse IP borne les vérifications BCrypt, y compris quand les e-mails diffèrent. Après validation de la saisie, un couple e-mail et adresse IP qui a épuisé ses essais reçoit `429` avant la vérification du mot de passe. Sur le même réseau, les variantes de casse d’un e-mail partagent ce seau, même si le compte est inconnu. Une autre adresse IP a son propre seau pour le même e-mail. Seul un échec d’identification crée ou débite un seau pour ce couple. La rafale de 20 inscriptions permet à plusieurs Animateurs de créer leur compte en même temps derrière un NAT commun.

Sur une route limitée par jeton, une requête sans `Authorization` est comptée sur son adresse IP. Une arrivée acceptée ou refusée pour son pseudo ne consomme pas d’essai de code, si bien qu’une salle de 60 Joueurs derrière le même Wi-Fi peut arriver d’un coup. Le seau des codes n’est consulté qu’une fois la réponse connue : un code inconnu au-delà de la limite reçoit `429` au lieu de `404`, mais un code qui mène à une Soirée ouverte n’est jamais refusé par ce seau, même si d’autres téléphones du même réseau ont épuisé leurs essais. Seule la limite de toutes les arrivées vaut aussi pour lui.

Chaque seuil garde au plus un nombre fixe de clés en mémoire (`plafond-cles`). Au plafond, une clé nouvelle passe sans être comptée, sauf pour les codes inconnus : un code inconnu d’une adresse nouvelle reçoit alors `429`, un bon code passe toujours. Remplir une table n’affecte pas les autres.

Si la table des couples e-mail et adresse IP est pleine, les couples déjà suivis restent limités. Les nouveaux couples relèvent du seul seuil par adresse IP jusqu’à ce qu’une place se libère. Ce fonctionnement permet aux Animateurs de continuer à se connecter quand la table est saturée.

## Blind test

Les règles sont celles de l’[ADR 0009](../adr/0009-deroulement-du-blind-test.md). Ce qui suit les décrit vues du réseau ; [exemples/parcours-blindtest.yaml](exemples/parcours-blindtest.yaml) les illustre.

**Préparation.** `ajouterManche` accepte `BLIND_TEST` avec `ReglagesBlindTest` : une source (`PLAYLIST` ou `GENRE` Deezer, par son identifiant) et un nombre de Morceaux de 1 à 50. Le serveur tire les Morceaux qui ont un extrait, hors du verrou de la Soirée. Ces réglages sont publics : la partie commune les publie tels quels à toutes les destinations (`mancheActive.reglages`). La sélection tirée reste donc dans l’état privé du mode et n’y figure jamais. Une source que Deezer ne connaît pas (son erreur `800`, « pas de données »), ou qui n’a pas assez de Morceaux jouables pour le nombre demandé : `422 SOURCE_MUSICALE_INVALIDE`, avec un `detail` qui dit quoi corriger. Réessayer sans changer les réglages ne servira à rien. Deezer injoignable, en panne, trop lent ou qui signale une autre erreur (quota, service occupé) : `503 SOURCE_MUSICALE_INDISPONIBLE`. Dans les deux cas, aucune Manche n’est ajoutée.

**Sélection composée (#295).** La source `SELECTION` laisse l’Animateur choisir ses Morceaux. `ajouterManche` la reçoit sans `nombreMorceaux` et sans appeler Deezer : la Manche part avec une Sélection vide et `nombreMorceaux: 0`. `rechercherMorceaux` cherche dans le catalogue (saisie de 1 à 120 points de code, `rechercheId` renvoyé tel quel) et rend au plus 20 Morceaux qui ont un extrait. `composerSelection` remplace la Sélection d’un bloc par une liste ordonnée de 0 à 50 identifiants Deezer, jouée dans cet ordre ; « Mélanger » réordonne la liste dans la Console avant l’envoi. Le serveur redemande au catalogue, hors du verrou de la Soirée, chaque Morceau absent de la Sélection précédente, tient `reglages.nombreMorceaux` égal à la taille de la Sélection et publie `programme-modifie` sur la Console. Un identifiant répété est hors schéma (`400 REQUETE_INVALIDE`) ; un Morceau inconnu ou sans extrait, ou deux Morceaux que la correction ne distingue pas (même règle que le tirage), donnent `422 SELECTION_INVALIDE` avec un `detail` qui les nomme, Sélection inchangée. Les trois routes sont réservées à un Animateur du Lieu, sur une Manche de Blind test de source `SELECTION` (`409 ETAT_INCOMPATIBLE` sinon) ; la recherche et la composition, à une Soirée en `PREPARATION` ou `OUVERTE` dont le programme n’a pas commencé. `consulterSelection` relit la Sélection à tout moment. `MorceauDuCatalogue`, `ResultatsCatalogueMusical` et `SelectionComposee` ne figurent dans aucune vue ni aucun événement.

**Phases d’un Morceau.** `PREPARATION` (le serveur demande le lien d’extrait hors du verrou), `EXTRAIT`, `PROPOSITION` (un Joueur a la main), `REVELATION`. `etapeId` identifie le Morceau courant ; il est attribué par le serveur et n’est jamais l’identifiant Deezer. `lecture` décrit les 30 s d’extrait menées par l’Horloge du serveur : en lecture depuis `positionMs` à l’instant `depuisLe`, ou en pause à `positionMs`. Les 30 s partent de la mise en lecture et s’arrêtent pendant la saisie et les pauses de la Manche. L’Écran de salle s’aligne sur `lecture` sans rien signaler ; un Écran rechargé reprend à la bonne position.

**Confidentialité.** La vue salle est lisible par un Joueur : elle ne porte jamais l’identifiant Deezer, ni le titre, ni l’artiste avant leur Révélation, hors partie déjà trouvée. Elle porte `lienExtrait`, le lien signé rendu par Deezer, en phases `EXTRAIT` et `PROPOSITION` seulement. `revelation` (titre, artiste, artistes, pochette) n’est non nul qu’en phase `REVELATION`, sur les trois destinations. `artistes` liste tous les artistes du Morceau, rôles `Main` et `Featured` de Deezer, l’artiste principal (`artiste`) en premier : le serveur les lit à la préparation du Morceau, dans l’appel qui rend le lien d’extrait (#326). La Console porte en plus `reponse` et `joueursBloques`. Avant la mise en lecture, `reponse` ne porte que l’artiste principal. Une fois les contributeurs chargés, chaque artiste est jugé séparément (#327). Avant le premier artiste trouvé, `artistesRestants` vaut `null` sur les trois destinations, et seule la Manette qui a la main reçoit `champsArtiste` : un featuring ne se trahit pas avant (#327). La Manette porte en plus `peutBuzzer`, `bloque`, `aLaMain` (jamais en même temps que `bloque`), `champsDemandes`, et `monBrouillon`, visible de son seul auteur quand il a la main.

**Buzz.** Pendant une Manche de Blind test, `envoyerBuzz` exige `mancheId` et l’`etapeId` du Morceau visé (`400 REQUETE_INVALIDE` sinon) et transmet le Buzz au déroulement de la Manche. Le premier Buzz accepté d’un Joueur ni bloqué ni déjà jugé sur ce Morceau, en phase `EXTRAIT`, lui donne la main : l’extrait se met en pause, `main` porte son échéance de saisie (20 s), puis `buzz-recu`. `rang` est l’ordre du Buzz parmi les Buzz acceptés du Morceau, et `dernierBuzz` reprend le Buzz qui a pris la main. Une cible qui n’est plus la Manche ou le Morceau courant reçoit `409 COMMANDE_PERIMEE`, distinct des refus de jeu : Joueur bloqué ou déjà jugé sur ce Morceau (même débloqué par un arbitrage), main déjà prise ou phase autre que `EXTRAIT` donnent `409 BUZZ_NON_AUTORISE`. Le même envoi rend son reçu initial, même après la fin du Morceau.

**Proposition de titre.** Le Joueur qui a la main dépose son brouillon par `deposerBrouillonProposition` au fil de la saisie : chaque envoi porte un `numero` croissant, à partir de 1 pour chaque main, et remplace le brouillon retenu (`204`, sans reçu). La vue est alors republiée à sa seule Manette (`brouillon-depose`) : après un rechargement, la capture rend `monBrouillon`, et la Manette reprend la numérotation depuis son `numero`. Un brouillon dont le `numero` ne dépasse pas celui du brouillon retenu est ignoré sans publication, si bien qu’un envoi rejoué en retard n’écrase jamais un plus récent ; c’est l’idempotence du brouillon, sans `Idempotency-Key`. `validerProposition` est dédupliquée par l’`envoiId` du corps, comme le Buzz. `validerProposition` fait juger aussitôt ; à l’échéance comptée par le serveur, le dernier brouillon reçu est jugé de la même façon. Seuls les champs encore demandés sont jugés ; une partie déjà trouvée vaut `NON_DEMANDE`. Le formulaire porte un champ Titre et `champsArtiste` champs Artiste, un par artiste encore à trouver au Buzz : le brouillon et la Proposition les envoient dans `artistes`, interchangeables, jugés ensemble contre les artistes de ce formulaire encore à trouver : les saisies équivalentes (reliées par une forme exacte en commun) forment un groupe, qui trouve au plus un artiste parmi ceux que trouve l’une d’elles, puis l’appariement crédite le plus d’artistes possible, les formes exactes d’abord, quel que soit l’ordre des champs (#327). Le formulaire compte au plus 10 champs Artiste, même pour un Morceau qui a plus d’artistes, chacun pouvant trouver n’importe lequel ; au-delà des champs donnés au Buzz, les champs reçus sont ignorés, au dépôt comme à la validation. Quand plus aucun artiste du formulaire ne reste à trouver, par exemple après un arbitrage pendant la saisie, la partie Artiste n’est plus demandée à ce Joueur : `champsArtiste` vaut 0, `champsDemandes` ne la porte plus, `monBrouillon.artistes` garde un seul champ vide, et elle est jugée `NON_DEMANDE`, sans bloquer. La partie Artiste est juste dès qu’un champ trouve un artiste ; les autres champs vides ou faux ne bloquent pas, et les artistes restants restent à trouver par les autres Joueurs. Un champ est juste s’il est assez proche du titre court Deezer ou du nom de l’artiste : casse, accents, ponctuation, espaces et article de tête ignorés, « & », « et » et « and » équivalents, puis quelques fautes de frappe selon la longueur ; le titre se juge aussi sans ses parenthèses ni ce qui suit un tiret de version, mais la Révélation montre le titre complet (ADR 0009, point 7). Le titre rapporte 60 points, les artistes 40, partagés également entre eux (le reste de la division à l’artiste principal : 20 et 20, 14, 13 et 13), au premier qui trouve chacun, sans point négatif (70 et 30 avant #325). Une partie trouvée apparaît aussitôt dans `partiesTrouvees` ; un champ demandé faux ou vide bloque le Joueur jusqu’au Morceau suivant, l’extrait reprend et le Buzz se rouvre. L’accusé porte le verdict de chaque champ et les points gagnés. Chaque jugement publie une seule vue : `proposition-jugee`, ou `morceau-revele` quand il termine le Morceau. Les refus d’un dépôt ou d’une validation suivent cet ordre : un Morceau qui n’est plus le Morceau affiché reçoit `409 COMMANDE_PERIMEE` (un Morceau révélé reste affiché jusqu’au suivant) ; un Joueur déjà jugé sur ce Morceau, ou dont l’échéance est atteinte même si le serveur ne l’a pas encore jugé, `409 HORS_DELAI` ; un Joueur sans la main `409 ETAT_INCOMPATIBLE`. Un Buzz reçu quand l’extrait a atteint 30 s reçoit `409 BUZZ_NON_AUTORISE`, même avant la Révélation.

**Fin et suite.** La Révélation arrive quand le titre et tous les artistes sont trouvés, quand les 30 s sont écoulées ou quand plus aucun Joueur ne peut buzzer (`morceau-revele`). En Pilotage Automatique ou Libre-service, le Morceau suivant est préparé 8 s après (`morceau-en-preparation`), puis lu (`morceau-ouvert`). En Manuel, un premier `PASSER_ETAPE` sur un Morceau en cours, en préparation compris, le termine et le révèle ; seul un `PASSER_ETAPE` pendant la Révélation passe au suivant, ou termine la Manche après le dernier Morceau. Il nomme toujours l’`etapeId` du Morceau affiché (`409 ETAPE_INACTIVE` sinon), si bien qu’un envoi destiné au Morceau 1 ne révèle jamais le Morceau 2.

**Arbitrage.** En Pilotage Manuel, la Console reçoit `propositions` : chaque Proposition jugée du Morceau, avec son `propositionId`, le texte saisi, le verdict de chaque champ et `arbitre` quand l’Animateur l’a renversé (ADR 0009, point 15). Ce texte ne sort jamais vers la salle ni les Manettes. `arbitrerProposition` fixe le verdict `JUSTE` ou `FAUX` du titre, ou d’un artiste attendu nommé par `artiste` (#327 : « Accorder » un artiste que personne n’a trouvé, à une Proposition qui a au moins un champ Artiste non vide, ou « Refuser » un artiste que ce Joueur a trouvé), du Morceau affiché jusqu’à `PASSER_ETAPE`, Révélation et pause comprises ; elle est dédupliquée par `Idempotency-Key`, comme `piloterManche`. Un champ accordé rapporte ses points au Joueur avec son temps de Buzz d’origine, la partie devient trouvée par lui, et il n’est plus bloqué si aucun de ses champs ne reste faux ; si toutes les parties sont trouvées, la Révélation part (`morceau-revele`). Un champ refusé retire les points et bloque le Joueur ; avant la Révélation, la partie redevient demandée, aux Joueurs qui n’ont pas encore proposé : une Proposition en cours de saisie n’est jugée que sur les parties que demandait son formulaire. Un Joueur débloqué par un arbitrage, déjà jugé sur ce Morceau, ne peut plus buzzer. Sinon `verdict-renverse` est publié, et `blindtest.arbitrage` porte le dernier verdict renversé pour l’annonce de la salle, jusqu’au Morceau suivant. Un champ qui a déjà ce verdict rend `modifie: false`, sans publication. Refus, dans l’ordre : Pilotage Automatique `409 ETAT_INCOMPATIBLE` ; Morceau qui n’est plus affiché `409 COMMANDE_PERIMEE` ; Proposition inconnue sur ce Morceau `404 RESSOURCE_INTROUVABLE` ; champ non demandé, champ vide à accorder, ou partie trouvée depuis par un autre Joueur `409 ETAT_INCOMPATIBLE`.

**Pause.** `METTRE_EN_PAUSE` gèle la lecture et, pendant une saisie, le temps restant du Joueur qui a la main : `main.echeanceLe` devient `null` et `main.tempsRestantMs` porte le reste. `REPRENDRE` relance l’extrait et la saisie d’où ils étaient. Pendant la pause, le Joueur garde la main mais sa saisie est figée (#334) : déposer un brouillon, valider sa Proposition ou `PASSER_ETAPE` reçoit `409 ETAT_INCOMPATIBLE`, et le brouillon retenu avant la pause reste celui qui sera jugé ; et un Buzz `409 BUZZ_NON_AUTORISE`. Un Morceau dont le lien d’extrait ne peut être obtenu est sauté sans points (`morceau-saute`) ; après le dernier Morceau, la Manche se termine. Si le dernier Morceau est sauté, seul `manche-terminee` est publié : la salle n’annonce pas ce saut, le bloc `blindtest` passant aussitôt à `null`.

**Joueurs et points.** Un Joueur arrivé pendant la Manche peut buzzer aussitôt : `eligiblePourMancheActive` vaut `true`. Un Morceau donne au plus une `AttributionDePoints` par Joueur : `points` est la somme de ses parties trouvées, `bonneReponse` vaut `true`, et `tempsMs` est la position de l’extrait à son Buzz gagnant, donc le temps d’extrait écoulé hors pauses de la Manche et hors saisies des autres Joueurs. Trouver le titre et tous les artistes donne une seule attribution de 100 points.

## Karaoké

Le contrat fixe la recherche de Chansons, l’inscription personnelle, la gestion de la File d’attente (#82) puis le cycle du Passage : appel, « Je suis prêt », lecture, calage et fin (#98, voir « Passage : appel, lecture et calage »). Le mécanisme commun (File d’attente, appel, « Je suis prêt », fin du Passage, Vote du public) vit dans `passage` ; la Chanson, ses paroles, la lecture et le calage vivent dans `karaoke` (ADR 0006). Un Passage réunit jusqu’à quatre Interprètes, les invités après leur accord (#66, voir « Passages à plusieurs »). Aucun Point n’est attribué au Karaoké, même en Format Équipe. Les sections suivantes décrivent aussi l’appel en Pilotage Automatique (#120) et le résultat du Vote du public (#116). Le port `LecteurDeChanson` de l’Écran de salle couvre charger, lire, pause, reprise, position, fin, volume et erreur (ADR 0007).

### Rotation et cycle

Le nouvel inscrit rejoint la fin du Tour ouvert s’il n’y a pas chanté, sinon le suivant. Son deuxième Passage vient après le premier de chacun des autres. L’Animateur ou le Joueur délégué place un Passage dans son Tour. Pour le faire passer juste après le courant, il pose une priorité unique, qui compte comme le Tour de l’Interprète. La priorité conserve l’ordre normal sous-jacent ; le retirer ou le remplacer restaure cet ordre. `true` remplace la priorité, `false` retire celle de la cible ou reste sans effet. Seuls les Passages affectés changent de compteur.

La limite, de 1 à 20, porte sur les Passages `EN_ATTENTE` de chaque Interprète. La baisser ne retire rien. Une désinscription suivie d’une réinscription rejoint la fin du Tour admissible. Pas de doublon de Chanson personnel en attente ; deux Joueurs peuvent choisir la même Chanson. Un retardataire présent peut s’inscrire ; sa vue porte `eligiblePourMancheActive: true`, mais ce champ n’est jamais une garde de l’inscription.

Les transitions sont absent → `EN_ATTENTE` → `RETIRE` (retrait ou désinscription), ou `ANNULE` à la fin de la Manche. L’appel fait `EN_ATTENTE` → `APPELE` et sépare le courant de la File d’attente ; la suite du cycle est décrite dans « Passage : appel, lecture et calage ». Un Passage sauté ou annulé garde son Tour. L’appel dure trente secondes. À son échéance, le Passage est sauté en Pilotage Automatique. En Pilotage Manuel, l’échéance reste sans effet. Aucun nombre de Passages n’est fixé. En Pilotage Manuel, l’Animateur termine la Manche. En Pilotage Automatique, après la clôture d’un Passage, la Manche se termine dès qu’aucun Passage n’est actif ni en attente et qu’aucun vote n’est ouvert. Elle attend donc la clôture du vote du dernier Passage chanté, et une inscription pendant ce vote peut déclencher un nouvel appel. Une File vide au démarrage laisse la Manche ouverte et un retrait seul ne la termine jamais. La fin automatique est suspendue pendant une pause, puis les conditions sont réexaminées à la reprise. Les minuteurs gouvernent l’échéance d’appel en Pilotage Automatique, la fin prévue du Passage et la clôture du Vote du public.

Recherche et gestion exigent une Soirée `EN_COURS` et sa Manche Karaoké active `EN_COURS` ou `EN_PAUSE`. Après consultation du reçu, une mutation sur une Manche connue `TERMINEE` donne `ETAT_INCOMPATIBLE` avant toute garde du Passage ; les autres cas inactifs donnent `ETAPE_INACTIVE`. Sans courant actif, le pilotage omet `etapeId` ; `PASSER_ETAPE` donne alors `ETAPE_INACTIVE`, comme le Quiz sans `etapeId`, même si un Passage `TERMINE` ou `SAUTE` reste affiché. Avec un courant actif, `etapeId` est celui de son étape. La Manche passe de `EN_COURS` à `EN_PAUSE` et inversement, puis à `TERMINEE`. Après fin, `karaoke:null`, même si `mancheActive` reste terminée : cette asymétrie avec le Quiz final est assumée.

### Recherche et inscription

`chansonId` est une chaîne opaque stable attribuée par le serveur, sans identifiant ni préfixe de fournisseur public, de 1 à 128 caractères ; le serveur y distingue lui-même une Chanson de LRCLIB d'une Chanson de la Bibliothèque de base ; en chemin comme dans `InscriptionPassage`, une valeur plus longue donne `400 REQUETE_INVALIDE`. Inconnu ou disparu : `404 RESSOURCE_INTROUVABLE`. Le détail de la Chanson est figé à l’inscription. Aucune source audio ni présence d’un fichier local sur l’Écran de salle n’est exigée pour s’inscrire ; seuls comptent les paroles synchronisées et une durée connue.

La saisie brute de recherche est bornée par le schéma à 1..120 points de code. Le serveur applique NFC, regroupe les espaces Unicode, supprime ceux des extrémités, puis applique la limite configurée entre 1 et 120, qui ne peut que réduire la limite. Une recherche vide, sans lettre ou chiffre Unicode ou trop longue donne `REQUETE_INVALIDE`, sans troncature. `rechercheId` est un UUID client renvoyé tel quel, sans reçu ; la Manette ignore une réponse tardive qui ne correspond plus à sa recherche. Aucun résultat donne `200` avec `chansons` et `ordrePertinence` vides.

Le classement habituel normalise par NFKD, retire les diacritiques, passe en minuscules sans locale, remplace œ par oe et æ par ae, puis remplace les caractères autres que lettres/chiffres Unicode par des espaces regroupées, sans bordures. Rang 0 : égalité avec le titre ou l’artiste normalisé ; rang 1 : chaque mot de recherche préfixe un mot du titre et de l’artiste joints ; rang 2 : sinon. Les Chansons de la Bibliothèque de base (`origine` `BIBLIOTHEQUE`, ADR 0011) précèdent celles de LRCLIB. Chaque groupe est trié par rang, titre normalisé, artiste normalisé, puis `chansonId`, par points de code. Dédupliquer par `chansonId` ; garder les interprétations distinctes et les Chansons non inscriptibles ; exclure seulement les entrées malformées. Cache, pagination, historique et correction de faute sont différés.

**Bibliothèque de base (ADR 0011).** La recherche consulte d’abord le catalogue livré avec l’application (`/bibliotheque/catalogue.json`), puis LRCLIB. Une Chanson y correspond quand chaque mot de la recherche préfixe un mot de son titre et de son artiste joints. `ResumeChanson.origine` vaut `BIBLIOTHEQUE` pour une Chanson du catalogue, `LRCLIB` sinon. `ResumeChanson.bibliotheque` donne alors l'URL de son fichier, sa taille, le nom et le lien de sa licence et sa source ; il vaut `null` pour LRCLIB, et aussi pour une Chanson du catalogue dont l'entrée a disparu depuis son inscription. Si LRCLIB est indisponible pendant une recherche, la réponse 200 ne contient que les Chansons du catalogue, et `503 SOURCE_PAROLES_INDISPONIBLE` n'arrive que si le catalogue n'a rien. La fiche et l'inscription d'une Chanson du catalogue n'appellent jamais LRCLIB : ses paroles synchronisées et sa durée viennent du catalogue. L'Écran de salle lecteur déclare le fichier de la bibliothèque comme un `FICHIER_LOCAL`, par le dernier segment de son URL et sa taille, quand il ne peut pas préparer un fichier unique du Lieu pour la Chanson. Si une entrée a été retirée du catalogue, le Passage se joue en paroles seules avec les paroles d'inscription. Pour une Chanson de la bibliothèque déclarée avec un fichier, `origineParoles` vaut `VERSION_ADAPTEE` si le nom et la taille déclarés correspondent au fichier du catalogue, et `REPLI_INSCRIPTION` dans les autres cas. Le Passage utilise dans les deux cas les paroles d'inscription, calées sur le fichier du catalogue.

L’inscription suit accès, reçu et état, consulte la source hors verrou, puis revalide sous verrou. Ordre des gardes : instrumentale (`SANS_VOIX`), paroles non synchronisées (absentes et inconnues incluses), durée inconnue, doublon personnel en attente, puis quota `EN_ATTENTE`. La fiche Joueur expose le premier motif dans cet ordre, ou `null` si l’inscription est possible. Pour l’Animateur, elle donne toujours `false/ANIMATEUR`. La fiche est indicative : le serveur revalide à l’inscription. Un contenu inutilisable donne `422 CHANSON_INDISPONIBLE`, avec un `detail` motivé. Un 404 externe de fiche ou d’inscription donne `RESSOURCE_INTROUVABLE` ; les autres échecs externes (délai, taille, protocole, HTTP) donnent `503 SOURCE_PAROLES_INDISPONIBLE`.

### Passages à plusieurs (#66)

Spécification : #135. Un Passage réunit d’un à quatre Interprètes. Sur la fiche de Chanson, l’inscripteur invite jusqu’à trois autres Joueurs présents, distincts et différents de lui (`invitesIds`, facultatif) ; il n’invite personne après coup. Le Passage entre dans la File d’attente avec son seul inscripteur, et la limite de Passages en attente ne vise que lui à l’inscription. Chaque invité reçoit une Invitation `EN_ATTENTE`. Des Joueurs d’Équipes différentes peuvent chanter ensemble.

L’invité n’est jamais Interprète sans son accord. Il répond par `repondreInvitation`, avec `envoiId` et le compteur de la cible comme les autres mutations Joueur, pendant la pause comme hors pause. `ACCEPTER` l’ajoute aux Interprètes, dans l’ordre d’acceptation, sous réserve de son doublon personnel et de sa propre limite ; sinon `409 PASSAGE_DEJA_INSCRIT` ou `409 LIMITE_ATTEINTE`, sans mutation, et l’Invitation reste `EN_ATTENTE`. `REFUSER` la clôt (`REFUSEE`) sans changer le compteur. À l’appel du Passage, à son retrait et à la fin de la Manche, les Invitations restées en suspens expirent sans erreur (`EXPIREE`) : un invité sans réponse ne fait pas partie du Passage.

Rotation : un Passage à plusieurs compte pour chacun de ses Interprètes dans la limite et dans les Tours consommés, et son Tour est le plus tardif de ceux de ses Interprètes. Si le Tour du Passage précède le premier Tour que l’invité peut réserver après ses attentes, le Passage rejoint la File derrière les attentes de ses Interprètes. Les Tours sont recalculés dès l’acceptation. Le `numeroModification` du Passage accepté augmente une fois, et celui d’une autre attente augmente si son Tour change. Le Passage prioritaire compte pour le Tour de chacun de ses Interprètes.

Désinscription (#139) : un Interprète invité qui se désinscrit quitte le Passage, qui reste dans la File, reprend le Tour le plus tardif de ceux qui restent et peut avancer ; son Invitation passe à `REFUSEE`. L’inscripteur qui se désinscrit retire tout le Passage, et les Invitations ouvertes expirent. N’importe quel Interprète du Passage appelé peut confirmer « Je suis prêt ». La première confirmation le démarre et les suivantes reçoivent `409 COMMANDE_PERIMEE`. Le Vote du public est refusé à chacun (`VOTE_INTERDIT`, #115).

Le serveur déclenche le traitement du Départ (#205) après avoir validé l’Exclusion (#11). La sortie demandée depuis la Manette utilisera ensuite le même traitement. Sous le verrou de Soirée, le serveur retire le Joueur de ses Passages en attente. Si le Joueur était inscripteur, le premier Interprète accepté prend sa place ou, à défaut, le Passage est retiré. Les Invitations en suspens que le Joueur a reçues ou émises expirent, même si le Passage continue. Son Invitation déjà acceptée passe à `REFUSEE`. Le nouvel inscripteur suit dans `invitationsEmises` les Invitations du Passage, sauf la sienne. Une déconnexion de Manette laisse le Joueur parmi les Interprètes. Le Départ laisse en place les Passages appelés ou en cours. Seule une modification de la File entraîne un nouvel enregistrement de la Manche et la publication de `file-attente-modifiee` sur les trois destinations, sans route ni reçu supplémentaires.

Au Karaoké, quand le Passage reste dans la File, l’accord d’Enregistrement de l’Interprète qui part est effacé et les autres accords sont conservés.

Visibilité : la Manette de l’invité porte ses Invitations en suspens (`invitationsRecues`, avec la Chanson et l’inscripteur) ; celle de l’inscripteur porte l’état de ses Invitations (`invitationsEmises`) avec le numéro du Passage ; la Console porte les Invitations en suspens (`invitationsEnAttente`). L’inscripteur voit « sans réponse » pour les Invitations expirées, y compris quand le Passage a quitté la File. La salle et les autres Manettes ne voient que les Interprètes acceptés, jamais une Invitation. Chaque réponse publie `file-attente-modifiee` sur les trois destinations, comme toute mutation de la File : une capture de même Révision rend ainsi la même vue partout. Les tickets de la File et de la salle affichent les pseudos de tous les Interprètes, tronqués sans déborder d’un ticket à 390 px de large ; le nom complet reste dans `aria-label`.

### Commandes, compteurs et reçus

Le Bearer Joueur, la session Animateur ou la clé de l’Écran de salle établissent l’identité et la portée. Une Soirée ou un Lieu hors portée donne 404. L’Écran de salle lit la capture salle et commande son lecteur (« Passage : appel, lecture et calage »). Les commandes n’acceptent ni acteur, ni pseudo, URL, paroles, date client ou Révision. L’Animateur envoie sa session et `X-CSRF-TOKEN` pour les mutations. Le Joueur transmet l’UUID dans le champ JSON `envoiId` pour l’inscription, la désinscription, la réponse à une Invitation, la confirmation de présence et le vote. Les commandes de pilotage, y compris celles qui sont déléguées, de lecture, d’Enregistrement, de suggestion et de favori transmettent l’UUID dans l’en-tête `Idempotency-Key`. Les réponses de succès sont en `application/json` et les refus `Probleme` en `application/problem+json`. Toutes portent `Cache-Control: no-store`, sans en-tête `Location`.

Pour les nouvelles mutations, la clé est acteur(type/id) + route concrète + `envoiId` ; l’empreinte est méthode + JSON canonique. Après validation du schéma et de l’accès, consulter le reçu avant le métier : même contenu, statut et corps initiaux, même après retrait ou fin ; contenu différent, `ENVOI_REUTILISE`. Succès et refus définitifs sont conservés jusqu’à expiration de l’accès, au minimum jusqu’à la fin de la Soirée ; expiration inconnue : conserver. **Accès refusé, 503 et 409 `ETAPE_INACTIVE` sont sans reçu**, car cette dernière est transitoire : la Manche peut redevenir active. Réessayer avec la même clé et le même contenu. Un reçu retrouvé reste distinct de la vue courante.

`numeroModification` est un compteur persistant par Passage, initialement 0. Il augmente sur état, Tour, Interprètes, placement explicite ou priorité ; jamais sur refus d’une Invitation ; jamais sur position calculée, estimation, pseudo ou inscription étrangère. Pour le Passage courant, il change à l’appel, à la confirmation et à la clôture, jamais à la pause, à la lecture ou au calage. La reprise ne le change que si elle clôt le Passage. En Pilotage Manuel, l’échéance de l’appel ne le change pas. En Pilotage Automatique, elle clôt le Passage `SAUTE`, à l’échéance ou à la reprise, et c’est cette clôture qui change le compteur. La garde est propre à chaque objet. Cible/ancre connue sortie de l’attente ou compteur différent : `COMMANDE_PERIMEE` ; inconnue ou hors portée : 404. Une cible retirée, désinscrite ou appelée donne `COMMANDE_PERIMEE` quel que soit son compteur. Le geste déjà satisfait (accepté sans incrément ni événement) concerne seulement la priorité ou le placement d’une cible encore en attente.

Pour le placement, `avant:null` signifie fin du Tour ; ancre égale à la cible : `DONNEES_INVALIDES` ; changement de Tour ou cible/ancre prioritaire : `ROTATION_PROTEGEE` ; ancre sortie du Tour depuis l’affichage : `COMMANDE_PERIMEE`. La limite se règle par valeur, sans compteur attendu ; concurrence dans l’ordre serveur, dernière valeur retenue, valeur courante sans effet. `KaraokeCommun` expose la limite courante ; `Manche.reglages` conserve la limite initiale résolue immuable.

Une transaction unique enregistre la mutation. Après validation de cette transaction et toujours sous le verrou de Soirée, le serveur publie les vues complètes. Le déroulement rend l’accusé, les destinations et le `typeEvenement` commun ; chaque destination possède sa Révision. Refus, rejeu, geste sans effet et rollback ne publient rien. Base ou transaction indisponible : `503 SERVICE_INDISPONIBLE`. Toute autre exception produit un 500 hors contrat, journalisé, sans `ContratApi`.

### Suggestions et favoris de Chansons

La Manette peut envoyer un titre et un artiste pendant le Karaoké, même en pause ou lorsque son quota de Passages est atteint. La Console voit les groupes de la Soirée, classés par nombre de Joueurs décroissant. Chaque Joueur compte une fois par groupe. La première graphie est affichée après nettoyage.

Le titre et l’artiste doivent chacun compter de 1 à 120 points de code à la saisie et après nettoyage (NFC, blancs Unicode regroupés, extrémités supprimées). Une longueur hors limites, un caractère de contrôle ou de format (`Cf`) encore présent après nettoyage ou une clé vide entraîne un `400 REQUETE_INVALIDE`. Pour regrouper les suggestions, le serveur applique NFKC, passe en minuscules et retire les diacritiques combinants U+0300 à U+036F après décomposition NFD. Il ramène les apostrophes et guillemets typographiques à leur forme ASCII, supprime la ponctuation Unicode et regroupe les blancs. Il compare le titre et l’artiste séparément.

Un Joueur participe à 5 groupes ouverts au plus, et la Soirée en compte 50 au plus. Au-delà, la commande rend `409 LIMITE_ATTEINTE`, sans mutation ni publication. Le retrait utilise le compteur affiché pour protéger une demande arrivée depuis.

Les Chansons favorites du Lieu remontent en tête de `chansons` sur la Console et la Manette de toutes ses Soirées. À l’intérieur de chaque groupe, le classement habituel s’applique. `ordrePertinence` contient les identifiants des mêmes Chansons dans l’ordre du classement habituel, indépendamment des favoris. La Console reçoit les identifiants des favoris et peut en ajouter ou en retirer. Elle utilise `ordrePertinence` pour retrier les résultats affichés à chaque changement de favoris. Dans une Soirée sans Lieu, les favoris restent propres à cette Soirée.

Les trois commandes rendent un reçu JSON après validation de la transaction. Après un changement effectif, `suggestions-chansons-modifiees` est diffusé à la Console de la Soirée où il a eu lieu. `favoris-chansons-modifies` est également diffusé aux Consoles des autres Soirées en cours du même Lieu qui ont une Manche de Karaoké active. Une suggestion et les identifiants de ses auteurs restent hors des vues de la salle et des Manettes.

### Routes et codes de refus

`M` désigne `/api/soirees/{soireeId}/manches/{mancheId}`. UUID de chemin requis. A = Animateur du Lieu, J = Joueur présent de la Soirée, Dél. = Joueur délégué avec le pouvoir `FILE_ATTENTE`. Les codes de chaque groupe ci-dessous font partie de chaque ligne qui le cite ; OpenAPI conserve les réponses partagées `Erreur4xx` et `Erreur503`. Chaque opération OpenAPI nomme ses propres codes et renvoie à ce tableau pour leurs conditions.

| Groupe | Statut, code et condition |
|---|---|
| N | 400 `REQUETE_INVALIDE` (saisie/schéma, dont `chansonId` de plus de 128 caractères et limite hors 1..20), 401 `AUTHENTIFICATION_REQUISE` (identité), 403 `ACCES_REFUSE` (rôle), 404 `RESSOURCE_INTROUVABLE` (inconnu/hors portée, attente d’autrui, Chanson disparue) |
| V | 409 `ETAPE_INACTIVE` : hors portée active, sauf Manche terminée pour une mutation |
| X | 409 `ETAT_INCOMPATIBLE` : Manche connue terminée, après reçu et avant garde du Passage |
| D | 409 `ENVOI_REUTILISE` : même clé avec empreinte différente |
| T | 503 `SERVICE_INDISPONIBLE` : base ou transaction |
| S | 503 `SOURCE_PAROLES_INDISPONIBLE` : délai, taille, protocole ou HTTP externe en échec, sauf 404 de fiche/inscription ; jamais pour une Chanson de la Bibliothèque de base, ni pour une recherche dont le catalogue a des résultats |
| P | 409 `COMMANDE_PERIMEE` : compteur différent, cible/ancre sortie de l’attente, ancre sortie du Tour affiché |
| C | 403 `CSRF_INVALIDE` : contrôle CSRF invalide en session mutante |

| Méthode et route | operationId | Acteur et entrée | Succès | Refus |
|---|---|---|---|---|
| POST `/api/soirees/{soireeId}/manches` | `ajouterManche` | A ou J en Libre-service, `AjoutManche` accepte KARAOKE | 201 `Manche` | Limite hors 1..20 : 400 `REQUETE_INVALIDE`. Voir « Pilotage Libre-service » pour l’ajout depuis la Manette. |
| GET `M/chansons` | `rechercherChansons` | A/J, query `recherche` et `rechercheId` requis | 200 `ResultatsChansons` | N,V,T,S ; aucun 422 |
| GET `M/chansons/{chansonId}` | `consulterChanson` | A/J, `chansonId` opaque de 1 à 128 caractères, sans corps | 200 `FicheChanson` | N,V,T,S ; aucun 422 |
| POST `M/passages` | `inscrirePassage` | J, `InscriptionPassage`, `invitesIds` facultatif | 201 `AccusePassage` | N,V,X,D,T,S ; 409 `PASSAGE_DEJA_INSCRIT`/`LIMITE_ATTEINTE` ; 422 `CHANSON_INDISPONIBLE`, `DONNEES_INVALIDES` (auto-invitation) |
| POST `M/passages/{passageId}/desinscription` | `desinscrirePassage` | J Interprète ou invité, `DesinscriptionPassage` | 200 `AccusePassage` | N,V,X,D,T,P ; pour un invité en dehors des Interprètes, rejeu du reçu existant ou `409 COMMANDE_PERIMEE` |
| POST `M/passages/{passageId}/invitation` | `repondreInvitation` | J invité, `ReponseInvitation` | 200 `AccusePassage` | N,V,X,D,T,P ; 404 sans Invitation ; 409 `COMMANDE_PERIMEE` (Invitation close), `PASSAGE_DEJA_INSCRIT`/`LIMITE_ATTEINTE` (acceptation) |
| POST `M/passages/{passageId}/retrait` | `retirerPassage` | A, `RetraitPassage` | 200 `AccusePassage` | N,V,X,D,T,P,C |
| PUT `M/passages/{passageId}/placement` | `deplacerPassage` | A ou Dél., `PlacementPassage` | 200 `AccusePassage` | N,V,X,D,T,P,C ; 409 `ROTATION_PROTEGEE` ; 422 `DONNEES_INVALIDES` |
| PUT `M/file-attente/priorite` | `definirPrioritePassage` | A ou Dél., `PrioritePassage` | 200 `AccuseFileAttente` | N,V,X,D,T,P,C |
| PUT `M/file-attente/limite` | `reglerLimitePassages` | A, `LimitePassages` (1 à 20) | 200 `AccuseFileAttente` | N,V,X,D,T,C ; aucune garde P |

Les paramètres de chemin et de requête sont des schémas en ligne dans OpenAPI pour être compilés seuls par le vérificateur ; `RechercheChanson` sert aussi dans `ResultatsChansons`. Les autres opérations Soirée/Quiz gardent leur contrat du socle #78, exercé sans extension, sauf `preparerQuestions` : sur une Manche de Karaoké, `409 ETAT_INCOMPATIBLE`.

### Projections et interfaces

Les nombres de la tranche sont des entiers sûrs JavaScript, de 0 à 9007199254740991 (dès 1 pour Tours, numéros, positions et durées de Chanson). La limite de Passages en attente va de 1 à 20, à la création comme au réglage. Les dates sont UTC. Les objets sont fermés ; les extensions par `allOf` utilisent `unevaluatedProperties:false`, et `KaraokeCommun` reste ouvert pour les composer. Les tableaux vides sont permis, sauf les Interprètes (1 à 4). Les schémas ne calculent pas la rotation.

Les compteurs excluent le courant, les positions couvrent 1..N, et `nombreAutresPassages = nombreEnAttente - prochainsPassages.length`. `numero` est immuable, commence à 1, continue entre les Manches de la Soirée et n’est jamais réutilisé. La teinte se calcule dans l’interface par `numero mod 4` : orange (0), eau (1), bleu (2), rose (3) ; aucune teinte dans le JSON. `courant` est le courant affiché : le courant actif (`APPELE`, `EN_COURS` ou `EN_PAUSE`), sinon le dernier Passage `TERMINE` ou `SAUTE` jusqu’au prochain appel, sinon `null`. L’état `VOTE` est retiré ; le Vote du public (#23) le décrira.

La salle montre le courant séparé et jusqu’à trois prochains Passages, plus le nombre des autres. La Console reçoit toute la File d’attente et peut gérer/rechercher/régler la limite même en pause ou file vide. La Manette reçoit les trois prochains et tous ses Passages en attente. `peutRechercher` reste vrai pour A/J autorisé, même en pause ou quota atteint ; `peutInscrire` est vrai pour un Joueur présent sous quota, avec motif nul, sinon faux avec `LIMITE_ATTEINTE`.

L’attente vaut `max(0, prochainAppelPrevuLe - maintenant)` (0 sans courant actif), plus les durées et 30 secondes pour chaque attente précédente ; `maintenant` est l’instant de la mutation projetée. Pendant l’appel, `prochainAppelPrevuLe` vaut l’échéance plus la durée d’inscription du courant ; pendant le Passage, sa fin prévue. En pause : `SUSPENDUE/null`. Prévision du courant actif manquante (délai d’appel épuisé) : `INCONNUE/null`. `ESTIMEE` porte une durée non nulle ; les autres états portent null. Afficher « environ » ; aucun événement par seconde.

Les canaux existants salle, Console et Joueur portent respectivement `BlocKaraokeSalle`, `BlocKaraokeConsole`, `BlocKaraokeManette` dans la vue complète. Les causes de la File d’attente sont `file-attente-modifiee` (inscription, désinscription, réponse à une Invitation, départ d’un Interprète en attente une fois l’Exclusion branchée par #11, retrait, placement, priorité) et `limite-passages-modifiee` (changement utile de limite), sur les trois destinations, dont toutes les Manettes de la Soirée ; l’appel, qui retire le Passage de la File, publie `passage-appele`. Les causes du Passage sont décrites dans « Passage : appel, lecture et calage » ; pause, reprise et fin de Manche gardent les causes existantes. Recherche sans publication ; les paroles ne vont qu’à la salle et le fichier local qu’à la Console ; aucun secret dans les blocs ; aucun nouveau canal ou `SEND` métier. Révisions et reconnexion suivent l’ADR 0004.

La Manette propose recherche, fiche, inscription/retrait personnels et tickets ; vide, panne et envoi incertain restent distincts. Le succès apparaît après réponse (`.ticket`, `.envoi--en-cours|accepte|refuse`, `.coupure` dans DESIGN.md). La Console propose catalogue, file complète, courant séparé, retrait/placement/priorité/limite (`.rouleau`, boutons) et affiche le `detail`. La salle n’envoie aucune action de jeu (`.ticket`, `.talon`) : prochain Interprète ou invitation si vide, coquille seule après fin ; seul son lecteur envoie ses commandes, dont l’interface relève de la tranche 4 de #22. Les textes sont indicatifs et tutoient sur la Manette et la salle.

### Passage : appel, lecture et calage

L’Écran de salle cherche d’abord un fichier local unique parmi ceux du Lieu (ADR 0007). S’il ne peut pas le préparer, il essaie le fichier de la Bibliothèque de base (ADR 0011). Le Passage se joue en paroles seules si aucun fichier n’est prêt. Le serveur ne reçoit aucun son, seulement le nom, la taille et la durée du fichier. La Manette confirme, la Console pilote et cale, l’Écran de salle lit. En Pilotage Manuel, l’Animateur ou un Joueur délégué avec `FILE_ATTENTE` appelle le Passage suivant. En Pilotage Automatique, le serveur l’appelle. L’appel dure trente secondes. Un Passage sauté ou annulé garde son Tour. L’Animateur n’a ni volume, ni démarrage forcé, ni déplacement dans le son ; une capture ne relance ni musique ni animation.

L’identité vient du résolveur d’acteur (`jetonJoueur`, `cleEcran`, `sessionAnimateur` avec `X-CSRF-TOKEN`), jamais d’un corps. L’Animateur, l’Écran et le Joueur qui exerce une Délégation envoient l’en-tête `Idempotency-Key`. Le Joueur qui confirme sa présence met son `envoiId` dans le corps. Les reçus de « Commandes, compteurs et reçus » s’appliquent : un refus métier, « Manche en pause » et `409 LECTEUR_NON_DESIGNE` compris, est conservé comme reçu.

**Courant.** Le courant actif est un courant non nul `APPELE`, `EN_COURS` ou `EN_PAUSE`. Le courant affiché, valeur de `courant`, est le courant actif, sinon le dernier Passage `TERMINE` ou `SAUTE` jusqu’au prochain appel, sinon `null`. Le serveur crée l’`etapeId` à l’appel ; `piloterManche` exige l’`etapeId` du courant actif s’il existe, sinon l’omet. `calculeLe` est l’instant où le serveur a projeté la vue lors de la mutation : une capture de même Révision rend la même vue, sans événement par seconde.

| Départ | Déclencheur | Arrivée et cause |
|---|---|---|
| `EN_ATTENTE`, position 1 | `appelerPassage` en Manuel ou appel automatique | `APPELE`, `passage-appele` |
| `APPELE` | `confirmerPresencePassage` | `EN_COURS`, `passage-demarre` |
| `APPELE`, `EN_COURS`, `EN_PAUSE` | `PASSER_ETAPE` | `SAUTE`, `passage-saute` |
| `EN_COURS`, `EN_PAUSE` (fin locale seulement) | fin prévue ou fin locale | `TERMINE`, `passage-termine` |
| `APPELE`, `EN_COURS`, `EN_PAUSE` | `TERMINER` | `ANNULE`, `manche-terminee` |
| Lecture `PREPAREE` | confirmation | `DEMARREE` |
| Lecture `DEMARREE`, fichier local | erreur | `EN_ERREUR`, Manche `EN_PAUSE` |
| Lecture `EN_ERREUR` | reprise en paroles seules | `DEMARREE`, `PAROLES_SEULES`, Manche `EN_COURS` |

Pour `PASSER_ETAPE`, la fin prévue et la fin locale, les causes du tableau s’appliquent par défaut. En Pilotage Automatique, `manche-terminee` puis `passage-appele` sont prioritaires. Après une fin locale ou `PASSER_ETAPE` en pause, la Manche reste en pause. `TERMINER`, de `piloterManche` comme de `piloterSoiree`, annule le courant actif (`ANNULE`, Tour conservé, lecture arrêtée) et le bloc devient `null`. `numeroModification` du Passage change à l’appel, à la confirmation et à la clôture seulement.

**Appel.** L’appel vise le Passage en position 1 ; un seul événement `passage-appele` publie l’appel et la File d’attente recalculée. La pause fige le délai d’appel restant (`echeanceAppelLe` nulle, `delaiAppelRestantMs` figé), la reprise le restitue avec une nouvelle échéance. En Pilotage Automatique, le serveur refuse par `409 HORS_DELAI` toute confirmation reçue à l’échéance ou après si le Passage est encore appelé. En Pilotage Manuel, la confirmation reste acceptée après l’échéance, qui ne publie rien.

**Pilotage Automatique.** En Manche `EN_COURS` et sans courant actif, le serveur prend le premier Passage de l’ordre effectif de la File d’attente, priorité comprise, et crée son étape uniquement s’il l’appelle. Il vérifie ces conditions après chaque commande acceptée et après chaque minuteur de Passage ou de Vote du public. La première inscription, une fin de lecture ou une fin prévue, un saut à l’échéance de l’appel, `PASSER_ETAPE`, une clôture de vote ou la reprise peuvent ainsi déclencher l’appel. Une mutation qui appelle le suivant publie uniquement `passage-appele` à la salle, à la Console et à toutes les Manettes. Le courant devient `APPELE` dans cette même vue et remplace, le cas échéant, le Passage précédent clos. Le statut et l’accusé HTTP gardent le résultat de la commande initiale (par exemple `201`, `EN_ATTENTE` et compteur 0 pour l’inscription). Un refus conserve la File et le courant.

À l’échéance de l’appel en Pilotage Automatique, le Passage passe `SAUTE`, garde son Tour et n’ouvre aucun Vote du public. Si la File d’attente est vide, un vote encore ouvert donne `passage-saute` avec le Passage clos. Dès que la File est vide et qu’aucun vote n’est ouvert, le saut termine la Manche et publie `manche-terminee`. Au redémarrage, le serveur réarme le minuteur avec le délai restant. Si l’échéance est déjà dépassée, le saut a lieu au premier rappel. Une Manche restaurée en pause attend la reprise pour réarmer son minuteur. Si la pause a commencé à l’échéance ou après, la reprise saute elle-même le Passage, sans vue d’un appel à 0 ms : elle publie `passage-appele` si un suivant est appelé, `manche-terminee` si la File est vide sans vote ouvert, sinon `manche-reprise` avec le Passage `SAUTE`.

Le démarrage laisse la File vide. En pause, une fin de lecture ou `PASSER_ETAPE` peut clore le courant, puis la reprise appelle le premier Passage en attente. Après une erreur de lecture, la reprise en paroles seules poursuit le courant. Si la File est vide à la clôture, une inscription pendant le vote appelle aussitôt son Passage. La restauration réarme les minuteurs de fin prévue et de vote sans appeler de Passage, et sans terminer la Manche. Une Manche en Pilotage Automatique enregistrée avant cette règle, avec son dernier Passage clos, sans vote ouvert et File vide, reste donc ouverte au redémarrage. Elle se termine à la prochaine commande de déroulement acceptée hors pause qui laisse la File vide, comme un réglage de la limite, ou par `TERMINER`. Les suggestions appartiennent à la Soirée et les favoris au Lieu. Une inscription appelle son Passage et la Manche continue. Les estimations d’attente supposent déjà l’enchaînement des Passages.

**Lecteur et lecture.** Le serveur désigne un seul lecteur par Manche, identifié par un `lecteurId` engendré par sa fenêtre. L’Écran demande la désignation selon le dossier sélectionné à sa mise en route et l’état de son lecteur. Avec la seule Bibliothèque de base, une fois le son autorisé, il peut prendre le relais entre deux Passages ou après la disparition du lecteur. La fenêtre garde son dossier pour la Manche Karaoké suivante. `PUT /lecteur` exige une Manche Karaoké active. Pendant l’appel, le lecteur déclare la lecture préparée ; une déclaration répétée par le même lecteur remplace la précédente, avec un nouveau `lectureId`. Une désignation pendant l’appel efface la lecture préparée par un autre lecteur, jamais celle d’un Passage démarré, dont les signaux restent réservés à son lecteur. « Je suis prêt » démarre aussitôt la chronologie (`demarreLe`) : une lecture préparée est figée, sinon le Passage démarre en paroles seules, motif `ECRAN_NON_PRET`, `lecteurId` nul. Une déclaration arrivée après la confirmation est périmée et ne lance jamais le fichier. `lecture` est non nulle de la première déclaration acceptée, ou de la confirmation, jusqu’à la clôture, sauf retrait par une désignation.

**Paroles et fin.** Pour une Chanson de LRCLIB déclarée avec un fichier, `origineParoles` vaut `VERSION_ADAPTEE` pour la version de paroles dont la durée est la plus proche du fichier, et `REPLI_INSCRIPTION` quand ce choix échoue (durée du fichier inconnue, version disparue ou source indisponible). Pour une Chanson de la Bibliothèque de base, ce choix dépend du nom et de la taille du fichier comme décrit ci-dessus. `INSCRIPTION` correspond à un Passage qui part directement en paroles seules, avec les paroles figées à l’inscription. La durée de référence est fixée au départ : en fichier local, `fichier.dureeMs` si elle est positive ; sinon, et en paroles seules, `ParolesDuPassage.dureeMs`. `chanson.dureeMs` reste la durée d’inscription. La fin prévue vaut `demarreLe + durée de référence + tempsPauseMs` ; la vraie fin du fichier peut la devancer. Quand fin locale et fin prévue se croisent, une seule clôture a lieu et le signal perdant reçoit `COMMANDE_PERIMEE`.

**Erreur.** Après « Je suis prêt », un départ refusé ou une erreur du fichier met la Manche en pause et la lecture `EN_ERREUR`. `REPRENDRE` est alors refusé ; l’Animateur choisit `reprendreEnParolesSeules`, qui garde `lectureId`, `lecteurId`, paroles, `origineParoles` et décalage et pose le motif `ERREUR_LECTURE`, sans fichier ni demande de position, ou `PASSER_ETAPE`. Seules les opérations dont les refus citent « Manche en pause » la refusent.

**Calage.** La ligne active est la dernière ligne `i` telle que `position >= lignes[i].positionMs + decalageMs`, où `position` est la position du lecteur local ou `positionChronologiqueMs`. Avec une première ligne non blanche à 12 000 ms et « ça commence » mesuré à 13 500 ms, `decalageMs` vaut +1 500 : les paroles sont retardées de 1,5 seconde. `RETARDER` ajoute 100 ms, `AVANCER` en retire 100. « ça commence » remplace le décalage précédent : en fichier local, le serveur publie une demande identifiée dans la vue salle, le lecteur relève sa position à réception et la renvoie, puis le serveur calcule et publie ; en paroles seules, le serveur prend `positionChronologiqueMs` à réception. Une nouvelle demande remplace celle en attente ; la clôture l’efface ; une demande sans réponse reste en attente jusqu’à un nouveau geste. Une correction ne supprime pas une demande en attente : le relevé qui arrive ensuite recalcule le décalage depuis la première ligne et remplace la correction. `numeroModificationCalage` vaut 0 à la création de la lecture et ne change que si `decalageMs` change. En fichier local, le geste et les corrections sont mémorisés pour toutes les Soirées sous une clé interne (`chansonId` d’inscription, version de paroles retenue, nom et taille du fichier), absente de toute vue ; le décalage mémorisé devient le `decalageMs` initial de la lecture suivante de même clé. En paroles seules, rien n’est mémorisé.

**Capacités.** Dans la Console, `lecteurDesigne` est vrai exactement quand `lecteurDesigneId` de la salle est non nul ; `peutAppeler` exactement en Pilotage Manuel, si la Manche est `EN_COURS`, sans courant actif et avec au moins un Passage en attente ; `peutPasser` avec un courant actif, pause comprise ; `peutReprendre` si la Manche est `EN_PAUSE` et la lecture n’est pas `EN_ERREUR` ; `peutCaler` si le Passage est `EN_COURS`, la Manche `EN_COURS` et la lecture `DEMARREE` ; `peutReprendreEnParolesSeules` si la lecture est `EN_ERREUR`. Dans la Manette, `peutConfirmerPresence` exige un courant `APPELE` dont le Joueur est Interprète, Manche `EN_COURS`. La salle porte `lecteurDesigneId`, `lecture` (non nulle dès qu’une lecture est déclarée, appel compris) et `paroles` (non nulles seulement pour un courant actif `EN_COURS` ou `EN_PAUSE`) ; la Console porte `lecture` et `fichierLocal`, seul endroit où figure le nom du fichier ; la Manette ne porte ni lecture ni paroles, pour la légèreté de sa vue et non pour le secret, puisque la vue salle est lisible par un Joueur.

`P` désigne `M/passages/{passageId}`. Toutes ces routes exigent la Manche Karaoké active en Soirée `EN_COURS` et partagent : 400 `REQUETE_INVALIDE`, 401 `AUTHENTIFICATION_REQUISE`, 403 `ACCES_REFUSE`, 403 `CSRF_INVALIDE` (Animateur), 404 `RESSOURCE_INTROUVABLE` (Manche ou Passage inconnus, hors portée), 409 `ENVOI_REUTILISE`, 409 `ETAPE_INACTIVE` (sans reçu), 409 `ETAT_INCOMPATIBLE` (Manche terminée), 503 `SERVICE_INDISPONIBLE` (sans reçu). L’ordre est : accès, état de la Manche (pause comprise), puis gardes d’objet. Pour `appelerPassage`, les refus pour Manche ou Passage inconnus précèdent l’état de la Manche, et le refus du Pilotage Automatique vient après l’état de la Manche (pause comprise), avant les gardes d’objet. Un Passage clos, une étape, un compteur, un `lectureId` ou un `demandeId` qui ne sont plus les actuels donnent `409 COMMANDE_PERIMEE`, jamais `404`. Un succès rend `200 application/json` et `Cache-Control: no-store`, sans `Location`.

| Méthode et route | operationId | Acteur et entrée | Succès | Codes propres, dans l’ordre |
|---|---|---|---|---|
| POST `P/appel` | `appelerPassage` | A ou Dél., `AppelPassage` | `AccuseCyclePassage` | `ETAT_INCOMPATIBLE` : Manche en pause, puis Pilotage Automatique (« En Pilotage Automatique, le Passage suivant est appelé seul. »), puis courant actif ; `COMMANDE_PERIMEE` : compteur, Passage sorti de l’attente ou plus en position 1 |
| POST `P/presence` | `confirmerPresencePassage` | J Interprète, `ConfirmationPresencePassage` | `AccuseCyclePassage` | 404 : Joueur non Interprète, avant tout reçu ; `ETAT_INCOMPATIBLE` : Manche en pause ; `COMMANDE_PERIMEE` : compteur, étape ou état autre que `APPELE` ; `HORS_DELAI` : en Pilotage Automatique, confirmation reçue à l’échéance ou après |
| PUT `M/lecteur` | `designerLecteurChanson` | Écran, `DesignationLecteur` | `AccuseLectureChanson` | Aucun ; le lecteur déjà désigné réussit sans effet |
| POST `P/lecture` | `declarerLectureChanson` | Écran lecteur, `DeclarationLectureChanson` | `AccuseLectureChanson`, nouveau `lectureId` | `COMMANDE_PERIMEE` : Passage non `APPELE`, compteur ou étape ; `LECTEUR_NON_DESIGNE` : autre `lecteurId` que le désigné ; jamais `SOURCE_PAROLES_INDISPONIBLE` |
| POST `P/fin-lecture` | `signalerFinLectureChanson` | Écran lecteur de la lecture, `SignalFinLectureChanson` | `AccuseLectureChanson` | `COMMANDE_PERIMEE`, puis `LECTEUR_NON_DESIGNE` (autre `lecteurId` que celui de la lecture), puis `ETAT_INCOMPATIBLE` : lecture `PREPAREE`, en paroles seules ou `EN_ERREUR` |
| POST `P/erreur-lecture` | `signalerErreurLectureChanson` | Écran lecteur de la lecture, `SignalErreurLectureChanson` | `AccuseLectureChanson` ; sans effet si déjà `EN_ERREUR` | Comme la fin, sans `EN_ERREUR` |
| POST `P/paroles-seules` | `reprendreEnParolesSeules` | A, `RepriseParolesSeules` | `AccuseCyclePassage` | `COMMANDE_PERIMEE`, puis `ETAT_INCOMPATIBLE` : lecture non `EN_ERREUR` |
| POST `P/calage/debut` | `marquerDebutParoles` | A, `MarqueDebutParoles` | `AccuseCalage` | `ETAT_INCOMPATIBLE` : Manche en pause ; `COMMANDE_PERIMEE` ; `ETAT_INCOMPATIBLE` : Passage non `EN_COURS` ou lecture non `DEMARREE` |
| POST `P/calage/correction` | `corrigerCalage` | A, `CorrectionCalage` | `AccuseCalage` | Comme le geste, `numeroModificationCalage` compris dans `COMMANDE_PERIMEE` |
| POST `P/calage/position` | `releverPositionLecture` | Écran lecteur de la lecture, `RelevePositionLecture` | `AccuseLectureChanson` | Comme la fin |
| POST `M/commandes` existant | `piloterManche` | A, ou Dél. pour `PASSER_ETAPE` en Karaoké, `CommandeManche` | `AccuseCommande` | `ETAPE_INACTIVE` si `etapeId` est absent ou différent avec un courant actif, ou présent sans courant actif, et pour `PASSER_ETAPE` sans courant actif, `etapeId` omis ou non, même si le courant affiché est `TERMINE` ou `SAUTE` ; `ETAT_INCOMPATIBLE` pour `REPRENDRE` pendant une lecture `EN_ERREUR` |

| Cause | Mutation | Destinations |
|---|---|---|
| `passage-appele` | appel manuel ou mutation déclenchant un appel automatique | salle, Console, toutes les Manettes |
| `passage-demarre`, `passage-termine`, `passage-saute` | cycle du Passage, dont le saut à l’échéance en Pilotage Automatique sans nouvel appel ni fin de Manche | salle, Console, toutes les Manettes |
| `manche-terminee` | fin demandée par l’Animateur ou fin automatique après une fin de lecture, une fin prévue, une échéance d’appel, `PASSER_ETAPE`, la clôture du dernier vote ou une reprise | salle, Console, toutes les Manettes |
| `lecture-chanson-modifiee` | désignation, déclaration | salle, Console, Manettes déléguées |
| `lecture-chanson-modifiee` | erreur, reprise en paroles seules | salle, Console, toutes les Manettes |
| `calage-chanson-modifie` | demande, relevé, correction, geste | salle, Console, Manettes déléguées |

Chaque publication transmet une vue complète après validation. Les comptes à rebours avancent à l’écran entre les événements, sans publication par seconde. Les refus, rejeux et succès sans effet ne déclenchent aucune publication.

### Vote du public

Un Passage chanté jusqu’au bout (état `TERMINE`) ouvre un vote indépendant de trente secondes.
Un saut ou une annulation n’en ouvre aucun. Une pause fige chaque vote ouvert, y compris un vote
ouvert par une fin de lecture reçue pendant la pause. La reprise restitue le délai restant.
L’Horloge clôt chaque vote à son échéance. Une fin décidée par l’Animateur clôt tous les votes
avec les notes reçues et publie `manche-terminee`.

Le Joueur présent envoie `VotePassage` sur `POST M/passages/{passageId}/vote`, avec son jeton,
un `envoiId`, le compteur du Passage et une note entière de 1 à 5. Le serveur applique les gardes
de rôle, de portée et de présence avant de traiter la commande. Après les gardes communes de Manche
et de rejeu, il refuse dans l’ordre un Passage inconnu, la pause, son propre Passage, un compteur
périmé, un vote absent ou clos (échéance incluse) et un second vote du même Joueur. Ces refus
métier sont conservés comme le reçu `200 AccuseVote` (`Cache-Control: no-store`). Un rejeu identique
rend le reçu initial sans publication. Un autre contenu avec le même identifiant donne
`ENVOI_REUTILISE`. Aucun vote ne rapporte de Point.

La clôture d’un vote par minuteur publie une seule cause à la salle, à la Console et
à toutes les Manettes. En Pilotage Automatique, la cause est `manche-terminee` si la Manche se
termine, `passage-appele` si un Passage est appelé, et `vote-clos` dans les autres cas. En Pilotage
Manuel, la clôture par minuteur publie `vote-clos`. `vote-enregistre` est publié vers la salle, la
Console, la Manette du votant et les Manettes déléguées. Les trois blocs Karaoké portent une liste `votes` avec les votes
ouverts et le vote clos le plus récemment, triés par date d’ouverture décroissante.

Pendant le vote, la salle et la Console reçoivent le nombre de votes. Sur la Manette,
`nombreVotes` reste nul, avec la note personnelle et la capacité de voter disponibles.
Sur les trois écrans, `moyenneDixiemes` reste nul jusqu’à la clôture. À la clôture,
`nombreVotes` est renseigné sur les trois écrans et, si des votes ont été reçus, la moyenne
est arrondie au dixième le plus proche, une moitié vers le haut. En division entière,
`moyenneDixiemes = (20 × sommeNotes + nombreVotes) / (2 × nombreVotes)`. Sans vote, la moyenne
reste nulle et les écrans affichent « Aucun vote ».

La salle affiche jusqu’à deux bandeaux au-dessus du rouleau, dans l’ordre de la liste. Un vote
ouvert reste visible. Pour un vote clos encore dans la liste, le bandeau reste visible jusqu’au
plus tardif de deux instants, le démarrage d’un Passage suivant et la fin de
`configurationInterface.dureeAffichageMoyenneMs` après `clotureLe`. Ce délai court aussi pendant
la pause, d’après l’heure du serveur. Le champ persistant `suivantDemarre`, disponible dans
`VoteDuPassage` (salle et Console), devient vrai au démarrage d’un Passage suivant et le reste
après sa fin ou son saut. Un Passage simplement appelé ne le change pas.
`configurationInterface.dureeVoteMs` expose le réglage `croustyquizz.passage.dureeVoteSecondes`.

### Enregistrement d’un Passage (#71)

Le son d’un Enregistrement reste sur le téléphone de l’Interprète (ADR 0005). Les deux commandes
d’Enregistrement transmettent l’autorisation de la Soirée ou l’accord de l’Interprète en
`application/json` ou dans un type `application/` à suffixe `+json` (#239). Le vérificateur contrôle
l’absence de dépôt audio dans tout le contrat HTTP.

L’Animateur règle l’autorisation par `PUT M/autorisation-enregistrement` avec
`AutorisationEnregistrement` (`{ "autorise": false }` pour interdire). Le réglage vaut pour toute
la Soirée, toutes Manches confondues, et il est permis par défaut. La table réserve une colonne
`lieu_id` pour un futur rattachement de l’interdiction au Lieu. Un changement publie
`autorisation-enregistrement-modifiee` à la Console et à toutes les Manettes, jamais à la salle.
Un réglage identique rend son reçu sans publication.

L’Interprète donne ou retire son accord par `PUT M/passages/{passageId}/accord-enregistrement`,
avec `Idempotency-Key`, `accord` et le compteur du Passage. L’accord est désactivé par défaut et
vaut pour lui seul, même dans un Passage à plusieurs. Il se change en `EN_ATTENTE` et en `APPELE`,
jusqu’au départ du Passage. Après les gardes communes, le serveur refuse dans l’ordre un Passage
inconnu (`RESSOURCE_INTROUVABLE`), un Joueur qui n’en est pas Interprète (`ACCES_REFUSE`), un
nouvel accord pendant l’interdiction de la Soirée (`ENREGISTREMENT_INTERDIT`), puis un compteur
périmé ou un Passage déjà parti (`COMMANDE_PERIMEE`). Un choix qui change publie
`accord-enregistrement-modifie` vers la seule Manette de cet Interprète. Pendant l’interdiction, le
retrait (`accord: false`) reste accepté : il efface l’accord suspendu, qui ne reviendra pas avec
l’autorisation, et publie lui aussi `accord-enregistrement-modifie` vers cette seule Manette.

`BlocKaraokeConsole` et `BlocKaraokeManette` portent `enregistrementAutorise`. Seul
`BlocKaraokeManette` porte `mesAccordsEnregistrement`, la liste des Passages en attente ou actifs
que ce Joueur accepte d’enregistrer. L’interdiction suspend ces accords sans les effacer : la liste
les garde, pour que l’Interprète puisse encore retirer le sien, et `enregistrementAutorise: false`
dit qu’aucun ne vaut. Ils reprennent effet si l’Animateur autorise de nouveau l’Enregistrement. La
salle ne voit ni l’autorisation ni les accords. Sur la Manette d’un Joueur délégué, ces champs
restent dans son bloc `karaoke` personnel. Le pouvoir `FILE_ATTENTE` ne permet ni de modifier
l’autorisation ni de consulter les accords des autres Interprètes.

### Configuration par défaut

| Clé | Valeur |
|---|---|
| `croustyquizz.passage.limitePassagesEnAttente` | 1 (de 1 à 20) |
| `croustyquizz.passage.delaiAppelSecondes` | 30 |
| `croustyquizz.passage.dureeVoteSecondes` | 30 |
| `croustyquizz.passage.dureeAffichageMoyenneSecondes` | 10 |
| `croustyquizz.karaoke.longueurRechercheMax` | 120 points de code, réduction seule |
| `croustyquizz.karaoke.delaiConsultationNavigateurMs` | 8000 |
| `croustyquizz.karaoke.delaiConfirmationNavigateurMs` | 10000 |

Les trois réglages navigateur et la durée de l’appel (`delaiAppelMs`, tirée de `croustyquizz.passage.delaiAppelSecondes`) sont exposés dans `configurationInterface`. Une consultation bloquée est bornée à 8 secondes ; une confirmation inconnue à 10 secondes ne signifie pas que le serveur a annulé l’envoi. Le réglage externe de cette configuration est différé.

## Freestyle (#70)

La première tranche (#197) livre le contrat, le déroulement et les projections du Freestyle. La seconde raccorde la fabrique au service de Manche et ajoute la persistance JPA avec sa migration Flyway, le fournisseur de blocs, les routes HTTP et STOMP, le Palmarès et les écrans.

Après la fin d’une Manche de Freestyle, l’Écran de salle et la Console reçoivent la même liste complète dans le champ facultatif `palmaresFreestyle`, y compris pendant une transition. Elle présente d’abord les Interprètes des Passages à plusieurs (`LigneVictoiresFreestyle`), par nombre décroissant de victoires puis de Passages, puis par pseudo. Viennent ensuite les Passages à un seul Interprète (`LignePalmaresFreestyle`), selon la moyenne exacte de leurs notes. Seuls les Passages dont le contenu a été figé à l’inscription entrent dans le Palmarès. Les Interprètes sans victoire et les Passages sans note ont un rang nul.

L’Écran de salle affiche jusqu’à trois lignes classées par victoires, puis jusqu’à trois lignes classées par note. Quand au moins une ligne est affichée, « et N autres résultats » compte les lignes restantes, y compris celles de rang nul. La Console affiche toute la liste.

Le champ disparaît au démarrage de la Manche suivante. Quand la Soirée se termine, l’Écran de salle affiche le Podium final du Classement général et la Console garde le Palmarès si elle le reçoit (#224). Le Classement général reste indépendant.

L’Écran de salle déclare les fiches de la Soirée avec `declarerInstrumentales`. L’Animateur les consulte avec `consulterInstrumentales` pour remplir `instrumentaleIds` lors de `ajouterManche`. Le thème choisi reprend les listes de #69 (`SOIREE`, `VILLE`, `SPORT`). Le dictionnaire propose d’abord les rimes du thème et complète avec le lexique général. Une nouvelle déclaration remplace la liste. Utiliser un identifiant opaque stable tant que le fichier et les valeurs de sa fiche restent les mêmes. Les échanges transportent uniquement les fiches, avec le titre, le tempo entier (1 à 1000 BPM), le départ du beat en millisecondes, compté depuis le début du fichier, et la durée du fichier. L’Écran de salle mesure la durée des fichiers du Lieu et reprend celle du catalogue pour les Instrumentales de la Bibliothèque de base ([ADR 0010](../adr/0010-source-des-instrumentales-du-freestyle.md)). La déclaration porte aussi le `lecteurId` de la fenêtre qui l’envoie. La dernière fenêtre qui déclare ses fiches devient le lecteur désigné, publié en `lecteurDesigneId` dans le bloc de la salle. Seul ce lecteur joue l’Instrumentale ; les autres Écrans de salle affichent la Grille à la position estimée par le serveur. Le rejeu d’une déclaration ne change pas le lecteur.

`inscrirePassage` reçoit `instrumentaleId` (UUID choisi ou `null` pour le hasard). Le choix et le tirage utilisent l’intersection de la sélection de la Manche et des fiches disponibles. Le tirage écarte les Instrumentales déjà en attente pour ce Joueur et celles dont la durée ne couvre pas la Grille, départ du beat compris : `ajouterManche` et `inscrirePassage` refusent une telle Instrumentale en `422 INSTRUMENTALE_TROP_COURTE`. La File reprend la limite initiale configurée pour les Passages en attente par Interprète, modifiable avec `reglerLimitePassages`. Le serveur fige la fiche et la Grille à l’inscription. Le Freestyle partage les commandes de désinscription, de retrait, de placement, de priorité, d’appel, de présence, de pilotage et de Vote du public. Si une Instrumentale inscrite vient à manquer, l’Animateur peut sauter le Passage.

Le Freestyle partage aussi le traitement du Départ (#205). Un Passage en attente est retiré quand son seul Interprète quitte la Soirée.

Une mesure compte quatre temps. Le mot de chaque mesure tombe sur le troisième temps, avec le motif AABB, ABAB ou AAAA répété par groupes de quatre mesures. Pour la mesure numérotée `m`, sa position en millisecondes vaut `departBeatMs + arrondi((4 × (m − 1) + 2) × 60000 / tempoBpm)`. La durée du Passage court de « Je suis prêt » à `departBeatMs + arrondi(4 × nombreMesures × 60000 / tempoBpm)` millisecondes plus tard, hors pauses. Le serveur clôt ce délai avec l’`Horloge`. L’Écran de salle utilise la position réelle du lecteur pour la balle et les mots, y compris après une reconnexion.

La Grille apparaît dans les trois destinations dès « Je suis prêt » et reste visible pendant la pause. La Console reçoit tous les mots. Sur la salle et la Manette, `TOUS` les montre, `PREMIER` ou `DERNIER` ne montre que ce mot de chaque famille sur toute la Grille, et `AUCUN` masque tous les mots. Un mot masqué est transmis avec `mot: null` et conserve sa mesure, son temps, sa position et sa famille. Une fois le Passage clos, `grille` vaut `null`.

La fin prévue d’un Passage à un seul Interprète ouvre un Vote du public de 1 à 5, réservé aux Joueurs autres que l’Interprète. Un Passage sauté ou annulé n’ouvre aucun vote. Les notes sont conservées pour le Palmarès du Freestyle. Les commandes Freestyle ne modifient pas le Classement général. Le Freestyle reprend les causes et destinations des événements de File d’attente, de cycle, de vote et de pilotage. Les événements de lecture et de calage des paroles ainsi que la fin automatique de la Manche quand la File est vide et qu’aucun vote ne reste ouvert sont propres au Karaoké. `instrumentales-modifiees` publie la vue complète de la Console et des Manettes déléguées si les fiches changent, de toutes les Manettes si les fiches disponibles pour la Manche changent et de la salle si le lecteur désigné change. Sur la Console, `peutGererFile` autorise le retrait d’un Passage en attente par `retirerPassage`.

La salle et la Console reçoivent les Votes ouverts et le dernier Vote clos. `moyenneDixiemes` suit le même arrondi qu’au Karaoké et vaut `null` pendant le Vote, à la clôture sans note ou pour le scrutin `MEILLEUR_INTERPRETE`. `suivantDemarre` devient vrai au démarrage d’un Passage suivant. Le bandeau d’un Vote clos reste visible jusqu’au plus tardif du démarrage d’un Passage suivant et de l’expiration de `configurationInterface.dureeAffichageMoyenneMs` après `clotureLe`. Ce délai vient de `croustyquizz.passage.dureeAffichageMoyenneSecondes` et court pendant la pause. La Manette reçoit sa propre note et sa capacité de voter.

### Freestyle à plusieurs (#74)

Un Passage de Freestyle réunit jusqu’à quatre Interprètes, par les mêmes Invitations qu’au Karaoké (#135) : `invitesIds` à l’inscription, `repondreInvitation`, expiration à l’appel, mêmes refus et mêmes champs de vue (`invitationsEnAttente` sur la Console, `invitationsEmises` et `invitationsRecues` sur la Manette, avec l’Instrumentale au lieu de la Chanson). Les vues portent `interpretes`, l’inscripteur en premier. Le lecteur désigné, le refus `422 INSTRUMENTALE_TROP_COURTE` d’une Instrumentale qui ne couvre pas la Grille et la lecture qui continue pendant une coupure valent comme pour un Passage à un seul Interprète.

Départ d’un Joueur (#242) : les mêmes règles qu’au Karaoké s’appliquent à la Manche de Freestyle en cours ou en pause. Le Joueur quitte ses Passages en attente. S’il en était l’inscripteur, le premier Interprète qui a accepté prend sa place, ou le Passage est retiré s’il était seul. Les Invitations sans réponse qu’il a envoyées ou reçues expirent. La salle, la Console et les Manettes reçoivent `file-attente-modifiee` si la File change. Le Départ sera signalé par l’Exclusion (#11). Une déconnexion de Manette laisse la File intacte.

Le réglage `mesuresParCouplet` (2, 4 ou 8, 4 par défaut) fixe la longueur d’un Couplet. `nombreMesures` doit en être un multiple, sinon `ajouterManche` répond `422 DONNEES_INVALIDES` ; avec les valeurs permises aujourd’hui, toutes les combinaisons divisent. À « Je suis prêt », le serveur tire au sort l’ordre des Interprètes présents dans le Passage, une seule fois, et l’expose dans `courant.couplets.ordre`, identique sur les trois destinations. Le Couplet `k` (à partir de 1) couvre les mesures `(k − 1) × mesuresParCouplet + 1` à `k × mesuresParCouplet` et revient à l’Interprète de rang `(k − 1) mod n` de l’ordre : l’ordre tourne si la Grille compte plus de Couplets que d’Interprètes ; s’il y a moins de Couplets que d’Interprètes, les derniers de l’ordre ne rappent pas. Un Passage resté seul (invités refusés ou expirés) n’a pas de Couplets : `couplets` vaut `null` et il se note comme au #70.

Le serveur calcule chaque changement de Couplet sur la même chronologie que la fin prévue, hors pauses, avec l’`Horloge`. Le changement vers le Couplet `k` tombe à `departBeatMs + arrondi(4 × (k − 1) × mesuresParCouplet × 60000 / tempoBpm)` depuis « Je suis prêt ». Exactement une mesure plus tôt, au début de la mesure précédente, `couplet-annonce` publie les trois destinations avec `suivantAnnonce: true`. La salle y annonce l’Interprète suivant, et la seule Manette de cet Interprète porte `monCoupletAnnonce: true` ; elle vibre une fois à cet événement, jamais sur une capture. Au changement, `couplet-commence` fait avancer `courant` et remet `suivantAnnonce` à `false`. La pause suspend ces deux échéances ; la reprise les reprend avec le temps restant.

À la fin prévue d’un Passage à plusieurs, le Vote du public a le scrutin `MEILLEUR_INTERPRETE` : chaque Joueur présent qui n’est pas Interprète du Passage désigne un seul de ses Interprètes avec `designerMeilleurInterprete`, une fois. La désignation et la note partagent la limite de requêtes des votes par jeton. La note de `voterPassage` y est refusée (`422 DONNEES_INVALIDES`), comme une désignation sur un Passage à un seul Interprète. Désigner un Joueur qui n’est pas Interprète du Passage, soi-même compris, donne `422 DONNEES_INVALIDES` ; un Interprète qui vote reçoit `409 VOTE_INTERDIT`. La salle et la Console voient le nombre de votes, puis à `vote-clos` les voix de chaque Interprète (`voix`) ; la Manette voit son propre choix (`monChoix`). L’Interprète qui a le plus de voix gagne le Passage ; en cas d’égalité, chacun des premiers ex aequo compte une victoire. Un Passage sans voix ne donne aucune victoire. Ces victoires ne touchent pas le Classement général.

## Vérifier les fichiers

La validation est indépendante du serveur et de PostgreSQL : Node.js 24 est nécessaire uniquement pour les outils de contrats. Elle n’ajoute ni compilation front ni bundler et ne modifie pas les commandes Maven de l’application.

```sh
npm ci --prefix tools/api --ignore-scripts --no-fund --no-audit
npm test --prefix tools/api
```

Le job `contrats-api` de GitHub Actions exécute les mêmes commandes. Les versions des validateurs et leurs dépendances sont verrouillées dans `tools/api/package-lock.json`. Les vérifications portent sur la structure OpenAPI/AsyncAPI, les références locales, la compilation de tous les schémas, les requêtes et réponses des parcours, les événements, les cas de refus de données sensibles et leur raccordement entre capture et tampon via le vrai `suivreVue`. Chaque YAML paramètre `destination`, `routeEtat` et `typeEvenementFinal`, avec ses captures, événements couverts et doublon final. Projections, chronologies et reçus sont isolés par parcours. La couverture des `operationId` porte sur leur union. Les reçus 200/201 sont comparés par acteur, route concrète et envoiId, statut et corps compris. Les cas couvrent les trois blocs Karaoké, la confidentialité du Quiz, les motifs, limites de recherche et de configuration, bornes de la limite de Passages et de `chansonId`, commandes fermées, fin et réessais transitoires, ainsi que le cycle du Passage, avec ses états, la lecture, les paroles et le fichier par destination, le calage et le rejeu.

Le vérificateur réserve `PropositionJugee` à la Console. Dans les captures et événements Karaoké, il exclut `FichierAudioLocal` et les trois schémas d’Invitation de la salle, `ParolesDuPassage` et les Invitations émises et reçues de la Console, ainsi que `LectureDeChanson`, `ParolesDuPassage`, `FichierAudioLocal` et `InvitationEnAttente` de la Manette. L’accord d’Enregistrement et son reçu sont exclus de la salle, de la Console et du bloc de Délégation. Le contrat HTTP limite les corps de requête au JSON et au JPEG. Dans les exemples, le vérificateur contrôle aussi que les Invitations d’une Manette concernent son Joueur, que l’échéance d’appel est nulle exactement en pause et qu’un Passage `EN_PAUSE` apparaît uniquement dans une Manche en pause. Les exemples utilisent des UUID, secrets et adresses fictifs.

Ces contrôles **ne prouvent pas la conformité d’un serveur non implémenté**. Les futures tâches #5, #6, #7, #8, #10, #12 et #14 devront vérifier les mêmes échanges contre Spring Boot : isolement entre Lieux et Joueurs, abonnements non autorisés, CSRF, autorité temporelle, pause/reprise, perte de confirmation, répétition après clôture, modification refusée et événement survenant pendant la reconnexion. Les tests utiliseront PostgreSQL via Testcontainers, une Horloge factice, des commandes HTTP et des clients STOMP ; la charge de soixante Joueurs reste à mesurer sur ce parcours réel.

## Relecture avant implémentation

- **Piyakabib** : accès Animateur, préparation et règles du Quiz, résultats.
- **nRayen** : cycle de Soirée, programme, accès Joueur et Pilotage Manuel.
- **Tibxla** : contrat de Manche, destinations, autorisations STOMP, ordre et resynchronisation.

Pour #82, nRayen relit aussi `CreationManche`/`Manche`, et Piyakabib les énumérations d’événements et les vues partagées. Une approbation collective du contrat reste attendue. Le PRD reste la référence fonctionnelle. Le contrat borne une Manche de Quiz à 100 Questions et une étape à 3 600 secondes pour cette première version.

Références : [OpenAPI 3.1](https://spec.openapis.org/oas/v3.1.0), [AsyncAPI 3.1](https://www.asyncapi.com/docs/reference/specification/v3.1.0), [validation AsyncAPI](https://www.asyncapi.com/docs/guides/validate), [Swagger Parser](https://github.com/APIDevTools/swagger-parser).

## Socle technique distinct

Le [prototype #7](prototype/README.md) possède ses propres contrats, limités à la
démonstration en profil `dev`. Il utilise HTTP pour les commandes et STOMP pour
les événements. La tranche salle #47 y applique les Révisions et la capture synchronisée. Ses
accès anonymes ne constituent pas une implémentation des autorisations métier
décrites ci-dessus.

## Implémentation du socle #79

`ServiceDeManche<R, E>` porte le verrou, la transaction et les reçus de `manche_envoi`.
Les modes fournissent leur fabrique typée, leur persistance JPA et leur bloc de vue.
`restaurer` reçoit l'état commun persisté, notamment `EN_PAUSE`. Les minuteurs
repassent par ce service ; `typeEvenementMinuteur` précise la cause selon la phase du mode.
Une commande préparée hors verrou revalide sous verrou ; son refus peut être enregistré
sans appeler le déroulement. Un rollback ne publie rien et évince l'instance du registre.
Les captures de repli utilisent le même assembleur que les publications.

En `dev` et `recette`, le résolveur reconnaît `Authorization: Bearer demo:TYPE:soireeId:acteurId`,
avec `TYPE` dans `ANIMATEUR`, `JOUEUR`, `ECRAN`. #80 peut déposer la valeur
`demo:TYPE:soireeId:acteurId` dans `sessionStorage` sous `croustyquizz.jeton`,
et la transmettre dans CONNECT STOMP. Le fournisseur commun projette quatre Joueurs de
démonstration, chacun avec un UUID stable propre à sa Soirée, fourni par
`FournisseurCommunDemonstration.joueurId(soireeId, rang)`. Le calcul applique
`UUID.nameUUIDFromBytes` aux octets UTF-8 de `croustyquizz:demo:joueur:<soireeId>`
pour le rang 1, et de `croustyquizz:demo:joueur:<soireeId>:<rang>` pour les rangs 2 à 4.
`joueurId(soireeId)` renvoie toujours le rang 1. Sur la page d’identité de démonstration,
le Joueur choisit son rang. La page lit l’UUID correspondant dans la projection et
l’utilise comme `acteurId` dans le jeton `demo:JOUEUR:soireeId:acteurId`.

En production, le résolveur refuse les jetons de démonstration avec `401`. En `dev` et `recette`,
`demo:JOUEUR` et `demo:ECRAN` sont réservés aux Soirées fictives. Sur une Soirée enregistrée, ces jetons
reçoivent `401 AUTHENTIFICATION_REQUISE` en HTTP et une trame `ERROR` suivie de la fermeture de la
connexion au CONNECT STOMP. Le canal de la Manette et sa dernière vue dépendent de l’UUID du Joueur.
Un jeton `demo:JOUEUR` qui porte l’UUID d’un vrai Joueur reçoit le même refus, quelle que soit la Soirée
déclarée. Pour une Soirée enregistrée, la Manette utilise son jeton de reconnexion et l’Écran de salle sa clé.
L’Animateur de démonstration vérifie son jeton par la capture de la Console. Un Bearer `demo:ANIMATEUR`
donne `401 AUTHENTIFICATION_REQUISE` sur une Soirée enregistrée, même dans un navigateur connecté :
l’Animateur y utilise sa session. À l’ouverture, la Console vérifie un jeton de démonstration de la
Soirée courante avec `GET /api/soirees/{soireeId}/etat/console` sans `abonnementId`. Sur `401`, elle
oublie ce jeton et reprend son parcours habituel par session. Sur une Soirée absente de la base,
les parcours de démonstration continuent d’utiliser ce Bearer sans CSRF.
Le [prototype #7](prototype/README.md) peut s’abonner anonymement au canal de salle uniquement en `dev`
et `recette`, pour un UUID de Soirée absent de la base (#181). Le serveur vérifie cette absence à chaque
`SUBSCRIBE` anonyme. Si la Soirée est enregistrée, le broker n’installe aucun abonnement pour ce `SUBSCRIBE`.

Les jetons Bearer de démonstration n'utilisent pas de session ni de cookie d'authentification.

Les trois routes temporaires de création, de démarrage et de choix du Pilotage sont
réservées aux profils `dev`/`recette`. Une Soirée enregistrée exige une session
du même Lieu et un jeton CSRF ; une Soirée de démonstration utilise le Bearer.
La création et le démarrage d'une Manche nécessitent un service du mode installé.
Le choix du Pilotage d'une Soirée de démonstration se fait avant le démarrage de toute Manche.
Il est perdu au redémarrage du serveur. Si une Manche a démarré ou si la Soirée est
enregistrée, la route répond `409 ETAT_INCOMPATIBLE`. Le Pilotage d'une Soirée enregistrée
reste celui choisi à sa création. Le Buzz de test et son format historique restent disponibles.
Voir [le contrat du prototype](prototype/openapi.yaml).
Le cycle interne `PRETE` apparaît sous le nom HTTP existant `EN_ATTENTE` dans le programme.
Les schémas des Manches restent limités au Quiz jusqu'aux contrats des autres modes.

## Photos de la salle (#72)

Un Joueur envoie un JPEG brut par HTTP. Le serveur vérifie sa signature, sa taille
(1 500 000 octets maximum) et ses dimensions (2048 pixels maximum de chaque côté).
Un `Content-Length` supérieur à la borne est refusé (`422 DONNEES_INVALIDES`) sans
lire le corps. Le serveur lit au plus quatre envois à la fois : au-delà, il répond
`503 SERVICE_INDISPONIBLE` sans reçu. Avant de lire le corps, il vérifie sous le
verrou de Soirée l'état de la Soirée, le réglage, l'exclusion du Joueur, les files
et le budget, puis les revérifie au moment de l'ajout.
Il conserve les JPEG en mémoire uniquement, dans la limite de 64 000 000 octets
pour l'ensemble des Soirées (`503 SERVICE_INDISPONIBLE`) et de 16 000 000 octets par
Soirée, photos en attente, acceptées et à l'affiche comprises (`409 LIMITE_ATTEINTE`).
La file de modération est bornée à trois photos par Joueur et à trente par Soirée,
et la file des photos acceptées à trente (`409 LIMITE_ATTEINTE` à la modération,
la photo reste en attente). Un refus ou la fin de l'affichage rend sa place
au JPEG suivant. La fin de Soirée efface toutes ses photos, le réglage et ses
reçus. Une Soirée sans commande photo ni changement d'affiche pendant douze heures
perd ses photos et ses reçus ; son réglage reste. Un redémarrage perd ces données
et remet les envois ouverts par défaut.

Les mutations exigent un `Idempotency-Key` UUID. Pour une Soirée ouverte ou en
cours, une commande réussie, rejouée par le même Acteur avec la même clé et le
même contenu, rend le même reçu. Si la publication a échoué, le rejeu peut
achever la première publication. Réutiliser la clé pour une
autre commande ou un autre contenu donne `409 ENVOI_REUTILISE`. Un refus
ne crée pas de reçu. Sur une Soirée enregistrée, les opérations de l'Animateur
utilisent sa session et son jeton CSRF, pour une Soirée de son Lieu (`404` sinon) ;
l'identité de démonstration reste réservée aux Soirées absentes de la base, en dev et recette.

Le bloc `photos` contient le réglage sur la Manette, et sur la Console le
réglage et la file d'attente avec le pseudo des auteurs. La salle ne reçoit
que l'UUID et l'échéance de la photo à l'affiche, ou `null`. Si une Manche
démarre avant la fin des huit secondes, la photo retourne en tête de file
et aura huit secondes consécutives au prochain créneau. Une Manche en pause
occupe toujours la scène. Couper les envois laisse les deux files intactes.
Un Écran de salle ne peut télécharger que le JPEG à l'affiche. Aucun Joueur
n'a accès au téléchargement, sauf un Joueur délégué avec le pouvoir `PHOTOS`
(voir « Délégation »), pour juger la photo. Les octets ne figurent dans aucune vue.

Voir [le parcours complet](exemples/parcours-photos.yaml).

## Campagnes SMS (#33)

Les opérations `previsualiserCampagneSms`, `creerCampagneSms`, `listerCampagnesSms` et
`consulterCampagneSms` utilisent la session de l’Animateur. Les deux POST exigent le jeton CSRF.
Chaque réponse est propre au Lieu de la session. Le détail d’une Campagne inconnue ou d’un autre Lieu donne 404.
Les réponses ne contiennent ni numéros de téléphone ni liens personnels de désinscription.

L’aperçu calcule le prochain créneau en heure de Paris, le nombre de Contacts éligibles et un coût
en centimes. L’estimation multiplie le nombre de destinataires par le tarif par segment et par le plus
grand nombre de segments calculé pour le lien d’exemple et les liens des destinataires.
Le tarif utilisé pour cette estimation est de 5 centimes par segment par défaut, configurable avec
`croustyquizz.campagnes.tarif-par-segment`. Le texte nettoyé doit tenir, mention STOP comprise,
dans six segments au plus. Le texte vide ou trop long donne 422 `TEXTE_SMS_INVALIDE`.
Le champ obligatoire `modeEnvoi` indique le mode actif dans l’aperçu et la liste des Campagnes.
Il vaut `SIMULE` pour les envois simulés, `TWILIO` pour l’envoi du texte composé par Twilio
et `TWILIO_ESSAI` pour l’envoi d’un message type de Twilio aux numéros vérifiés. En mode d’essai,
le texte de la Campagne et le lien STOP d’exemple restent visibles dans l’aperçu. L’API Twilio reçoit le
nom du modèle à envoyer. Le compteur de segments et le coût estimé portent dans les trois modes
sur le texte composé par CroustyQuizz, lien STOP compris.

La création renvoie 201 et la localisation de la Campagne dès son enregistrement.
La réponse contient l’état `EN_COURS` pour un envoi immédiat ou `PROGRAMMEE` pour un envoi différé.
Une répétition de la même `Idempotency-Key` pour le même texte nettoyé dans le même Lieu rend 200
avec l’état courant.
La réutilisation de la clé avec un autre texte donne 409 `CLE_IDEMPOTENCE_REUTILISEE`.
Sans destinataire éligible, une nouvelle création donne 409 `AUCUN_CONTACT_ELIGIBLE`.

Quand une Campagne est reportée, `envoiPrevuLe` indique sa nouvelle échéance.
Une Campagne déjà en cours conserve cet état jusqu’à sa fin ou son échec.
Une erreur d’exécution de la Campagne déclenche une reprise après 30, 60, puis 120 secondes
au maximum, dans un créneau autorisé. Dès qu’un Contact est traité, le compteur des erreurs
d’exécution revient à zéro. Après cinq erreurs d’exécution consécutives, la Campagne figure dans
la liste en état `ECHOUEE`, avec les résultats déjà enregistrés.

La création retient les identifiants des Contacts éligibles à cet instant. Le serveur relit le Consentement
au moment de l’envoi. Un Contact devenu inéligible n’a pas de résultat d’envoi et ne figure dans aucun compteur.
L’aperçu reste une estimation, le nombre de destinataires étant susceptible d’évoluer.

La liste affiche les Campagnes dans tous leurs états avec les compteurs `envoyes`,
`echoues` et `confirmationsInconnues`. Elle fournit aussi le nombre courant de Contacts éligibles du Lieu.
Avec Twilio, un envoi `ENVOYE` correspond à l’acceptation du SMS par l’API et son
`identifiantPrestataire` contient le SID du message. La réception sur le téléphone se vérifie séparément.
Le détail expose uniquement les résultats d’envoi enregistrés. Les Contacts encore en attente et les
tentatives en cours ne figurent ni dans le détail ni dans les compteurs. `CONFIRMATION_INCONNUE`
indique une réponse interrompue, un délai de lecture dépassé ou une tentative retrouvée en cours
à la reprise. Le Contact peut avoir reçu le SMS. Cette tentative compte uniquement dans
`confirmationsInconnues` et ne déclenche aucun renvoi. Pour `ECHOUE` et `CONFIRMATION_INCONNUE`,
le motif ne contient aucune donnée de Contact.

## Contacts du Lieu (#32)

Une Manette authentifiée lit la mention d’information du Lieu de sa Soirée. Elle
l’affiche avant la case de Consentement, décochée au départ. Elle renvoie
la mention et le libellé exact de la case avec le formulaire. Si le texte a changé, elle affiche la
nouvelle version et redemande le Consentement. Les Joueurs peuvent encore s’inscrire
comme Contact après la fin de leur Soirée. Le POST suit le seuil d’`inscrireContact`
décrit dans [Limite de requêtes](#limite-de-requêtes).

Les numéros mobiles de France métropolitaine sont acceptés en format national
(06 ou 07) et international (+33 ou 0033), avec ou sans séparateurs usuels.
En format international, le zéro initial du numéro national est facultatif.
Le serveur les conserve au format international compact. Chaque Lieu enregistre
une seule fiche par numéro, avec l’heure et le texte exact du
Consentement. La preuve réunit la mention d’information et le libellé de la case. Les coordonnées expirent trois ans après ce Consentement et sont
purgées toutes les heures. L’expiration les exclut immédiatement des listes,
exports et Campagnes.

Après validation du formulaire, le POST répond toujours `200` avec `{"recu":true}` et
un délai comparable, que le numéro soit nouveau, actif ou désinscrit. Une saisie
laisse la fiche active intacte, y compris sa preuve de Consentement et sa date
d’expiration. Un numéro désinscrit ne donne lieu à aucun enregistrement.
Chaque SMS composé par CroustyQuizz contient le lien personnel de désinscription.
En mode `TWILIO_ESSAI`, le destinataire reçoit le message type de Twilio. Le fragment de la page
publique est retiré après lecture. La clé voyage seulement dans le corps JSON du POST de
désinscription. La désinscription efface les coordonnées et le Consentement.
Une empreinte protégée du numéro par Lieu et l’identifiant technique du lien
suffisent à bloquer une nouvelle inscription et à confirmer un rejeu de la
désinscription. Ces données d’opposition sont gardées tant que le Lieu existe.

Seule la session d’un Animateur permet de lister et d’exporter les Contacts
actifs de son Lieu. Le fichier CSV commence par un BOM UTF-8 pour qu’Excel lise les accents. Les cellules qui
pourraient être lues comme des formules, dont les numéros commençant par « + »,
commencent par une apostrophe. Aucun numéro, Consentement ni lien de Contact
ne figure dans les Vues synchronisées ni dans les événements.

Voir [le parcours complet](exemples/parcours-contacts.yaml).

L’adresse absolue utilisée dans les SMS vient de
`CROUSTYQUIZZ_CONTACTS_ADRESSE_PUBLIQUE` si elle est configurée, puis de
`RENDER_EXTERNAL_URL` sur Render. En développement, elle utilise l’adresse
locale et le port de l’application. Sur un autre hébergement, définir l’adresse
HTTPS publique, chemin de contexte compris s’il y en a un. Une adresse de boucle locale
est acceptée uniquement avec le profil `dev`.

## Délégation (#67)

Pendant une Soirée enregistrée `OUVERTE` ou `EN_COURS`, l’Animateur confie à un Joueur présent une Délégation : un ensemble
de pouvoirs pris dans une liste fermée (`Pouvoir`). `attribuerDelegation` remplace cet ensemble,
`retirerDelegation` l’efface. Il y a au plus une Délégation par Joueur et plusieurs Joueurs peuvent en avoir
une. Elle ne crée aucun compte. Elle est conservée en base avec la Soirée et effacée à sa fin. Un Joueur
exclu perd son jeton, donc sa Délégation. Les deux routes sont réglées par valeur, sans `Idempotency-Key` :
un ensemble déjà en vigueur réussit sans publication. En préparation ou après la fin de la Soirée,
l’attribution renvoie `409 ETAT_INCOMPATIBLE`.

| Pouvoir | Opérations ouvertes au Joueur délégué |
|---|---|
| `FILE_ATTENTE` | Dans une Manche de Karaoké, `deplacerPassage`, `definirPrioritePassage`, `appelerPassage` et l’action `PASSER_ETAPE` de `piloterManche` |
| `MUSIQUE_ATTENTE` | `reglerMusiqueDAttente` |
| `PHOTOS` | `modererPhoto`, et `consulterPhoto` pour voir la photo avant de la juger |

Le Joueur délégué envoie les mêmes commandes que l’Animateur, sur les mêmes routes, avec son jeton de
Joueur, sans `X-CSRF-TOKEN` puisqu’il n’a pas de session. Le serveur vérifie le pouvoir à chaque commande,
sous le verrou de la Soirée qui sérialise aussi l’attribution et le retrait : un retrait vaut dès la commande
suivante. Un pouvoir absent donne `403 ACCES_REFUSE`, avec un `detail` affichable et sans reçu : la même
clé réussira si le pouvoir est rendu. Pour `piloterManche`, ce contrôle précède la recherche de la Manche.
Le Joueur délégué reçoit aussi `403 ACCES_REFUSE` sans reçu s’il tente d’accepter ou de refuser une photo
qu’il a envoyée, ou de placer un Passage dont il est Interprète ou d’en modifier la priorité.
Ce même refus s’applique si un placement, un retrait ou un remplacement de priorité fait passer un
Passage d’un autre Joueur derrière un Passage dont le délégué est Interprète, alors qu’il était devant
dans l’ordre effectif de la File d’attente.

Pour un Joueur qui exerce sa Délégation, le retrait d’un Passage, la limite de la File d’attente, le calage,
la reprise en paroles seules, la pause, la reprise et la commande `TERMINER` d’une Manche, le pilotage de la Soirée,
le programme, les réglages des photos, l’Exclusion, l’Avertissement et l’invitation d’Animateurs restent à
l’Animateur. Les gestes ouverts par le Pilotage Libre-service sont décrits dans sa section. En Pilotage Automatique,
un saut délégué peut déclencher la fin de la Manche selon les conditions de File d’attente et de Vote du public
décrites ci-dessus.

Les deux pilotes agissent sur les mêmes cibles et les mêmes versions : une commande décidée sur une vue
dépassée est refusée comme pour deux Animateurs, sans effet (`409 COMMANDE_PERIMEE`, ou `ETAPE_INACTIVE`
pour un `etapeId` qui n’est plus courant). Le parcours d’exemple montre l’Animateur appeler un Passage
qu’Alizé, déléguée, vient d’appeler puis de passer.

La Manette d’un Joueur délégué porte `delegation` : ses pouvoirs, puis seulement les données qu’ils
demandent. `fileAttente` (File d’attente complète, courant et son `etapeId`, droits `peutAppeler` et
`peutPasser`) n’existe qu’avec `FILE_ATTENTE`, et vaut `null` hors Manche de Karaoké. Ses Chansons ont le
même `ResumeChanson` que dans la Console, avec l’origine et les données publiques de la Bibliothèque de base.
Les Invitations en suspens de la Console ne figurent pas dans cette File d’attente.
La Manette reçoit `photos` (photos en attente, sans JPEG) avec `PHOTOS` et `musiqueAttente` avec
`MUSIQUE_ATTENTE`. Aucune réponse de Quiz
ou de Blind test, aucune clé d’Écran, aucun jeton, ni lecture, paroles ou fichier local. Les autres Manettes
reçoivent `delegation: null` et rien d’autre. La Console reçoit `delegations`, la liste des Délégations en
cours des Joueurs présents.

L’attribution, la modification et le retrait publient `delegation-modifiee` sur la Console et la seule
Manette concernée, y compris quand le retrait ramène son champ `delegation` à `null`. Les événements de
catalogue de Chansons restent réservés à la Console (voir « Suggestions et favoris de Chansons »).
Hors changement de présence, les autres publications vers la Console atteignent aussi les Manettes des Joueurs encore délégués, avec la même
cause. Cela inclut les événements Freestyle, même quand la sélection d’Instrumentales du Joueur reste
identique. Chaque Joueur reçoit sa propre vue sur le canal de sa Manette. Le champ `delegation` ne
contient que les données liées à ses pouvoirs. Pour les accords personnels, voir « Enregistrement
d’un Passage ».

Voir [le parcours complet](exemples/parcours-delegation.yaml).
