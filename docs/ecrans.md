# Coquilles des trois écrans (#80)

Ouvrir `/test/identite.html?soiree=<UUID>` en profil `dev` ou `recette`. Pour ouvrir deux Manettes, charger la page dans deux onglets avec le même UUID de Soirée, choisir le rôle Joueur dans chacun, puis sélectionner « Joueur 1 » dans le premier et « Joueur 2 » dans le second. Quatre Joueurs de démonstration sont disponibles. La page lit l’UUID stable du Joueur choisi dans la vue du serveur. Le jeton `demo:TYPE:soireeId:acteurId` reste dans le `sessionStorage` de l’onglet (`croustyquizz.jeton`), jamais dans l’URL. La page est stockée dans `resources/demonstration/`, hors de `static/`, et servie par un contrôleur `@Profile({"dev", "recette"})`.

Les destinations et captures sont celles de `docs/api/`. La Console, la Manette et l’Écran ouvert avec une clé de Soirée lisent `?soiree=<UUID>`. Un Écran installé s’ouvre sur `/ecran.html` et suit sa Salle. La Console utilise la session Animateur sur une Soirée enregistrée et le Bearer de démonstration sur une Soirée absente de la base en dev/recette. Avec une session, elle récupère `/api/csrf` pour les mutations et la connexion STOMP. Le serveur vérifie le Lieu pour chaque abonnement de l’Animateur. Le formulaire d’identité vérifie le jeton de l’Animateur de démonstration par la capture de la Console. Sur une Soirée enregistrée, la Manette relit l’identité renvoyée par le serveur et enregistrée par `rejoindre.html`. La préparation ouvre l’Écran de salle avec `#cle=…` dans l’adresse. La coquille conserve la clé pour cette Soirée dans le stockage de l’onglet, puis retire le fragment. L’Écran de salle envoie les commandes de son lecteur. La Console et la Manette ont un bouton de recapture. La Console pilote la Soirée. En Libre-service, la Manette propose aussi les commandes de Soirée et de Manche prévues pour les Joueurs.

Le navigateur revalide les scripts, les feuilles de style, les pages HTML et les WebJars à chaque chargement (`Cache-Control: no-cache` et `Last-Modified`) : après un déploiement, il ne mélange pas un module ancien et un module neuf (#132). Un fichier inchangé coûte une réponse `304`. La page `/test/identite.html` reste en `no-store`. Cette revalidation repose sur la date des fichiers dans le JAR : ne pas ajouter `project.build.outputTimestamp` au `pom.xml` (builds reproductibles) sans passer à un ETag calculé sur le contenu, sinon tous les fichiers garderaient la même date et le navigateur resservirait d'anciens modules.

## Installer un Écran dans sa Salle (#314)

1. Inscrire un Lieu, puis ouvrir « Salles du Lieu ». La Console propose les
   mêmes commandes dans « Écrans des Salles », avec la Salle de la Soirée en
   premier.
2. Cliquer sur « Installer l’Écran de cette Salle ». Ouvrir le lien dans un
   deuxième onglet ou sur la machine de la télé. Vérifier que le fragment
   a disparu, autoriser le son s’il est bloqué et terminer l’installation.
   Voir les [raccourcis Chrome](developpement.md#chrome-en-plein-écran-avec-le-son-autorisé).
3. Vérifier le nom du Lieu et « La prochaine Soirée commence bientôt ». Depuis
   la Console ou les Salles du Lieu, vérifier « Écran installé », « Connecté »,
   « Son autorisé » ou « Son bloqué », et la source de musique.
4. Ouvrir une Soirée dans cette Salle. Vérifier que l’Écran la reprend dans les
   secondes suivantes, affiche son QR code et lit la Musique d’attente lorsque
   la Console l’autorise. Sans dossier, vérifier qu’un morceau de la Bibliothèque
   de base joue et que son titre, son artiste et sa licence s’affichent au pied
   de l’Écran. Vérifier la vue à 1920 × 1080 et 1280 × 720.
5. Recharger `/ecran.html` dans ce profil. L’accès est conservé. Pour la variante
   avec un dossier local, sélectionner un dossier qui contient un sous-dossier
   `Attente` pendant l’installation. Vérifier que ses morceaux s’ajoutent à ceux
   de la Bibliothèque de base. Après rechargement, vérifier que le mélange est
   conservé si Chrome a gardé la permission. Sinon, la Bibliothèque de base joue seule.
6. Terminer la Soirée. L’Écran garde le Podium final pendant 30 secondes,
   puis revient à l’attente. Ouvrir une autre Soirée dans la même Salle et
   vérifier que l’Écran la suit. Révoquer ensuite l’Écran depuis la Console
   et vérifier que sa vue disparaît.
   Rejouer l’installation depuis le lien consommé donne un refus.

L’Écran installé utilise le même [catalogue et les mêmes crédits](#bibliothèque-de-base-270)
que l’Écran ouvert par une clé de Soirée. La Bibliothèque de base fournit la
Musique d’attente par défaut. Le dossier du Lieu peut aussi fournir les
fichiers recherchés par le Karaoké. Les anciennes clés de Soirée restent
utilisables depuis la préparation pendant la transition.

## Écran de salle réservé aux Joueurs (#311)

L’Écran installé suit sa Salle. Pour une ancienne clé de Soirée, ouvre le lien
depuis la préparation avant de lancer la Soirée. Le panneau « Installer l’Écran
de salle » permet d’autoriser le son, de choisir le dossier du Lieu, puis de
terminer la mise en route. Ce choix vaut pour cet onglet. Un dossier mémorisé
peut être relu si le navigateur lui accorde encore l’accès. Dès le lancement,
l’Écran affiche la Soirée, même si la mise en route est restée ouverte. Un
rechargement pendant la Soirée reprend directement la scène ou le Podium.

Dans « Écrans des Salles », la Console indique la connexion, l’état du son,
la source de musique et les incidents du lecteur. Les Écrans ouverts par une
clé apparaissent sous « Écrans ouverts par lien de Soirée ». Si tous les Écrans
connectés de la Soirée signalent un blocage du son, la barre de pilotage affiche
« Son de l’Écran coupé ». Dans « Plus », le lien « Écrans des Salles » ouvre le
panneau et sa consigne. Relance l’Écran installé avec le raccourci Chrome qui
autorise le son. Pour un Écran ouvert par clé, ouvre le lien de préparation dans
ce navigateur.
Si un dossier mémorisé devient inaccessible, la Bibliothèque de base prend
le relais et la Console propose de sélectionner le dossier à nouveau. Un
dossier sans morceau lisible dans `Attente` est signalé même quand un morceau
de la Bibliothèque de base joue.

Au Freestyle, le suivi indique le nombre d’Instrumentales déclarées ou
l’Écran qui assure la lecture. Après une panne réseau ou une réponse 5xx,
la déclaration est retentée deux fois avec la même clé d’idempotence. La
Console indique l’échec si les tentatives sont épuisées ou en cas de refus.

Pendant une Manche, entre les Manches et au Podium final, le public voit la
scène et le crédit de la musique en cours. Les pages de crédits s’ouvrent
depuis la Console ou la Manette. « On se reconnecte… » apparaît après trois
secondes de coupure et disparaît à la reprise.

Pour la recette, effectue le même parcours avec un Écran installé puis avec
un Écran ouvert par clé. Vérifie le Karaoké, le Freestyle, le Blind test, la
transition et le Podium à 1920 × 1080 et 1280 × 720. Provoque un blocage du
son et choisis un dossier sans morceau dans `Attente`. Vérifie les consignes
dans la Console à 1024 × 768 et 1440 × 900. Coupe brièvement le réseau, puis
plus de trois secondes, et contrôle que la scène reste en place dans les
deux cas.

## Recette de bout en bout avant une livraison

Ce parcours se joue sur `develop` déployée (recette Render) après chaque vague de fusions, et en entier avant toute fusion vers `main`. Il ne remplace pas les recettes de chaque fonctionnalité : il vérifie que tout tient ensemble, et que chaque écran se comprend sans explication. Prévoir un ordinateur pour la Console, un deuxième écran ou une télé pour l'Écran de salle, et trois Manettes sur téléphone. Compter de 30 à 45 minutes.

### Le parcours

1. **Le Lieu.** Créer un compte depuis `/inscription.html` ouvre la session et mène aux Soirées du Lieu. Créer une Soirée dans une Salle, puis « Ouvrir aux Joueurs ». Ouvrir la Console depuis la préparation et [installer l’Écran dans sa Salle](#installer-un-écran-dans-sa-salle-314).
2. **L'arrivée.** Sur chaque téléphone, scanner le QR code de l'Écran de salle et choisir un pseudo. Les Joueurs apparaissent en direct sur la Console et dans les arrivées de l'Écran de salle. La Console indique aussi combien sont en ligne.
3. **Le Buzz.** Buzzer depuis un téléphone : le dernier Buzz s'affiche sur les trois écrans.
4. **La Musique d’attente.** Avec le son autorisé à l’installation, un morceau de la Bibliothèque de base joue, avec son crédit en bas de l’Écran. Couper puis relancer la musique depuis la Console. Ouvrir un second onglet de l’Écran dans le même profil et vérifier qu’un seul onglet joue.
5. **Le Karaoké.** Ajouter une Manche de Karaoké au programme et la lancer. Depuis une Manette, inscrire une Chanson de la Bibliothèque de base et inviter un autre Joueur. Accepter l’Invitation sur sa Manette, puis appeler le Passage depuis la Console. Un des deux Interprètes confirme « Je suis prêt ». Vérifier que la musique joue, que les paroles défilent en mesure et que le pied de l’Écran de salle affiche le crédit. Noter le Passage depuis la Manette du troisième Joueur, puis terminer la Manche et vérifier le Palmarès.
6. **Le Freestyle.** Lancer une Manche de Freestyle à plusieurs, sur une Instrumentale, puis le vote du meilleur Interprète.
7. **La fin.** Terminer la Soirée et vérifier le Podium final sur l’Écran de salle. Si une Manche de Karaoké est terminée, le Palmarès du Karaoké apparaît à côté du Podium et la Console garde la liste complète.
8. **Les coupures.** À n'importe quel moment, fermer puis rouvrir un téléphone : le Joueur passe hors ligne puis revient. Recharger l'Écran de salle : il retrouve son état.

### À vérifier à chaque étape

**Lisibilité et placement**
- Aucun texte n'est coupé, ne déborde de son cadre et ne chevauche un autre élément. Un texte long, comme un pseudo de 30 caractères ou un titre de Chanson, se termine par « … » ou passe proprement à la ligne.
- Rien ne demande de défiler sur l'Écran de salle, en 1920 × 1080 comme en 1280 × 720. Le code d'accès et le QR code restent visibles en entier.
- Sur un téléphone de 390 px de large, aucun défilement horizontal, et les boutons se touchent sans viser.
- L'Écran de salle se lit à 5 m dans une salle sombre : titres, paroles, notes, Palmarès.

**Compréhension sans explication**
- Sur chaque écran, on sait ce qui se passe et ce qu'il faut faire ensuite, sans avoir lu de consigne : quel bouton presser, qui doit agir, ce qu'on attend.
- Les libellés emploient les mots du glossaire et disent l'action (« Je suis prêt », « Appeler le suivant »), jamais un terme technique.
- Un refus ou une erreur dit ce qui bloque et comment s'en sortir, au bon endroit.
- Une action n'est jamais annoncée réussie avant la réponse du serveur. Une attente se voit (« Envoi en cours… »).
- Les trois écrans racontent la même chose au même moment.

Noter chaque écart avec une capture, l'écran, la taille et l'étape, puis ouvrir une issue par écart.

## Recette du compte du Lieu (#5, #287)

Avec l’application sur le port 8080, `playwright-cli run-code --filename=tools/ecrans/compte-recette-navigateur.mjs` (après `playwright-cli open`) vérifie l’ouverture de session à l’inscription, le rechargement des Soirées du Lieu, la déconnexion, les erreurs par champ, la connexion et la synchronisation de la Console. Le script crée un compte et une Soirée fictifs dans la base de développement.

La Console connectée consulte sa session toutes les cinq minutes (`maintenirSession` de `js/compte.mjs`) : sans requête HTTP pendant 30 minutes, Tomcat l’expirerait en plein Pilotage Automatique et fermerait la connexion STOMP de la Console.

1. En navigation privée, ouvre `/preparer-soiree.html`. La page de connexion doit s’ouvrir avec le chemin demandé dans `retour`.
2. Suis « Créer un compte ». Envoie le formulaire vide, puis remplis-le avec un mot de passe trop court. Vérifie au clavier le focus sur le premier champ en erreur et l’association du message au champ. Corrige le mot de passe et valide. Les Soirées du Lieu (`/soirees.html`) s’ouvrent directement, avec « Ton Lieu est créé. ». Recharge la page. La session reste ouverte et le message d’accueil disparaît.
3. Déconnecte-toi depuis le menu du compte et réessaie l’inscription avec le même e-mail. Le formulaire garde le focus sur l’e-mail et affiche l’erreur à côté. Ouvre ensuite `/preparer-soiree.html` et essaie de te connecter avec un mauvais mot de passe. Vérifie le retour du focus au mot de passe, puis connecte-toi avec le bon pour ouvrir la préparation.
4. Crée et ouvre une Soirée, ouvre l’Écran de salle, puis ouvre la Console depuis la préparation. Vérifie que la pastille affiche « En direct ». Depuis un autre profil de navigateur connecté à un second Lieu, essaie d’ouvrir les mêmes liens de préparation et de Console. La Soirée doit être signalée introuvable.
5. Dans le menu « Plus » de la Console, clique « Se déconnecter ». La page de connexion doit s’ouvrir et une nouvelle connexion doit ramener à la même Console. Avec un paramètre `retour` qui contient une URL absolue, ou sans `retour`, la connexion doit ouvrir les Soirées du Lieu (`/soirees.html`).
6. En `dev` ou `recette`, reprends le parcours de démonstration avec un UUID absent de la base.

Pour vérifier les invitations, ouvre « Inviter un Animateur » dans « Plus ». Le focus va à l’e-mail de l’invité. Après « Créer le lien », ouvre le lien dans un autre profil de navigateur et vérifie que l’acceptation mène aux Soirées du même Lieu. Dans la Console, fermer le dialogue rend le focus à « Plus ».

## Recette du parcours du jalon 1 avec un vrai Animateur (#8)

Le test `SoireeDeBoutEnBoutTest` joue ce parcours en profil `prod`, en HTTP et STOMP, sans identité de démonstration. Dans le navigateur, garder la Console et l’Écran de salle côte à côte, et la Manette dans un autre profil (ou sur un téléphone), sans passer par `/test/identite.html`.

1. Inscris un Lieu, puis crée et ouvre une Soirée depuis `/preparer-soiree.html` (recette #5, étapes 1 à 4). Ouvre l’Écran de salle et la Console depuis la préparation. La salle affiche le code, le QR code et « Personne pour l’instant : sois le premier ! ». La Console indique « Joueurs (0) · 0 en ligne ».
2. Rejoins la Soirée avec le code dans `/rejoindre.html` sous le pseudo « Léa ». Sans recharger, le panneau « Joueurs » de la Console indique « Joueurs (1) · 1 en ligne » et « Léa · connecté ». La salle affiche Léa dans les arrivées.
3. Sur la Manette, appuie sur « Buzzer ». La Console et la Manette affichent « Dernier Buzz : Léa », et la salle annonce « Léa a buzzé ! », sans rechargement.
4. Ferme l’onglet de la Manette. En quelques secondes, la Console affiche « Léa · déconnecté » et « Joueurs (1) · 0 en ligne ». Le dernier Buzz reste affiché sur la Console et Léa figure toujours dans les arrivées de la salle. Un téléphone mis en veille ou privé de réseau peut garder sa connexion ouverte pendant les trois intervalles de dix secondes qui signalent l’absence de battements STOMP.
5. Rouvre la Manette depuis `/rejoindre.html` ou en rescannant le QR code. Elle retrouve Léa sans redemander de pseudo. Ouvre la même Manette dans deux onglets. La Console garde « Léa · connecté » à la fermeture du premier et passe à « Léa · déconnecté » à la fermeture du second.
6. Recharge la Console pendant que Léa est hors ligne. La capture affiche toujours « Léa · déconnecté ». Recharge l’Écran de salle pour vérifier que Léa figure toujours dans les arrivées.
7. Fin de Soirée (#266). Avec Léa connectée, rejoins la Soirée sous « Sam » dans un autre profil, puis ferme sa Manette. Dans « Programme », ajoute un Karaoké, lance la Soirée, puis termine-la depuis la Console. Le Podium final s’affiche et la liste de la Console garde « Léa · connecté » et « Sam · déconnecté ». Ferme la Manette de Léa et vérifie que la liste et le Podium restent identiques, sans erreur JavaScript.

## Recette du programme de la Soirée (#9)

La fabrique de chaque Mode de jeu valide l’objet `reglages` de `CreationManche`. Dans la Console, la table `REGLAGES_DES_MODES` de `js/programme-console.mjs` associe chaque mode à son formulaire (`zone`), à la lecture de la saisie et au résumé du programme. Le Quiz, le Blind test et le Freestyle ont leurs propres champs. L’ajout d’un Karaoké utilise les réglages par défaut du serveur.

1. Connecté comme Animateur, créer une Soirée dans `/preparer-soiree.html`, puis ouvrir sa Console depuis la préparation.
2. Dans « Programme », ajouter un Quiz avec 3 étapes de 20 secondes puis un Karaoké. Déplacer le Karaoké en tête au clavier et vérifier le retour du focus à une commande de la même Manche.
3. Ouvrir la Soirée depuis la page de préparation. Dans la Console, vérifier le passage à « Ouverte », retirer le Quiz et recharger pour vérifier l’ordre enregistré.
4. Couper la connexion, vérifier que la Console suspend les commandes puis que la reconnexion restaure le programme. Cliquer sur « Lancer la Soirée » pour démarrer le Karaoké, puis vérifier que le programme reste visible avec la mention « Le programme est figé. ».

## Recette des Soirées du Lieu (#9)

`/soirees.html` liste les Soirées du Lieu de l’Animateur connecté (`listerSoirees`) en trois rubriques : En cours, À venir (en préparation ou ouvertes), Passées. Chaque rubrique va de la plus récemment créée à la plus ancienne. Avant le lancement, le lien mène à la préparation ; ensuite, à la Console. L’inscription, la connexion sans `retour`, l’acceptation d’une invitation et une Console ouverte sans `?soiree=` y mènent. La préparation y revient par « Soirées du Lieu ».

1. Connecté comme Animateur d’un Lieu neuf, ouvrir `/soirees.html` : la page annonce « Aucune Soirée pour ce Lieu. » et propose « Préparer une Soirée ».
2. Créer deux Soirées, ouvrir la seconde, puis revenir par « Soirées du Lieu ». Les deux sont sous « À venir », la plus récente en tête, avec leur état en toutes lettres, et le code d’accès pour l’ouverte. Leur lien « Préparer » rouvre la bonne préparation.
3. Lancer une Soirée depuis sa Console (recette #12), puis la terminer : elle passe sous « En cours » avec « Ouvrir la Console », puis sous « Passées » avec « Revoir dans la Console ».
4. Donner à une Soirée un titre comme `<b>Quiz</b>` : il s’affiche tel quel, sans mise en forme.
5. Depuis un autre profil de navigateur connecté à un second Lieu, ouvrir `/soirees.html` : aucune Soirée du premier Lieu n’y figure. Déconnecté, la page renvoie à la connexion avec `retour=/soirees.html`.
6. Au clavier, à 390 × 844 puis à 1440 × 900 : chaque lien a un nom qui reprend le titre de sa Soirée, le focus reste visible et les lignes passent à la ligne sans débordement.

Le test `SoireesDuLieuHttpTest` vérifie la route sur PostgreSQL contre le contrat : ordre, états, Lieu B invisible pour le Lieu A, Soirées sans Lieu écartées, 401 sans session ou avec un Bearer.

## Recette des pages de l’Animateur hors Console (#282)

L’accueil (`/`), l’inscription, la connexion, les Soirées du Lieu, les Salles du Lieu, les Contacts du Lieu, les Campagnes SMS et la préparation partagent `css/compte.css` : une colonne centrée, le mot-symbole en tête qui ramène à l’accueil et, une fois connecté, le menu du compte (`js/menu-compte.mjs`). Ce menu ouvre les Soirées du Lieu, la préparation, les Salles du Lieu, les Contacts du Lieu et les Campagnes SMS, puis propose de se déconnecter. La page en cours porte `aria-current` et une coche. Le menu reprend le nom de la session déjà consultée par la page, sans nouvel appel. Après la création, la préparation (`js/preparation-soiree.mjs`) montre trois étapes (code d’accès, Écran de salle, Console d’animation) et une seule action citron selon l’état (`decrirePreparation`). `tools/ecrans/pages-animateur.test.mjs` couvre les libellés, la structure des pages, les choix et le menu au clavier.

1. Déconnecté, ouvrir `/` : la page suit la charte (brun tabac, tutoiement) et propose deux tickets, « J’anime une Soirée » (vers `/soirees.html`, donc la connexion) et « Je rejoins une Soirée » (vers `/rejoindre.html`), plus « Crée-le » pour un Lieu sans compte.
2. Sur la connexion et l’inscription, le mot-symbole ramène à l’accueil et « Rejoindre une Soirée » oriente un Joueur égaré. Après l’inscription, les Soirées du Lieu affichent « Ton Lieu est créé. » en vert d’eau.
3. Connecté, sur `/soirees.html` : au clavier, Entrée ou Espace sur le bouton du compte ouvre le menu, Tab y entre, Échap le ferme et rend le focus au bouton ; un clic ou un focus hors du menu le referme. « Se déconnecter » ramène à la connexion ; un échec s’explique dans le menu.
4. Préparer une Soirée : Format et Pilotage se choisissent sur des cartes de 44 px au moins, chacune expliquée en une ligne ; la carte entière est cliquable et le focus se voit sur la carte. Après « Créer la Soirée », le focus va au titre ; seule « Ouvrir aux Joueurs » est citron. Après l’ouverture, le code s’affiche en grand, le focus va à sa consigne et seule « Ouvrir la Console d’animation » est citron. Une Soirée terminée n’a plus ni code, ni Écran de salle, ni action citron, et propose « Revoir dans la Console ».
5. À 360 × 740, 390 × 844, 1024 × 768, 1280 × 720, 1440 × 900 et 1920 × 1080, avec un nom d’Animateur et un titre de Soirée longs : aucune page ne défile en largeur ; le nom se tronque dans le bouton du compte et s’affiche en entier dans le menu.

## Recette des Salles du Lieu (#313)

1. Inscris un Lieu et ouvre « Préparer une Soirée ». Le choix de la Salle est masqué tant que « Salle commune » est la seule Salle.
2. Depuis le menu du compte, ouvre « Salles du Lieu » (`/salles.html`). Vérifie que « Salle commune » est indiquée comme Salle par défaut. Déclare « Box 1 » et « Box 2 », puis renomme « Box 2 » en « Box du fond ».
3. Prépare une Soirée dans chacune des deux nouvelles Salles. Les cartes reprennent les noms enregistrés. Le résumé de chaque Soirée et la liste « Soirées du Lieu » indiquent la Salle choisie. Recharge la liste pour le vérifier.
4. Ouvre une Soirée aux Joueurs, puis tente d’en ouvrir une deuxième dans la même Salle. La préparation explique que la Salle est occupée et propose de préparer une Soirée ailleurs. Une Soirée dans une autre Salle peut s’ouvrir.
5. Dans « Salles du Lieu », tente de retirer une Salle avec une Soirée ouverte, puis une Salle avec une Soirée en préparation. Le dialogue explique le refus et indique le nombre de Soirées en préparation, le cas échéant. Retire ensuite une Salle disponible et vérifie qu’elle disparaît des choix. Les Soirées terminées gardent leur Salle dans la liste. Retirer la dernière Salle active est refusé.
6. En 390 × 844, 1024 × 768 et 1440 × 900, vérifie le menu, la liste des Salles, les cartes et la liste des Soirées. Au clavier, le dialogue de retrait donne d’abord le focus à « Annuler » et Échap rend le focus au bouton qui l’a ouvert.

## Recette du déroulement manuel d’une Soirée (#12)

1. En profil `dev`, se connecter au compte du Lieu, créer une Soirée en Pilotage Manuel dans `/preparer-soiree.html`, puis ouvrir sa Console depuis la préparation. Ajouter deux Manches de Karaoké, puis déplacer la seconde en tête. Ouvrir la Soirée aux Joueurs depuis la préparation.
2. Depuis la préparation, ouvrir l’Écran de salle et vérifier que `#cle=…` disparaît de l’adresse. Rejoindre la Soirée avec le QR code de cet Écran ou saisir le code dans `/rejoindre.html`. Vérifier que la Manette affiche le pseudo choisi, puis rescanner le QR code dans le même navigateur pour retrouver le même Joueur. Garder la Manette et la salle ouvertes pendant le parcours.
3. Dans la Console, lancer la Soirée. Vérifier que le bandeau d’envoi s’efface après le reçu HTTP. Les trois écrans affichent la première Manche du programme et la Console fige l’ordre. Pendant cette Manche, « Manche suivante » est désactivé. Avec un Passage actif, exercer Pause, Reprendre et Passer dans le module Karaoké. Recharger l’Écran de salle en cours de Manche et vérifier la capture.
4. Terminer la Manche avec le bouton du Karaoké, puis cliquer sur « Manche suivante » dans la barre. Vérifier que la deuxième Manche arrive sur les trois écrans. Couper puis rétablir la connexion de la Console. Vérifier que les commandes se réactivent après la capture.
5. Ouvrir « Terminer la Soirée ». Le focus initial est sur « Annuler ». Tester Échap et le retour du focus au déclencheur, puis rouvrir et confirmer. La Console, l’Écran de salle et la Manette affichent « Soirée terminée ». Recharger l’Écran avec la même clé et vérifier cette vue finale.

Le test `DeroulementSoireeTempsReelTest` exécute le parcours HTTP et STOMP avec PostgreSQL, une Horloge factice et deux Manches factices. Pour vérifier la disposition et les interactions des coquilles, utiliser une Console à 1440 × 900 et 1024 × 768, une Manette à 390 × 844 et un Écran de salle à 1920 × 1080.

## Recette de l’Heure de fin (#316)

1. Inscrire un Lieu fictif et installer l’Écran d’une Salle. Préparer une Soirée Libre-service dans cette Salle et renseigner « Heure de fin ». Le champ et la Console utilisent le fuseau horaire du navigateur. Pour voir rapidement l’avertissement, choisir une heure située un peu plus de cinq minutes dans le futur.
2. Ouvrir la Soirée aux Joueurs, ouvrir la Console et rejoindre depuis une Manette. À cinq minutes de l’échéance, l’Écran installé et la Manette affichent « Fin de la Soirée dans 5 minutes ». Une page rechargée pendant ces cinq minutes retrouve l’avertissement.
3. Dans la Console, cliquer sur « +15 min » ou « +30 min ». La Console affiche la nouvelle heure validée et l’avertissement disparaît des deux autres écrans. « Autre heure » permet de saisir une date et une heure précises. Seul l’Animateur peut modifier l’heure ou terminer la Soirée.
4. Démarrer un Passage de Karaoké, régler une échéance proche avec « Autre heure », puis attendre. Le Passage s’arrête, l’Écran de salle affiche le Podium final et les trois écrans indiquent que la Soirée est terminée. Refaire l’essai avec une Manche en pause.
5. Pour vérifier la reprise, redémarrer l’application avec la même base pendant qu’une Soirée a une Heure de fin. La Console relit l’échéance. Si elle est passée pendant l’arrêt, la Soirée est déjà terminée à la reconnexion.
6. En Pilotage Automatique, préparer deux Manches et terminer la première juste avant l’Heure de fin. Laisser la transition s’afficher, puis vérifier qu’elle disparaît à l’Heure de fin sur les trois écrans et que la deuxième Manche reste prête.

## Recette d’un CONNECT refusé (#241)

1. En profil `dev`, créer une Soirée dans `/preparer-soiree.html` et noter son UUID. La page d’identité refuse déjà un Écran ou un Joueur de démonstration sur cette Soirée : déposer le jeton à la main, dans la console du navigateur d’un onglet de l’application, avec `sessionStorage.setItem('croustyquizz.jeton', 'demo:ECRAN:<UUID>:<un autre UUID>')`, puis ouvrir `/ecran.html?soiree=<UUID>` dans ce même onglet.
2. Vérifier que l’état passe à « Connexion refusée. » et que l’alerte affiche « Cette Soirée n'accepte pas d'Écran de démonstration : ouvre l'Écran de salle avec la clé créée depuis la Console. ». Dans l’onglet réseau, la WebSocket `/ws` reçoit une trame `ERROR`, puis se ferme (code 1002). Attendre trente secondes : aucune nouvelle connexion `/ws` ne part.
3. Refaire l’essai avec `demo:JOUEUR:<UUID>:<un autre UUID>` et `/manette.html?soiree=<UUID>`. La Manette affiche « Cette Soirée n'accepte pas d'identité de démonstration : rejoins-la avec son code. » et ne se reconnecte pas seule. « Resynchroniser » relance une seule tentative, qui reçoit le même refus.
4. Ouvrir l’Écran de salle depuis la préparation, avec sa clé : la vue se synchronise. Couper puis rétablir le réseau : la reconnexion automatique reprend comme avant.

## Accès d'un vrai Joueur (#10)

Un Joueur arrive par `rejoindre.html`, puis `manette.html?soiree=<UUID>`. Son jeton de reconnexion opaque et son UUID sont rangés par Soirée dans `localStorage` (`js/acces-manette.mjs`, clés `croustyquizz.manette.<soireeId>`), jusqu'au vidage du navigateur, comme le veut le PRD : ils survivent à la mise en veille, à la fermeture de l'onglet et à un QR code rescanné. Si `localStorage` est refusé ou plein, l'accès se replie sur `sessionStorage` : il survit au rechargement, pas à la fermeture de l'onglet. Sans aucun stockage, `rejoindre.html` le dit avant de créer le Joueur ; une écriture qui échoue juste après la création est signalée au lieu d'ouvrir une Manette sans accès. Un QR code rescanné reprend le Joueur de cette Soirée, jamais celui d'une autre. Ouverte sans code, `rejoindre.html` ne reprend que la dernière Soirée rejointe depuis moins de 12 heures : un ancien pseudo ne revient pas tout seul des jours plus tard. Seul un refus du jeton (401 ou 404) ou une Soirée terminée l'efface ; une coupure le garde et réessaie. Les identités de démonstration restent dans `sessionStorage`. Une Manette ouverte avant ce stockage durable avait rangé son jeton et sa Soirée dans `sessionStorage` (`croustyquizz.jeton`, `croustyquizz.soiree`) : `rejoindre.html` les reprend, lit l'UUID du Joueur et le code dans la capture, les range dans `localStorage`, puis efface l'ancien emplacement.

## Module factice

La case « Afficher le module factice » ajoute `factice=1` au lien de l'écran. Cet alias explicite, utilisable avec un jeton de démonstration, charge `modes/factice/<ecran>.mjs` à la place du module réel. Il affiche le contenu du bloc correspondant au vrai `modeEnCours`, sans ajouter de valeur `FACTICE` au contrat HTTP. Sans ce paramètre, les chemins sont exactement `modes/quiz|blindtest|karaoke|freestyle/<ecran>.mjs` ; le Karaoké, le Blind test et le Freestyle sont livrés.

Si le bloc du Mode de jeu est absent ou nul, le gestionnaire démonte le module en place et seule la partie commune reste visible. Si le bloc est présent mais que le module ne peut pas être chargé, la coquille affiche un message d’erreur et garde la partie commune visible.

Le Karaoké livre désormais ses trois modules de File d'attente (#93), avec recherche, fiche, inscriptions et désinscriptions personnelles, placements, priorité et limite. Le mode Java factice du socle n'est installé que dans les tests (`BancDuSocle`, bloc `quiz`). Les routes `/api/test/.../manches` nécessitent un service de mode. Pour une recette navigateur sans base, `node tools/ecrans/servir-recette.mjs` sert les ressources sur le port local 18080, puis `playwright-cli run-code --filename=tools/ecrans/karaoke-recette-navigateur.mjs` simule HTTP et STOMP à la frontière réseau (après `playwright-cli open`). Les vrais HTML, CSS et modules sont servis localement, avec le client STOMP du WebJar extrait de Maven ; aucun accès au catalogue externe. L'ancienne `recette-navigateur.mjs` conserve la recette des coquilles avec le mode factice. Ces recettes ne vérifient pas l'intégration PostgreSQL.

## Vérification visuelle

Tester Manette à 390 × 844, Console à 1440 × 900 et 1024 × 768, salle à 1920 × 1080. Vérifier la capture, un événement, une coupure puis la recapture, la sortie de Manche et le focus clavier. Le talon affiche le code de la Soirée ouvert aux arrivées. Pour une Soirée enregistrée, il affiche aussi le QR code d’arrivée.

### Recette de la passe UX des trois écrans (#279 à #283)

À vérifier à 360 × 740 et 390 × 844 (Manette), 1024 × 768, 1280 × 720, 1440 × 900 et 1920 × 1080 (Console et salle). Aucune page ne défile de côté, l'Écran de salle ne défile jamais.

1. **Libellés.** Aucun écran n'affiche « Vue synchronisée », « Envoi accepté par le serveur », « Pilotage manuel » (hors menu « Plus » de la Console) ni « Non classé · 0 point ». La Console et la Manette affichent « En direct », puis « Connexion perdue, on se reconnecte… » si le réseau coupe. Sur l’Écran de salle, « On se reconnecte… » n’apparaît qu’après trois secondes de coupure. Un envoi accepté dit ce qui est enregistré (« Buzz envoyé. », « Note envoyée. ») ou se tait quand la vue change d'elle-même.
2. **Console.** À 1 024 px, la barre tient sur une ligne : titre tronqué, étape (« Avant le lancement », « Karaoké · Manche 1 »), code, nombre de Joueurs, pastille, puis « Terminer », « Lancer la Soirée » ou « Manche suivante » et « Plus ». Ouvrir « Plus » au clavier (Entrée), vérifier le focus sur la première commande, fermer par Échap et vérifier le retour du focus au bouton. Programme vide : « Ajouter une Manche » est le seul citron et la colonne dit « Ajoute une Manche au programme pour lancer la Soirée. » ; après l'ajout, c'est « Lancer la Soirée ». Pendant un Karaoké, la colonne commence par le Passage courant et ses commandes, puis « Caler les paroles » (« Les paroles commencent », « Paroles en retard », « Paroles en avance » et le décalage), puis la File ; le Catalogue est replié à droite. « Terminer la Manche » ouvre un dialogue qui dit que le Palmarès s'affiche sur l'Écran de salle, « Annuler » (focus initial) à côté de l'action citron.
3. **Manette.** L'en-tête tient sur une ligne avec un pseudo de trente caractères. « Menu » ouvre le titre de la Soirée, les Joueurs, le classement, « Envoyer une photo » (bouton de la charte, focus visible) et « Resynchroniser ». Hors Manche, « Buzzer » est visible sans défiler à 360 × 740. Au Karaoké, chercher « crazy » : dix cartes, puis « Voir plus » ; une Chanson aux paroles non synchronisées est grisée avec sa raison. S'inscrire : la fiche se ferme et « C'est noté : tu passes en position N. » s'affiche au-dessus de « Tes Passages ». Rouvrir une fiche à la limite : la raison est dite avant l'envoi et les cases d'invitation sont désactivées. Aucun texte sous 16 px.
4. **Écran de salle.** Soirée ouverte sans Manche : le titre, le talon au centre (« Scanne pour jouer », QR code, code, adresse) et les arrivées, qui se détachent quand un Joueur rejoint ; la colonne n'apparaît pas. Un Buzz hors Manche s'annonce en grand au centre pendant quatre secondes. Sur l’Écran installé, le son s’autorise à l’installation et son état se lit dans « Écrans des Salles » sur la Console. Avec une clé de Soirée, termine la mise en route avant le lancement. Vérifie l’état de cet Écran sous « Écrans ouverts par lien de Soirée » dans la Console. En Manche, la scène commence par le mode, le titre de la Soirée passe dans le pied et le talon revient en bas de colonne.
5. **Freestyle.** Le nom de l'Interprète ouvre la zone principale ; « À venir » dit « Personne n'est inscrit. » ; sur la Manette, la ligne « Couplet … » disparaît à la fin du Passage et les boutons de désignation, un par ligne, ne débordent pas avec un pseudo long.

**Son bloqué après rechargement (#289).** Ouvrir la Console à 1440 × 900.
Recharger l’Écran installé à 1920 × 1080 avec la lecture automatique bloquée.
Vérifier que la télé affiche la Soirée sans commande ni message audio.
Attendre la mise à jour de la barre, puis ouvrir « Plus » → « Écrans des Salles »
et vérifier la consigne sur la ligne de la Salle. Relancer l’Écran avec le
raccourci d’installation et vérifier que l’alerte disparaît et que la ligne
indique « Son autorisé ».

Le contrat de module est documenté dans `AGENTS.md`, section « Coder un Mode de jeu ». `npm test --prefix tools/api` couvre contrats, synchronisation et logique des coquilles. `IdentiteDeTestParProfilTest` vérifie la route HTML en dev, recette, prod+recette, prod et sans profil de démonstration, sans Docker.

Le module Karaoké ajoute dans `head` un unique `<link rel="stylesheet" data-mode="karaoke">` vers `css/karaoke.css` et le retire au démontage. C'est la seule exception à la règle des zones. Le pied, le talon et le pilotage commun appartiennent aux coquilles. Les modules regroupent les commandes propres à leur Mode de jeu, dont la barre du Passage du Karaoké. Un ticket créé à partir d'une capture apparaît immobile. Sur l'Écran de salle, le ticket déjà affiché poursuit son détachement quand un événement actualise son état. Les réessais restent manuels et conservent clé, méthode, corps et compteurs. Après une confirmation inconnue, ils attendent une capture puis la connexion synchronisée. Pour un envoi avec `etapeId` refusé avec `ETAPE_INACTIVE`, la prochaine capture permet de former une nouvelle commande avec l'étape courante.

La recette Karaoké couvre trois Joueurs distincts, deux Tours, priorité, recherche, refus, confirmation perdue puis tardive, recapture, focus, Échap et retrait du CSS. En dev, vérifier les quatre Joueurs de démonstration, la limite, les placements et le retardataire. Vérifier aussi à 390 × 844, 1440 × 900, 1024 × 768, 1920 × 1080 et autour de 1200/860 px : clavier, tactile, agrandissement, textes longs, contraste et mouvement réduit. La simulation réseau ne remplace pas ces essais en salle.

Pour la recette du ticket #114, lancer `./mvnw spring-boot:run` et ouvrir la Console et les Manettes des Joueurs 1 et 2 dans trois onglets avec un même UUID de Soirée de démonstration. Décocher « Afficher le module factice » sur les trois onglets.

1. Avec le jeton Bearer de la Console, créer une Manche via `POST /api/test/soirees/{soireeId}/manches` avec le corps JSON `{"mode":"KARAOKE","reglages":{}}`.
2. Avec le même jeton et un nouvel UUID dans l’en-tête `Idempotency-Key`, appeler `POST /api/test/soirees/{soireeId}/manches/{mancheId}/demarrer` en reprenant le `mancheId` reçu à la création.
3. Rechercher une Chanson et inscrire un Passage depuis la Manette du Joueur 1. Vérifier que le Passage apparaît dans la File d’attente de la Manette du Joueur 2 sans recapture.

Vérification de #114 dans Chrome, Manettes en 390 × 844 : le champ « Joueur de démonstration » n'apparaît que pour le rôle Joueur. Les Manettes des Joueurs 1 et 2 affichent chacune leur pseudo et la liste « Joueurs (4) ». Le Passage inscrit par le Joueur 1 apparaît dans « Ensuite » chez le Joueur 2 sans recapture, puis le Joueur 2 s'inscrit en position 2.

Vérifications de #93 : suite `npm test --prefix tools/api` verte ; recette navigateur exécutée sur réseau simulé avec les six captures ci-dessus (Console également à 1200 et 860 px), sans débordement horizontal et avec le talon de salle visible à 1080 px. Focus de sélection, de commandes après événement et après confirmation, Échap, recapture et retrait du CSS vérifiés. Le port 18080 étant occupé, la même recette a été exécutée sur 18093, sans changer son adresse par défaut dans le dépôt. Restent à vérifier en dev avec PostgreSQL et le catalogue réel, sur téléphone tactile, avec agrandissement et textes longs, et dans un Lieu à cinq mètres. Le contraste n'a pas fait l'objet d'une mesure instrumentée.

### Recette du Passage de Karaoké (#112)

Pour reproduire la recette historique sur la version de #112, lancer depuis la racine `node tools/ecrans/servir-recette.mjs`, puis `playwright-cli open http://127.0.0.1:18080/index.html` et `playwright-cli run-code --filename=tools/ecrans/karaoke-recette-navigateur.mjs`. Le serveur de recette génère les WAV et le script dépose les captures dans `target/issue-112/recette/`. Pour changer de port, régler `CROUSTYQUIZZ_RECETTE_PORT` côté serveur et ouvrir cette même adresse dans Playwright.

À la mise en route, « Activer le son » joue le silence sur le même élément audio que le fichier. La scène de jeu reprend ensuite le son autorisé par l’installation.

Recette exécutée en Chromium sans interface graphique sur le port 18113, avec HTTP et STOMP simulés. Vérifications sur les vraies pages et le lecteur HTML audio :

- Dossier choisi depuis l’Écran de salle, WAV de 6 s décodé et lu jusqu’à sa fin malgré des paroles de 0,8 s, puis clôture signalée avant la fin prévue. Les essais couvrent un fichier unique, l’absence de correspondance et deux correspondances en sous-dossiers. La déclaration contient uniquement le nom, la taille et la durée du fichier.
- Son bloqué puis activé au clavier, appel et confirmation après échéance, pauses de l’appel et du fichier, calage depuis une deuxième Console, erreur au départ puis reprise en paroles seules. Les refus de lecture sont injectés au niveau de `play()`.
- Réouverture en cours de Passage sans son ni signal, seconde fenêtre désignée sans interrompre la lecture, une seule redésignation à la Manche suivante, bandeau d’envoi de salle toujours masqué et retrait complet du module en fin de Manche.
- Manette à 390 × 844 avec confirmation tactile émulée. Console à 1440, 1200, 1024 et 860 px sans débordement avec pilotage et calage visibles. Salle à 1920 × 1080 avec le courant détaché, trois tickets à titres longs et talon visible. Clavier, Échap, retour du focus, mouvement réduit et contraste mesuré sur le bouton « Je suis prêt » et la ligne de paroles active.

Le test constate le décodage, la progression et la fin du WAV dans Chromium. L’audibilité sur le matériel du Lieu, la lecture à cinq mètres, le tactile physique et l’intégration des routes #99 et #100 restent à vérifier en situation.

### Écran de salle sans débordement (#276)

Ouvrir l’Écran de salle en 1280 × 720 puis en 1920 × 1080 et dérouler un Passage avec une Chanson dont une ligne passe sur deux lignes, puis une ligne de plus de 48 caractères. À chaque étape (appel, paroles, fin, vote), vérifier que la page ne défile pas (`document.documentElement.scrollHeight` égal à la hauteur de la fenêtre), que la ligne chantée est entière et que le talon (QR code, code, adresse) reste entier en bas de la colonne, même avec trois Passages dans « Ensuite » et un bandeau de vote. Une ligne chantée longue garde une voisine avant et une après. Au-delà de deux lignes, elle passe en corps réduit. Le pied reste visible sous la zone du mode. Un crédit de Chanson placé dans le pied tient sur une ligne, tronqué par « … ». Si la colonne manque de place, elle retire le dernier Buzz, puis la liste des Joueurs, sans couper une ligne.

Pour lancer la vérification automatisée sur les feuilles de style et les modules de l’application, exécuter `node tools/ecrans/servir-recette.mjs`, `playwright-cli open http://127.0.0.1:18080/index.html`, puis `playwright-cli run-code --filename=tools/ecrans/salle-hauteur-navigateur.mjs`. Le script monte le Karaoké (ligne longue, ligne très longue avec crédit, appel, vote) et le Freestyle (Passage à plusieurs, désignation) aux deux tailles. Il signale tout débordement de la page et toute coupure dans la zone principale, le pied ou le talon.

### Énumération des Interprètes (#237)

Les trois écrans énumèrent les Interprètes d’un Passage à la française avec `enumererInterpretes` de `vue-commune.mjs`. Selon le nombre d’Interprètes, on lit « Alizé », « Alizé et Basile » ou « Alizé, Basile et Chloé ». Les tickets conservent la troncature de chaque pseudo et un nom accessible complet. Reprendre la recette du Passage (#112) et inviter depuis la Manette un puis deux Joueurs qui acceptent leur Invitation.

Pour la recette avec réseau simulé, ajouter à un Passage de `tools/ecrans/karaoke-recette-navigateur.mjs` un puis deux Interprètes après le premier, dans son champ `interpretes`. Choisir des `joueurId` distincts de ceux des Manettes simulées, par exemple `{ joueurId: 'invite-1', pseudo: 'Basile' }`.

1. Sur l’Écran de salle, vérifier l’énumération sur le Passage en cours, le prochain ticket, les tickets de « Ensuite » et le bandeau du Vote du public.
2. Sur la Console, vérifier la ligne du Passage courant (« N° 12 · Jo, Basile et Chloé · … » par exemple) et les tickets de la File d’attente.
3. Sur la Manette, vérifier le ticket « En scène », « Tes Passages » et « Ensuite ». Avec un lecteur d’écran, le nom de chaque ticket énumère les Interprètes de la même façon.
4. Vérifier que le dernier pseudo est précédé de « et » sur chaque écran.

### Recette du Vote du public (#115)

Reprendre la Soirée de démonstration du ticket #114 avec la Console, l’Écran de salle et deux
Manettes distinctes. Sur la Manette du Joueur 1, inscrire une Chanson. L’appeler depuis la Console,
confirmer « Je suis prêt » depuis sa Manette et laisser le Passage se terminer.

1. Vérifier que « Vote du public » apparaît avant « En scène » et que la Manette de l’Interprète
   indique que le public vote pour son Passage. La Manette du Joueur 2 propose les cinq notes.
2. Sur la Manette du Joueur 2, choisir 4, puis envoyer. Vérifier la sélection au clavier,
   le bouton désactivé avant le choix et la confirmation « Ta note est enregistrée : 4 sur 5. »
   après le reçu HTTP. La Console compte un vote. Recharger la Manette et vérifier sa note.
3. Rejouer le parcours en mettant la Manche en pause avant l’envoi. Vérifier « en pause » dans
   la Console et l’indication de reprise sur la Manette. Après la reprise, vérifier que le temps
   restant repart de sa valeur au moment de la pause.
4. Terminer deux Passages à moins de trente secondes d’intervalle. Vérifier que la Console
   suit les deux délais, puis que chaque vote se clôt à son échéance. Si le Joueur 2 est appelé
   entre-temps, « Je suis prêt » prend l’action citron. Avec deux votes accessibles, le plus récent
   porte cette action.
5. Dans une autre Manche, choisir « Terminer la Manche » pendant un vote. Vérifier la disparition
   des commandes de vote et l’absence de nouveaux Points dans le Classement général.

Les tests automatisés couvrent le rendu des modules, les reçus et les destinations STOMP. Cette
recette décrit les vérifications à réaliser dans le navigateur.

### Recette de la note moyenne du Karaoké (#116)

Vérification navigateur à réaliser à 1920 × 1080 puis à 1280 × 720, avec l’Écran de salle
visible à cinq mètres. Reprendre la Soirée de démonstration et ouvrir deux Manettes de votants
en plus de celle de l’Interprète.

1. Terminer un Passage et envoyer les notes 4 et 5. Tant qu’aucun Passage n’est appelé, la zone
   principale de la salle montre le vote (#278) : « Note ce Passage sur ta Manette », les
   Interprètes, la Chanson, le temps restant en chiffres géants et le nombre de votes ; le Passage
   suivant n’y apparaît qu’à la clôture. Sur la Manette, la note touchée reste lisible (encre sur
   la teinte du ticket), même sous le doigt. Pendant le vote, vérifier l’absence de moyenne sur
   les trois écrans et de nombre de votes sur la Manette. Si un Passage est appelé pendant le
   vote, l’appel prend la zone principale et le vote passe dans le bandeau au-dessus du rouleau,
   en texte de 1,6vw au moins ; le changement du nombre garde le bandeau en place.
2. Laisser le vote se clore. Vérifier « 4,5 sur 5 » et « 2 votes » sur les trois écrans, la note
   personnelle sur la Manette et une seule annonce du résultat au lecteur d’écran. Recharger
   la Manette et vérifier que le résultat reste lisible sans nouvelle annonce. Refaire la
   clôture sans voter et vérifier « Aucun vote ».
3. Démarrer un Passage suivant avant la clôture, puis mettre la Manche en pause après la
   clôture. La moyenne reste dix secondes après la clôture, délai qui continue pendant la
   pause. Refaire avec un Passage suivant simplement appelé. La moyenne reste au-delà des
   dix secondes et s’efface dès « Je suis prêt ». Sauter alors ce Passage, en appeler un autre
   et recharger la salle. Le bandeau échu reste masqué. Refaire en sautant le Passage dès
   l’appel, avant « Je suis prêt ». Ce saut laisse la moyenne affichée.
4. Terminer deux Passages en moins de trente secondes pour obtenir deux votes ouverts et
   mettre la Manche en pause. Sans Passage en scène, le plus récent est au centre et l’autre en
   bandeau ; dès qu’un Passage est appelé, vérifier les deux bandeaux au-dessus du rouleau, le
   plus récent en haut, à la place des tickets suivants (« et N autres »), les temps figés sous
   « Pause », les textes lisibles, le talon visible et la colonne latérale sans débordement aux
   deux résolutions. En terminant la Manche pendant un vote,
   vérifier que les bandeaux disparaissent.
5. En Pilotage Automatique, provoquer une clôture qui appelle le Passage suivant. Vérifier
   que la Manette annonce aussi la moyenne à cette clôture et que la salle garde le bandeau
   jusqu’au démarrage du Passage ou à l’expiration de l’affichage, selon le dernier des deux.

### Recette du Palmarès du Karaoké (#117)

Vérification navigateur à réaliser en Pilotage Manuel avec la Console, l’Écran de salle et
deux Manettes de la même Soirée de démonstration.

1. Terminer trois Passages de Karaoké et les noter depuis la Manette du public, par exemple
   3, 5 et 4 dans l’ordre des Passages. Choisir « Terminer la Manche » pendant le dernier vote,
   après réception de sa note.
2. Vérifier que « Palmarès du Karaoké » apparaît sur la salle et la Console, dans l’ordre des
   notes 5, 4, 3, et que le Classement général conserve ses Points. Vérifier que la Manette
   n’affiche pas de Palmarès. Recharger la salle et la Console et contrôler le même résultat.
3. Refaire le parcours avec un quatrième Passage sans note. Vérifier qu’il figure à la fin de
   la liste de la Console, sans rang et avec « Aucun vote ». Sur la salle, vérifier qu’il n’apparaît
   pas, que « et 1 autre Passage » suit les trois lignes, que les trois souches prennent la teinte
   du numéro de leur Passage et que les lignes restent lisibles à 1920 × 1080 et à 1280 × 720.
4. Démarrer la Manche suivante selon la recette #114. Vérifier que le Palmarès disparaît de
   la salle et de la Console à la réception de la nouvelle vue.
   Tant que le Palmarès est présent, il prend sur la salle la place du Classement général
   et de la note d’attente (Q24, #123) ; une photo à l’affiche le masque comme eux.
5. Terminer une Manche de Karaoké sans Passage terminé dans une Soirée neuve. Vérifier
   « Aucun Passage noté. » sur la salle et la Console.

### Recette du Palmarès du Karaoké en fin de Soirée (#118)

1. Faire voter le public sur au moins quatre Passages, puis choisir « Terminer la Soirée » depuis la Console pendant le dernier vote. Vérifier que sa note entre dans le Palmarès final.
2. Vérifier que l’Écran de salle montre le Podium final à gauche et les trois premiers Passages à droite, sans débordement ni commande à 1920 × 1080, 1280 × 720 et 1024 × 768. Recharger la page et vérifier que les deux résultats s’affichent. Sans Manche de Karaoké terminée, seul le Podium final s’affiche.
3. Vérifier que la Console conserve tous les Passages aux votes clos, y compris si la dernière Manche terminée est d’un autre Mode. Comparer les lignes avec la réponse de `GET /api/soirees/{soireeId}/palmares-karaoke` depuis la session de l’Animateur.

Recette du 30/11/2026 sur l’application réelle (PostgreSQL et STOMP), dans Chromium sans interface. Deux Joueurs ont noté chacun des quatre Passages. Le dernier vote, encore ouvert au clic sur « Terminer la Soirée », donne la première place au Passage avec 5,0 sur 5. Un jeu de Points fictifs permet d’afficher les trois marches du Podium. Le pied de salle reste visible et aucune commande n’est affichée aux trois résolutions vérifiées. À 900 × 600, les résultats s’empilent. La Console garde quatre lignes et conserve le Palmarès du Karaoké après une dernière Manche de Freestyle. Les captures locales figurent dans `target/captures-118/`. La lecture à cinq mètres reste à vérifier sur le matériel de salle.

### Recette des Passages à plusieurs (#66)

Spécification #135, tickets #138 et #139. Reprendre la Soirée de démonstration du ticket #114 avec la Console, l’Écran de salle et les Manettes des Joueurs 1, 2 et 3, une Manche de Karaoké démarrée en Pilotage Manuel avec `limitePassagesEnAttente` à 1.

1. Sur la Manette du Joueur 1, ouvrir la fiche d’une Chanson. Vérifier que « Chanter avec (trois au plus) » liste les autres Joueurs présents, sans le Joueur 1, et qu’une quatrième case se désactive quand trois sont cochées. Cocher les Joueurs 2 et 3, puis « M’inscrire ».
2. Vérifier que le Passage entre dans la File avec le seul Joueur 1 sur les trois écrans. La Console ajoute « Invités sans réponse : Joueur 2 et Joueur 3 » sous le ticket ; l’Écran de salle ne montre aucune Invitation. Le Joueur 1 voit sous son ticket « Joueur 2 : pas encore répondu » et « Joueur 3 : pas encore répondu ».
3. Sur la Manette du Joueur 2, vérifier la section « Invitations » : ticket du Passage, « Joueur 1 t’invite à chanter. », « Accepter » et « Refuser ». Inscrire d’abord un Passage seul avec le Joueur 2, puis cliquer sur « Accepter » : le refus « Ta limite de Passages en attente est atteinte. » s’affiche et l’Invitation reste ouverte. Désinscrire ce Passage seul, puis accepter.
4. Vérifier que le Joueur 2 rejoint le ticket sur les trois écrans (« Joueur 1 et Joueur 2 »), que le Passage apparaît dans « Tes Passages » du Joueur 2 avec « Quitter ce Passage », et que le Joueur 1 lit « Joueur 2 : a accepté ».
5. Refuser l’Invitation sur la Manette du Joueur 3 : elle disparaît, le Joueur 1 lit « Joueur 3 : a refusé » et la Console ne nomme plus d’invité sans réponse.
6. Sur la Manette du Joueur 1, cliquer sur « Me désinscrire » : la confirmation nomme « Joueur 2 perd aussi ce Passage. ». Annuler. Sur la Manette du Joueur 2, cliquer sur « Quitter ce Passage » : la confirmation dit que le Passage reste pour le Joueur 1. Confirmer et vérifier que le Passage reste dans la File avec le seul Joueur 1.
7. Inscrire un nouveau Passage du Joueur 1 avec les Joueurs 2 et 3 (désinscrire le précédent d’abord), faire accepter le Joueur 2, laisser le Joueur 3 sans réponse, puis « Appeler le suivant » sur la Console. Vérifier que l’Invitation du Joueur 3 disparaît de sa Manette sans message d’erreur, que l’appel montre « Joueur 1 et Joueur 2 », que la Manette du Joueur 2 propose « Je suis prêt » et qu’une seconde confirmation depuis le Joueur 1 est refusée.
8. Après la fin du Passage, vérifier que le Vote du public est proposé au Joueur 3 seulement : les Manettes des Joueurs 1 et 2 affichent « Le public vote pour ton Passage. ».
9. À 390 × 844, dans une Soirée enregistrée où quatre Joueurs ont rejoint par `rejoindre.html` avec des pseudos longs, former un Passage de quatre Interprètes : les pseudos tiennent sur deux lignes au plus dans le ticket de la Manette, de la Console et de l’Écran de salle, sans déborder, et le lecteur d’écran annonce la liste complète.

Recette exécutée le 25/11/2026 sur l'application réelle (PostgreSQL), dans Chromium sans interface : Écran à 1920 × 1080, Console à 1440 px et trois Manettes de démonstration à 390 × 844. La fiche ne propose que les Joueurs 2, 3 et 4. Le Joueur 2 reçoit « Joueur de démonstration 1 t'invite à chanter » et accepte, le Joueur 3 refuse. L'inscripteur lit « a accepté » et « a refusé ». La Console et l'Écran affichent « Joueur de démonstration 1, Joueur de démonstration 2 », et la salle ne montre aucune Invitation. Après l'appel, l'invitée confirme « Je suis prêt » et le Passage démarre. Aucun écran ne déborde.

### Recette du Palmarès au-delà de trois Passages (#236)

L’Écran de salle reçoit le Palmarès complet, comme la Console, mais n’en montre que les trois
premiers Passages classés, suivis d’une ligne « et N autres Passages » quand il y en a d’autres.
N compte aussi les Passages sans vote. La salle ne défile pas et la liste n’a pas de cadre à
hauteur bornée. La Console garde la liste complète.

Le Palmarès réunit les Passages de toutes les Manches de Karaoké de la Soirée : on obtient 3, 5
puis 10 Passages notés en enchaînant trois Manches de Karaoké dans la même Soirée de démonstration,
en Pilotage Manuel, avec la Console, l’Écran de salle et deux Manettes. Noter chaque Passage
depuis une Manette, avec des notes différentes pour départager les rangs. Faire chaque contrôle
à 1920 × 1080 puis à 1280 × 720, en rechargeant la salle à chaque résolution.

1. **3 Passages.** Terminer la première Manche après trois Passages notés. Vérifier sur la salle
   les trois lignes en entier, la troisième comprise, sans ligne « et … autres », sans barre de
   défilement, et le talon d’accès entièrement visible en bas de l’écran.
2. **5 Passages.** Démarrer une deuxième Manche de Karaoké, noter deux Passages de plus, puis la
   terminer. Vérifier sur la salle les trois premiers du Palmarès, puis « et 2 autres Passages »
   sur une seule ligne, sous la liste. La Console affiche les cinq Passages. Le talon reste
   visible et rien ne déborde de la colonne principale.
3. **10 Passages.** Avec une troisième Manche, noter cinq Passages de plus. Vérifier
   « et 7 autres Passages », la même hauteur de liste qu’à l’étape 2 et les dix Passages sur la
   Console. Recharger la salle : même affichage, sans animation.
4. **Passage sans vote.** Dans une quatrième Manche, terminer un Passage sans le noter, puis
   terminer la Manche. Vérifier « et 8 autres Passages » sur la salle, et le Passage sans rang
   en fin de liste sur la Console.
5. **Aucun Passage classé.** Dans une Soirée neuve, terminer une Manche de Karaoké après un ou
   deux Passages sans note. Vérifier « Aucun Passage noté. » seul sur la salle, sans ligne
   « et … autres », et les Passages « Aucun vote » sur la Console.
6. Avec un lecteur d’écran sur la salle, vérifier que la liste annonce trois éléments, chacun lu
   une seule fois, puis la ligne « et N autres Passages ».
7. **Noms longs (#259).** Refaire l’étape 2 avec, sur les trois premiers Passages, un duo de
   pseudos de 30 caractères, puis une deuxième fois avec un trio. Ouvrir une Manette de plus pour
   un Joueur qui ne chante pas : les Interprètes ne votent pas pour leur propre Passage, et sans
   ce votant les Passages resteraient sans rang, donc absents de la salle. Vérifier à 1920 × 1080 puis à
   1280 × 720 que les noms occupent une ligne pour un solo et deux au plus pour un duo ou un trio.
   La hauteur d’un ticket dépend du nombre de lignes occupées. Les solos gardent un corps de
   2,15 vw. Les duos et trios, même courts, utilisent 1,6 vw pour donner plus de place à chaque
   pseudo et garantir une taille stable d’un Passage à l’autre au sein de ces groupes. Avec les
   pseudos de la recette, vérifier qu’on voit au moins le début de chaque nom. Vérifier que
   « Élodie Ângström » s’affiche avec ses accents et ses jambages entiers. Avec un lecteur d’écran,
   vérifier que chaque ticket annonce les noms complets.
8. **Palmarès pendant une coupure (#259).** Aux deux résolutions, afficher trois trios
   de pseudos longs et « et 2 autres Passages ». Refaire la mesure avec « On se reconnecte… ».
   Vérifier que le talon d’accès reste entier, puis lancer ce contrôle dans la console du
   navigateur. Les trois résultats doivent être vrais et la marge doit être positive.

   ```js
   const dernierPassage = document.querySelector('[data-palmares] > :last-child');
   const suite = document.querySelector('[data-palmares-suite]');
   const pied = document.querySelector('.salle__pied').getBoundingClientRect();
   const marge = pied.top - (suite.hidden ? dernierPassage : suite).getBoundingClientRect().bottom;
   console.table({
     sansDefilement: document.documentElement.scrollHeight === innerHeight,
     palmaresAuDessusDuPied: marge > 0,
     piedDansLEcran: pied.bottom <= innerHeight,
     margeEnPixels: marge,
   });
   ```

### Musique d'attente (#140)

Choisir le dossier de musique pendant la mise en route de l’Écran. Les MP3, M4A, OGG et WAV du sous-dossier `Attente`, y compris dans ses sous-dossiers, alimentent la Musique d'attente. La casse et les accents du nom `Attente` sont ignorés. La recherche locale des Chansons écarte ces fichiers. Le navigateur garde le dossier pour l’ouverture en cours et peut le relire après un rechargement s’il a mémorisé sa sélection et conservé la permission.

Un morceau est écarté jusqu'au prochain choix de dossier si ses métadonnées ne se chargent pas ou si sa lecture échoue deux fois de suite. Une lecture menée à son terme efface l'erreur précédente du morceau. Si le navigateur exige un geste pour activer le son, ce refus ne compte pas comme une erreur de lecture.

Sur l'Écran de salle, les modules appellent `contexte.signalerSonDeManche(true)` au départ du son de Manche et attendent que la promesse rende `true` avant de démarrer le son. Le signal vaut aussi lors d'une capture en cours de Passage pour faire taire la Musique d'attente. Le module appelle `contexte.signalerSonDeManche(false)` après avoir arrêté son lecteur, à la clôture et au démontage. Pour un son de Manche de la Bibliothèque de base, le module passe son crédit à `contexte.crediterSonDeManche({ nature, titre, artiste, licence })`, par exemple `nature: 'Chanson'` : la coquille l'affiche dans le pied à la place de celui de la Musique d'attente, sur une ligne. Le module le retire par `contexte.crediterSonDeManche(null)` dès que ce son n'est plus en cours et au démontage. Le Karaoké garde la Musique d'attente pendant l'appel et la suspend dès le départ du Passage, jusqu'à sa clôture, y compris pendant une pause du Passage.

La coordination locale utilise un canal `BroadcastChannel` et des Web Locks propres à chaque Soirée. Sans eux (page en `http://` hors `localhost`), chaque fenêtre joue et publie la disponibilité selon les morceaux auxquels elle a accès. Parmi les fenêtres dont le son est activé, la plus récente dont le dossier contient des morceaux dans `Attente` prend la main. Quand aucun dossier n'est candidat, la plus récente des fenêtres dont le son est activé et qui ont des morceaux de la Bibliothèque de base prend la main (#270). Dès qu'une fenêtre a écarté tous ses morceaux comme illisibles, elle rend la main jusqu'au prochain choix de dossier (#250). Le son de Manche suspend la Musique d'attente, même quand il vient d'une fenêtre sans dossier (#226). Un Passage déjà démarré garde son lecteur désigné jusqu'à sa clôture.

Le serveur garde un signal de disponibilité par Soirée. Dans le même navigateur, les fenêtres de cette Soirée publient chacune à leur tour et gardent le verrou de publication jusqu'à la réponse du serveur. Avant de publier une absence, la fenêtre revérifie sous ce verrou qu'aucune autre fenêtre de la même Soirée n'a de morceaux, y compris si la dernière qui en avait s'est fermée pendant l'attente. Un changement de disponibilité annule l'absence en attente dans cette fenêtre (#252). Les morceaux de la Bibliothèque de base suffisent à signaler la disponibilité, dès le chargement du catalogue, même sans dossier ni son activé (#270). Les morceaux du dossier comptent aussi avant l'activation du son.

Pour la recette, mettre en route deux Écrans du même profil de navigateur en HTTPS ou sur `localhost` avant de lancer la Soirée. Choisir dans le premier un dossier avec plusieurs morceaux dans `Attente`, puis vérifier l’enchaînement. Au départ d’un Passage de Karaoké, écouter l’arrêt de la Musique d’attente puis sa reprise à la clôture. Vérifier qu’en fermant l’Écran qui joue, le second prend le relais. Refaire l’essai avec un dossier sans `Attente` : la Console le signale et la Bibliothèque de base reste disponible.

Pour vérifier le signal d'absence, bloquer la requête à `/bibliotheque/catalogue.json` dans les fenêtres de salle de test et les recharger. Pendant qu'une fenêtre joue le dossier du Lieu, choisir dans une autre un dossier dont `Attente` ne contient que des fichiers illisibles. Vérifier que la première reprend la lecture et que la disponibilité reste vraie. Fermer ensuite la fenêtre qui joue et vérifier que la Console affiche « Aucun morceau dans Attente ».

### Bibliothèque de base (#270)

La Bibliothèque de base (ADR 0011) est servie sous `/bibliotheque/` et décrite par `/bibliotheque/catalogue.json`. Sans dossier, la Musique d'attente joue ses morceaux d'attente dès que le son est autorisé, et l'Écran de salle lit le fichier d'une Chanson libre par son URL. Avec un dossier, ses morceaux d'`Attente` s'ajoutent à ceux de la bibliothèque, un morceau du dossier remplaçant celui de la bibliothèque dont il porte le nom de fichier ou le titre, avec ou sans l'artiste, et l'Écran de salle essaie le fichier du Lieu d'une Chanson avant celui de la bibliothèque. Toutes les fenêtres de salle ont donc des morceaux. Une fenêtre dont le dossier a des morceaux dans `Attente` garde la main face à celles qui n'ont que la bibliothèque ; entre fenêtres du même genre, la plus récente dont le son est activé prend la main. Avec le son autorisé, un Écran sans dossier peut reprendre la désignation entre deux Passages ou à la disparition du lecteur désigné.

Préparer une Soirée de démonstration en `dev`, avec la Console, une Manette et l'Écran de salle sur `localhost`. Garder les outils de développement ouverts sur l'onglet Réseau.

1. **Sans dossier, Musique d’attente.** Termine la mise en route avec le son autorisé et la Bibliothèque de base. Dès que la Soirée est ouverte, un morceau joue et le pied affiche son titre, son artiste et sa licence. Vérifie le crédit à 5 m et, dans l’onglet Réseau, le cache long du MP3 ainsi que `no-cache` et l’`ETag` du catalogue. Dans « Plus » de la Console, vérifie que « Couper la musique » est disponible. Laisse finir le morceau : le crédit passe au suivant.
2. **Sans dossier, Karaoké.** Créer et démarrer une Manche de Karaoké. Sur la Manette, rechercher le titre d'une Chanson du catalogue : elle apparaît en tête des résultats, devant un homonyme de LRCLIB, avec l'étiquette « Musique incluse », que sa fiche reprend. Une Chanson que LRCLIB marque sans voix s'affiche « Version instrumentale ». Pour juger le calage, prendre une Chanson de Law' ou de KPTN : les MP3 de Josh Woodward sont ses versions sans voix. Couper le réseau vers LRCLIB (ou arrêter la résolution de `lrclib.net`) et refaire la recherche : la Chanson libre reste proposée. L'inscrire, l'appeler depuis la Console et vérifier que la Console affiche « Fichier local » avec le nom du MP3 de la bibliothèque. Confirmer « Je suis prêt » : la Musique d'attente se tait, la Chanson joue, les paroles défilent en mesure avec la voix, et « Chanson : « Titre », Artiste · Licence » remplace le crédit de la Musique d'attente dans le pied jusqu'à la clôture, pause comprise, sans rien ajouter sous les paroles. Le crédit tient sur une seule ligne : un titre trop long s’abrège par des points de suspension. L’auteur et la licence restent entiers. Régler le calage d'un pas et vérifier qu'il est mémorisé au Passage suivant de la même Chanson.
3. **Deux fenêtres sans dossier.** Mets en route deux Écrans avec le son autorisé. La fenêtre qui joue garde le Passage en cours. Ferme-la, recharge l’autre Écran avec le raccourci d’installation et vérifie que la Chanson se prépare de nouveau lors du prochain appel.
4. **Avec un dossier.** Choisis à la mise en route un dossier dont `Attente` contient un homonyme d’un morceau de la bibliothèque et un autre morceau. Vérifie la source dans la Console, la priorité du dossier et l’absence de crédit pendant un morceau du Lieu. Avec un fichier « Artiste - Titre » pour une Chanson de la bibliothèque, la Console doit indiquer le fichier du Lieu lors de l’appel.
5. **Page des crédits.** Depuis la Console puis depuis la Manette, suivre « Crédits musicaux » : la page s'ouvre dans un nouvel onglet sans quitter l'écran. Chaque entrée donne titre, auteur, licence avec son lien et source. Chaque Chanson donne le lien de ses paroles synchronisées, avec la mention de la même licence pour les titres sous BY-SA. Chaque Instrumentale indique son tempo et le départ du beat.
6. **Freestyle sur un Écran installé.** Termine l’installation sans dossier et avec le son autorisé. Ouvre une Soirée dans la Salle. Dans le Programme de la Console, sélectionne « Freestyle » et vérifie les trois Instrumentales proposées. Prépare une Manche de huit mesures avec « Lueur de nuit » (95 BPM), puis joue un Passage depuis la Manette. Sur l’Écran, vérifie que la balle suit la lecture après le départ du beat à 375 ms et que le pied affiche « Lueur de nuit », CroustyQuizz et MIT pendant la lecture et en pause.
7. **Priorité du dossier au Freestyle.** Installe l’Écran avec un dossier du Lieu qui contient `Instrumentales/Lueur de nuit [120 bpm].mp3`. Pour reproduire l’essai, utilise une copie de « Dernier métro » sous ce nom et indique `"departBeatMs": 500` dans `instrumentales.json`. Prépare une nouvelle Manche de huit mesures. Vérifie que la Console propose « Lueur de nuit » une seule fois, à 120 BPM, avec les deux autres Instrumentales de base. Joue un Passage sur « Lueur de nuit ». Le lecteur utilise le fichier du dossier, le pied affiche le crédit uniquement pour le MP3 de base et la Grille avance au tempo du fichier du Lieu. Utilise un Écran à 1920 × 1080 et une Console à 1440 × 900 pour comparer les deux Passages.

Recette Freestyle exécutée le 30/11/2026 dans Chromium sur l’application et PostgreSQL. Deux installations ont joué « Lueur de nuit ». Sans dossier, le lecteur a chargé le MP3 du catalogue et la Grille a suivi six temps à 95 BPM, avec le crédit au pied pendant la lecture et en pause. Avec le dossier fourni par un handle de test, le lecteur a ouvert le fichier du Lieu et la Grille a suivi sept temps à 120 BPM. Le Programme de la Console a proposé les deux autres Instrumentales de base dans les deux cas. Captures sous `target/captures-270/`.

Les tests Node couvrent la fusion du dossier et de la bibliothèque, l'ordre des sources d'une Chanson, la candidature et la désignation sans dossier, et les crédits affichés. Restent à vérifier dans le navigateur : la lecture réelle des MP3, le calage des LRC, la lisibilité du crédit à 5 m et le cache.

### Pilotage de la Musique d’attente (#141)

La Console coupe ou relance la Musique d’attente depuis le menu « Plus » de la barre de pilotage, y compris sans Manche en cours, dès que l’Écran a signalé des morceaux. La Musique d’attente se tait pendant la resynchronisation puis suit le réglage de la Soirée. La Console affiche « Aucun morceau de Musique d’attente disponible » quand ni la Bibliothèque de base ni le dossier du Lieu ne fournissent de morceau lisible. Avant tout signal, elle affiche « En attente de la musique de l’Écran de salle ». Le serveur ne reçoit que la présence ou l’absence de morceaux.

1. En `dev` ou `recette`, utiliser un UUID neuf pour une Soirée de démonstration sans Manche. Ouvrir la Console et l’Écran de salle avec les identités correspondantes. La même recette s’applique à une Soirée enregistrée.
2. Hors Manche, choisir un dossier avec des morceaux dans `Attente`. Vérifier leur lecture et l’état affiché dans la Console. Couper la musique, recharger l’Écran de salle et choisir de nouveau le dossier. Vérifier le silence, puis relancer depuis la Console.
3. Couper de nouveau et redémarrer le serveur avec la même base. Après resynchronisation, vérifier que la Console propose toujours de relancer et que la salle reste silencieuse. Pour vérifier le message d’absence dans la Console, rendre le catalogue de la Bibliothèque de base inaccessible et choisir un dossier sans morceau dans `Attente` sur l’unique Écran de salle.
4. Avec un dossier contenant des morceaux, vérifier que la relance pendant un Passage laisse la Chanson audible seule et que la Musique d’attente reprend à la clôture.

### Enregistrement (#71)

Le son reste sur le téléphone de l’Interprète : la Manette capte le micro avec `MediaRecorder`, et le serveur ne reçoit que l’autorisation de la Soirée et l’accord de l’Interprète (ADR 0005, `docs/api/README.md`, « Enregistrement d’un Passage »). La machine d’états de la prise (`modes/karaoke/enregistrement.mjs`) et sa mise en page sur la Manette (`enregistrement-manette.mjs`) sont testées dans `tools/ecrans/karaoke-enregistrement.test.mjs`, avec un faux `MediaRecorder`. Les fichiers prêts vivent dans un registre de la page (`js/enregistrements.mjs`) : le module du Karaoké présente « Tes Enregistrements » pendant sa Manche, la coquille de la Manette le fait sinon (#208, `tools/ecrans/enregistrements-manette.test.mjs`). Le micro n’existe que dans un contexte sécurisé : sur un vrai téléphone, passer par la recette en HTTPS (Render) ou par un tunnel HTTPS, pas par l’adresse locale du poste en HTTP.

Reprendre la Soirée de démonstration de la recette #114 avec la Console, l’Écran de salle et deux Manettes.

1. Sur la Manette du Joueur 1, inscrire une Chanson. Le ticket en attente propose « Enregistrer mon Passage ». Le toucher : après le reçu, le bouton devient « Retirer mon accord » et « Autoriser le micro » apparaît. Aucun dialogue du navigateur ne s’ouvre avant ce second geste.
2. Toucher « Autoriser le micro » et accepter. La Manette affiche « Micro prêt » et garde l’écran allumé (verrou d’écran) jusqu’à la fin de la prise. Vérifier que la Manette du Joueur 2 et l’Écran de salle n’affichent rien de l’accord, et que la Console ne montre que son bouton « Interdire les Enregistrements ».
3. Appeler le Passage, confirmer « Je suis prêt » et chanter quelques secondes. La Manette affiche « Enregistrement en cours ». Mettre la Manche en pause puis la reprendre, et laisser le Passage se terminer. La Manette annonce « Ton Enregistrement est prêt », et « Tes Enregistrements » propose « Télécharger mon Enregistrement », un lecteur et « Retirer ». Le retrait demande une confirmation. Écouter la prise : la pause n’y laisse pas de blanc. Le fichier porte le titre de la Chanson et la date du Passage.
4. Rejouer en refusant le micro. La Manette affiche « Le micro est refusé. Ton Passage aura lieu sans Enregistrement. » et le Passage se déroule normalement.
5. Rejouer en rechargeant la Manette pendant le Passage. La prise est perdue et la Manette affiche « Le Passage a déjà commencé. Une prise ne redémarre pas après un rechargement. » Couper puis rétablir le réseau pendant une autre prise : elle continue, car le micro ne dépend pas de la connexion. Faire manquer `passage-demarre` à la Manette (couper le réseau juste après « Je suis prêt », puis le rétablir dans les secondes qui suivent) : la capture de reprise lance la prise, en retard. Au-delà de 15 secondes après le départ, la Manette dit que la prise n’a pas pu démarrer avec le Passage. Laisser partir un Passage sans avoir autorisé le micro, puis pendant la demande du navigateur : chaque cas a son propre message, sans parler de rechargement.
6. Depuis la Console, choisir « Interdire les Enregistrements » pendant qu’un Joueur a donné son accord. L’option disparaît des Manettes sans accord. Si une prise tournait, elle s’arrête : la prise interrompue par l’interdiction reste proposée au Joueur, avec la mention « Cette prise a été interrompue. » Pendant l’interdiction, l’Interprète qui avait donné son accord garde seulement « Retirer mon accord », avec « Ton accord est suspendu » ; « Autoriser le micro » ne revient pas. Réautoriser : l’accord donné avant l’interdiction revient, sauf si l’Interprète l’a retiré entre-temps, et le micro attend de nouveau son geste.
7. Terminer la Manche avant de télécharger. Hors Manche, « Tes Enregistrements » reste sur la Manette, sous la zone du Mode de jeu, avec « Télécharger mon Enregistrement », le lecteur et « Retirer » (confirmation comprise). Démarrer une Manche de Quiz : la liste reste en dessous, sans rien changer à la Manette du Quiz. Démarrer une autre Manche de Karaoké : la liste passe dans le module du Karaoké et n’apparaît qu’une fois. Terminer la Soirée : le fichier reste téléchargeable. Il vit dans la page, hors du module de la Manche, jusqu’au retrait ou à la fermeture de la page. Rien n’est écrit sur le téléphone : un rechargement le perd, et la Manette le dit sous « Tes Enregistrements ».
   Terminer aussi la Manche pendant une prise : la Manette arrête le micro, puis la coquille annonce le fichier interrompu. Après le retrait du dernier fichier, le focus revient au titre de la Soirée.
   Au clavier, terminer la Manche avec le focus sur « Retirer » ou « Télécharger mon Enregistrement » : le focus passe au même geste dans la liste de la coquille, sans tomber sur la page. Ouvrir ensuite la confirmation du retrait dans la coquille et démarrer une Manche de Karaoké : la confirmation se ferme sans rien retirer, et le focus va au « Retirer » du même fichier dans le module. Chanter deux Passages de la même Chanson : le lecteur d'écran annonce chaque fichier prêt.
8. Verrouiller l’écran pendant « Micro prêt » : si le système coupe le micro, la Manette revient à « Autoriser le micro ». Pendant la prise, un micro coupé arrête la prise, et le fichier partiel est proposé comme interrompu. Une prise sans aucun son reste affichée comme un échec.
9. Ouvrir la Manette en HTTP, sur l’adresse locale du poste : « Enregistrer mon Passage » n’est pas proposé, et la Manette explique que la page n’est pas en HTTPS.

L’interdiction ne se règle que depuis la Console, pendant une Manche de Karaoké active, en attendant #180 qui la rattachera au Lieu. Hors Manche de Karaoké, le dernier réglage de la Soirée reste en vigueur.

Le serveur gère déjà un accord par Interprète dans un Passage à plusieurs, mais l’inscription à plusieurs arrive avec #66 : ce cas reste à vérifier à ce moment-là.

À vérifier à la main, sur un téléphone Android (Chrome) et sur un iPhone (Safari) :

- la demande de permission au geste, puis son refus et son blocage durable dans les réglages du site ;
- le format choisi : `audio/mp4` (fichier `.m4a`) dès que le navigateur le sait, sinon `audio/webm;codecs=opus` (fichier `.webm`) ; le fichier se lit hors du navigateur (Fichiers, lecteur du téléphone) ;
- le téléchargement : sur iPhone, le lien `blob:` ouvre un aperçu ou propose « Télécharger » selon la version d’iOS ; vérifier que le fichier arrive dans Fichiers avec son nom ;
- la prise quand l’écran se verrouille ou que l’Interprète change d’application, malgré le verrou d’écran : iOS coupe le micro d’une page en arrière-plan, Android peut le garder ; noter ce qui reste dans le fichier partiel ;
- le micro ouvert entre « Autoriser le micro » et le départ : l’indicateur du système reste allumé pendant l’attente de l’appel ;
- le niveau du son dans un Lieu bruyant, près des enceintes, et la durée d’une prise de quatre minutes ;
- le mode silencieux de l’iPhone et un casque Bluetooth branché pendant la prise.

Recette exécutée le 24/11/2026 sur l'application réelle (PostgreSQL), dans Chromium sans interface, avec le faux micro de Chromium (`--use-fake-device-for-media-stream`). Le Joueur 1 s'inscrit, donne son accord, puis autorise le micro (« Micro prêt »). « Je suis prêt » lance la prise (« Enregistrement en cours »). La pause de la Manche la suspend, et la reprise la relance. Après « Passer », la Manette propose « Télécharger mon Enregistrement » : un WebM d'environ 97 Ko, nommé `Metro Station - Shake It - 2026-11-24.webm`, avec « Écouter ». « Interdire les Enregistrements » retire l'option des Manettes. Rien ne déborde à 390 px. Le format MP4 de Safari, le micro réel et le téléchargement sur iOS restent à vérifier sur téléphone.

### Recharger l’Écran pendant l’appel (#144)

1. Appeler un Passage dont la Chanson correspond à un fichier audio lisible. Pendant l’appel, recharger l’Écran de salle.
2. Une fois le compteur à « 0 s », choisir de nouveau le dossier sur l’Écran. Attendre que la Console affiche « Fichier local » avec le nom du fichier.
3. Confirmer « Je suis prêt » sur la Manette et vérifier que l’Écran joue le fichier.
4. Sur un autre Passage, confirmer avant que l’Écran ait déclaré une lecture. Vérifier que les paroles défilent et que la Console affiche « Paroles seules : Écran lecteur pas prêt ». Si le chargement finit ensuite, vérifier que le fichier reste silencieux.

L’échéance de l’appel sert de repère. Tant que le Passage est appelé, l’Écran prépare le fichier et déclare le résultat de la recherche et du chargement, même si les métadonnées arrivent après l’échéance.

### Recette des suggestions et des favoris (#73)

Sur une Soirée de démonstration avec une Manche de Karaoké démarrée (voir « Recette du Passage de Karaoké »), ouvrir la Console à 1440 px et deux Manettes à 390 × 844.

1. Sur la Manette du Joueur 1, retarder de 2 s la réponse de `…/suggestions`, puis « Suggérer une Chanson » avec un titre et un artiste absents du catalogue. Pendant l'attente, le statut indique « Envoi en cours… ». « Suggestion envoyée. » n'apparaît qu'après le reçu.
2. Sur la Manette du Joueur 2, suggérer le même titre avec une autre casse et des espaces en trop. La Console n'affiche qu'un groupe, avec « 2 Joueurs » et sans pseudo. Les Manettes n'affichent aucune liste de suggestions.
3. « Retirer » vide la liste (« Aucune suggestion. »).
4. Chercher le même mot fréquent dans la Console et sur la Manette. Dans la Console, ouvrir la fiche du quatrième résultat et choisir « Ajouter aux favoris ». La Chanson passe aussitôt en tête dans la Console. Sur la Manette, la liste déjà affichée garde son ordre. Relancer la recherche pour voir la Chanson en tête.
5. Dans la Console, fermer la fiche, relancer la même recherche puis rouvrir la fiche de la Chanson favorite. Choisir « Retirer des favoris » et fermer la fiche. La Chanson reprend sa quatrième place dans la Console. Sur la Manette, la liste déjà affichée garde son ordre. Relancer la recherche pour retrouver la quatrième place.
6. Sur une Manette, ouvrir l'onglet Réseau puis envoyer trois suggestions refusées par le serveur (#211) : un titre fait d'une espace sans chasse U+200B (à coller, par exemple depuis la console avec `copy('\u200B')`), un artiste « !?… », puis un titre de 61 U+0958 (`copy('\u0958'.repeat(61))`), que NFC décompose en 122 points de code. Chacune affiche son erreur sous le champ concerné (« Retire les caractères invisibles ou de contrôle. », « Ajoute au moins une lettre ou un chiffre. », « Certains caractères comptent pour plusieurs : raccourcis ce texte à 120 caractères au plus. »), le champ est annoncé invalide et reçoit le focus, et aucune requête `…/suggestions` ne part. Saisir dans le champ efface son erreur.

La recette du 24/11/2026 dans Chromium a révélé qu'un titre long élargissait la Manette à 499 px, parce que `.bouton` reste sur une ligne. Les titres des résultats passent maintenant à la ligne, et la page tient en 390 px.

## Blind test (#178)

Les modules `modes/blindtest/` ne contiennent aucune règle de jeu : ils lisent le bloc `blindtest` (contrat de #174, ADR 0009). `logique.mjs` regroupe les calculs purs (position de l'extrait, comptes à rebours, verdict lu dans la vue, envoi espacé du brouillon) et `lecteur-extrait.mjs` le son de la salle. Le module charge `css/blindtest.css` par un unique `<link data-mode="blindtest">`. Les tests `node --test` sont dans `tools/ecrans/blindtest-*.test.mjs`.

- **Écran de salle.** Le module réserve le son de Manche (`contexte.signalerSonDeManche(true)`) dès qu'une Manche de Blind test est affichée : la Musique d'attente se tait pendant toute la Manche, Révélations comprises, et reprend au démontage, après l'arrêt de l'extrait (`signalerSonDeManche(false)`). C'est un écart avec #178, qui la rendait après chaque Révélation : l'extrait continuant pendant la Révélation, les deux sons se chevaucheraient. Rien ne joue tant que la promesse ne rend pas `true`. Le son est autorisé à la mise en route de l’Écran. L'extrait est un `<audio>` propre au module, aligné sur `lecture` (position, instant `depuisLe`, pause) selon `contexte.maintenantServeur()`. Une seule fenêtre de salle le joue : parmi les fenêtres dont le son est activé, la première qui obtient le Web Lock `croustyquizz:son:extrait-blindtest` le garde jusqu'au démontage ; les autres restent muettes, en file d'attente sur le verrou, et la suivante prend la relève dès que l'élue se ferme. Sans Web Locks (`http://` hors `localhost`), chaque fenêtre se croit seule, comme pour la Musique d'attente : deux fenêtres de salle ouvertes joueraient alors toutes les deux. Si le navigateur refuse la lecture (`NotAllowedError`), la Console recommande de relancer l’Écran avec le son autorisé. Un extrait illisible est signalé à la Console jusqu’au Morceau suivant. Une lecture interrompue par un changement de source ne déclenche pas de signal. Un Morceau sauté faute d'extrait (`morceau-saute`, ADR 0009, point 14) est annoncé pendant la préparation du suivant ; une capture ne le connaît pas et ne l'affiche pas. Pendant la Révélation, quelle qu'en soit la cause, la fenêtre qui jouait laisse l'extrait aller jusqu'à sa fin, d'où il était, pour garder l'ambiance : il suit la pause de la Manche et s'arrête au Morceau suivant. La vue ne portant plus de lecture, une salle rechargée pendant la Révélation reste muette, et un extrait fini ne repart pas. Une capture restaure l'extrait à sa position, sans rejouer d'animation ; seuls `buzz-recu`, `proposition-jugee`, `morceau-revele`, `morceau-saute` et `verdict-renverse` animent leur élément, et une capture retire l'animation en cours.
- **Manette.** Le bouton Buzz nomme la Manche et le Morceau (`envoyerBuzz`) ; il suit `peutBuzzer` et la connexion, et ne se réessaie qu'à la main, avec le même `envoiId`. Le module annonce lui-même l'envoi puis le reçu (`annoncer: false`), qui s'efface à la vue suivante. Le Joueur qui a la main voit les champs encore demandés, le compte à rebours calé sur l'échéance du serveur et « Valider ». Le brouillon part 500 ms après la dernière frappe, une requête à la fois, sans nouvel essai automatique, et jamais pendant une coupure : la saisie courante part au retour de la synchronisation. Un échec se dit près des champs, avec « Enregistrer ma saisie », qui renvoie la saisie courante avec un numéro supérieur. Après un rechargement, la saisie et la numérotation repartent de `monBrouillon`. Pendant l'envoi de « Valider » et tant que sa confirmation est inconnue, la saisie est figée : un nouvel essai repart avec le même `envoiId` et le même contenu. Quand le formulaire ou le Buzz disparaît avec le focus, le focus passe au titre. Le verdict vient de la vue publiée, jamais de l'accusé.
- **Console.** La coquille ne porte que les commandes de Soirée : le module pilote sa Manche. Sa barre propose « Pause » ou « Reprendre », « Terminer la Manche » après confirmation, puis l'action citron « Révéler le Morceau », « Morceau suivant » pendant la Révélation, ou « Finir la Manche » après le dernier Morceau. Chaque commande nomme le Morceau affiché (`etapeId`). Le module montre aussi la réponse attendue, l'état de l'extrait, qui a la main avec son temps restant, les parties trouvées et les Joueurs bloqués. En Pilotage Manuel, « Propositions » liste chaque Proposition jugée du Morceau avec le texte saisi : « Accorder » un champ faux non vide, « Refuser » un champ juste (#294, ADR 0009, point 15). Les artistes s'arbitrent un par un (#327) : sous les champs saisis, chaque artiste attendu est « trouvé » (« Refuser »), « trouvé par » un autre Joueur (sans geste) ou « non trouvé » (« Accorder », si un champ Artiste est rempli). La vue publiée apporte les points, les parties et l'annonce de la salle (« L'Animateur accorde l'artiste à Léa. »), que la Manette du Joueur concerné reprend ; le texte saisi ne quitte jamais la Console. En Pilotage Automatique, aucun geste n'est proposé. Le formulaire du programme ajoute une Manche de Blind test avec sa source Deezer (playlist ou genre), son identifiant et son nombre de Morceaux, ou sur une « Sélection composée », sans identifiant ni nombre (#295). Sa ligne du programme porte alors « Composer », qui ouvre le dialogue de `js/selection-console.mjs` : recherche dans le catalogue (20 Morceaux qui ont un extrait au plus), « Ajouter », « Monter », « Descendre », « Retirer » et « Mélanger ». Chaque geste remplace la Sélection d'un bloc ; le dialogue annonce lui-même l'envoi et le refus près de l'action (`annoncer: false`), ignore une recherche périmée et relit la Sélection après une panne réseau ou un `409 COMMANDE_PERIMEE`, sans renvoyer la commande. Aucun remplacement ne part tant que la Sélection n'a pas été lue avec succès : une recherche n'annule jamais cette lecture, et « Relire la Sélection » la redemande après un échec. Pendant un envoi, les gestes sont grisés (`aria-disabled`) sans perdre le focus, qui suit ensuite le Morceau déplacé. La Sélection n'apparaît que dans ce dialogue.

### Recette du Blind test

À faire avec l'application lancée en `dev` (`./mvnw spring-boot:run`) et l'accès au catalogue Deezer, l'Écran de salle sur un PC relié à des haut-parleurs et deux Manettes sur des téléphones du même réseau. Le Blind test ne se recette pas avec une Soirée de démonstration (`/test/identite.html`) : le Buzz de Soirée exige une Soirée enregistrée et y répond « Soirée introuvable. ».

1. Créer une Soirée en Pilotage Manuel dans `/preparer-soiree.html`, puis ouvrir sa Console. Dans « Programme », choisir « Blind test », « Playlist », un identifiant de playlist Deezer publique et 3 Morceaux, puis ajouter la Manche. Vérifier « 3 Morceaux · playlist Deezer … » dans le programme. Refaire avec un identifiant inexistant : le refus ne doit rien ajouter. Ajouter aussi une Manche « Sélection composée » : « Sélection à composer » s'affiche et « Lancer la Soirée » est refusé tant qu'elle est vide. « Composer », chercher « daft punk », ajouter deux Morceaux, en descendre un, puis « Mélanger » : la ligne du programme affiche « 2 Morceaux · Sélection composée » et l'Écran de salle n'en montre rien. Ajouter deux versions d'un même titre (« Get Lucky » et « Get Lucky (Radio Edit) ») : le refus les nomme et la Sélection ne change pas. Ouvrir « Composer » dans un second onglet, ajouter un Morceau dans le premier puis dans le second : le second annonce que la Sélection est relue et montre l'ajout du premier. Au clavier, « Descendre » sur un Morceau garde le focus sur ce Morceau. Retirer ensuite cette Manche pour la suite de la recette, ou la garder pour vérifier que ses Morceaux se jouent dans l'ordre affiché.
2. Ouvrir la Soirée, puis l’Écran installé de sa Salle, sur `localhost`. Autoriser le son et choisir un dossier qui contient `Attente` pendant la mise en route : la Musique d'attente joue. Rejoindre la Soirée avec deux téléphones par le QR code (pseudos « Léa » et « Sam »).
3. Lancer la Soirée. La Musique d'attente se tait, l'Écran de salle passe de « Le Morceau arrive… » à « Écoutez et buzzez ! » et l'extrait démarre avec le temps restant. Les deux Manettes montrent « Buzzer ».
4. Buzzer avec Léa. L'extrait se met en pause, la salle affiche « Léa a la main » avec le compte à rebours, la Manette de Léa ouvre la saisie avec le focus et celle de Sam affiche « Léa a la main ». Taper l'artiste seul, recharger la Manette de Léa en pleine saisie : la saisie, les champs demandés et le temps restant reviennent. Couper le Wi-Fi du téléphone, modifier la saisie, puis le rétablir : la saisie part au retour de la connexion.
5. Valider. La salle et les Manettes affichent « Artiste trouvé par Léa : … » ; la Manette de Léa dit « Artiste trouvé, +40 points. Le reste est faux : tu es bloqué sur ce Morceau. » et ne propose plus le Buzz. L'extrait reprend d'où il était.
6. Recharger l'Écran de salle pendant l'extrait : il reprend à la bonne position si le navigateur a autorisé le son. Le recharger pendant la saisie de Sam : l'extrait reste en pause.
7. Buzzer avec Sam et laisser passer les 20 s avec un titre juste dans la saisie : le brouillon est jugé, puis la Révélation montre titre, artiste et pochette, et l'extrait continue jusqu'à sa fin. « Morceau suivant » dans la barre du module Console mène au Morceau suivant ; mettre la Manche en pause pendant un extrait, vérifier que la salle et la Manette affichent « Pause », que « Valider » est désactivé pendant une saisie et que les champs de la saisie sont figés jusqu'à la reprise (#334) ; avec un lecteur d'écran, la Manette annonce la pause puis la reprise, et une saisie tapée juste avant la pause part au moment de la reprise.
8. Mettre en route deux Écrans de salle dans le même navigateur avant de lancer la Soirée. Une seule fenêtre joue l’extrait. Fermer celle qui joue : l’autre prend la relève si le navigateur a autorisé le son.
9. Featuring (#327) : sur un Morceau à plusieurs artistes, la Manette qui a la main montre « Artiste 1 », « Artiste 2 » et rien ne trahit le featuring ailleurs. Taper le titre et un seul artiste : la salle affiche « Artiste trouvé : Daft Punk (…) · 2 encore à trouver » sur une seule ligne, le QR code restant visible, le Joueur n'est pas bloqué, et un autre Joueur peut buzzer pour l'artiste restant, qui déclenche la Révélation.
10. Arbitrage (#294) : sur un Morceau, faire proposer à Léa le bon titre et un surnom de l'artiste que la correction refuse (« Queen B » pour Beyoncé). Dans « Propositions » de la Console, cliquer « Accorder » sur l'artiste : la Révélation part, la salle annonce « L'Animateur accorde l'artiste à Léa. », la Manette de Léa le dit et le Classement gagne 40 points. « Refuser » l'artiste : les 40 points repartent et la Révélation reste affichée. Vérifier que le texte saisi n'apparaît ni sur la salle ni sur les Manettes.
11. Après le dernier Morceau, la Manche se termine : les modules se retirent, la Musique d'attente reprend et le Classement général montre les points de Léa et Sam.

Vérifier aussi la Manette à 390 × 844, la Console à 1440 × 900 et 1024 × 768 et la salle à 1920 × 1080 : focus clavier, textes longs, contraste et mouvement réduit.

## Recette navigateur du Pilotage de démonstration (#119)

1. Ouvrir la page d’identité en profil `dev` ou `recette` avec un UUID de Soirée de démonstration neuf. Le champ « Pilotage de la Soirée » apparaît uniquement pour le rôle Animateur. Son choix par défaut est « Garder le Pilotage actuel ».
2. Choisir « Automatique » et ouvrir la Console. Vérifier que son résumé affiche « Pilotage automatique ». Rouvrir la page d’identité avec le même UUID et le choix par défaut doit conserver ce résumé.
3. Créer puis démarrer une Manche de Karaoké avec les deux requêtes de la recette #114. Revenir à la page d’identité de la même Soirée et essayer « Manuel ». Le refus « La Soirée a commencé : son Pilotage ne change plus. » doit apparaître près du formulaire, qui reste ouvert. La Console conserve « Pilotage automatique ».
4. Après redémarrage du serveur, rouvrir la Console avec le choix par défaut. Son résumé doit afficher « Pilotage manuel », y compris si la Manche est restaurée.

Vérification de #119 dans Chrome, branche lancée en local avec PostgreSQL : le champ « Pilotage de la Soirée » n'apparaît que pour l'Animateur, « Automatique » donne « Pilotage automatique » sur la Console, « Manuel » après le démarrage d'une Manche affiche le refus sans quitter la page, focus sur le champ, et la Soirée repasse en Pilotage manuel après un redémarrage du serveur.

## Recette navigateur de l’appel automatique des Passages (#120)

1. Choisir « Automatique » sur la page d’identité de l’Animateur pour une Soirée neuve. Ouvrir la Console, l’Écran de salle et les Manettes des Joueurs 1 et 2 avec le même UUID, puis créer et démarrer une Manche de Karaoké comme dans la recette #114.
2. Inscrire une Chanson depuis la première Manette. Vérifier que les trois écrans affichent aussitôt le Passage appelé et que seul le Joueur 1 peut cliquer sur « Je suis prêt ». La barre de la Console affiche « Appel automatique » à la dernière place.
3. Inscrire une Chanson différente depuis la deuxième Manette. Vérifier que le Joueur 2 attend son Tour. Désigner l’Écran de salle comme lecteur et choisir un dossier qui contient les deux fichiers audio nommés selon la recette #112.
4. Confirmer le premier Passage après la préparation de son fichier. À la fin de lecture, vérifier que le Joueur 2 est appelé, que l’Écran de salle prépare son fichier et que le Vote du public du premier Passage s’ouvre sur sa Manette. Confirmer le deuxième Passage une fois préparé et vérifier que le fichier local démarre.
5. Rejouer avec une pause pendant un Passage alors que le Joueur 2 attend. Cliquer sur « Passer » et vérifier que le Joueur 2 reste en attente jusqu’à « Reprendre ».
6. Rejouer dans une Soirée neuve en Manuel. Vérifier que « Appeler le suivant » est disponible quand la File d’attente est libre et que l’Animateur doit l’utiliser après la première inscription et après la fin du Passage.

## Recette navigateur du saut à l’échéance de l’appel (#121)

1. Reprendre les étapes 1 à 3 de la recette #120 avec deux Manettes, sans préparer de fichier audio.
2. Laisser le Joueur 1 attendre sans cliquer sur « Je suis prêt ». À zéro, vérifier que sa Manette retire le bouton et affiche « Le temps est écoulé. » si la vue d’appel est encore affichée. Si un envoi en cours reçoit `HORS_DELAI`, vérifier le détail « Le temps pour confirmer est écoulé. ». Rejouer en coupant le réseau du Joueur 1 juste après « Je suis prêt » vers vingt-huit secondes, puis en le rétablissant : « Réessayer le même envoi » apparaît, puis disparaît à zéro.
3. Vérifier que le Joueur 2 est appelé, que son décompte démarre à trente secondes et qu’aucun Vote du public ne s’ouvre. Inscrire un troisième Passage, puis laisser expirer l’appel du Joueur 2. Vérifier que le troisième Passage est appelé. Pour un dernier appel sans attente ni vote ouvert, suivre la recette #122.
4. Rejouer en mettant la Manche en pause lorsqu’il reste dix secondes à l’appel. Attendre plus de trente secondes. Vérifier que le Passage reste appelé et que « Je suis prêt » est indisponible pendant la pause. À la reprise, vérifier que le saut arrive après les dix secondes restantes.
5. Rejouer en Pilotage Manuel. À zéro, vérifier « Le temps est écoulé, tu peux encore confirmer. », puis confirmer et vérifier que le Passage démarre.

Vérification dans un navigateur à effectuer.

## Recette navigateur de la fin automatique du Karaoké (#122)

1. Ouvrir la Console, l’Écran de salle et deux Manettes dans une Soirée neuve en Pilotage Automatique, puis démarrer une Manche de Karaoké comme dans la recette #120. Vérifier qu’elle reste ouverte avec une File d’attente vide au démarrage.
2. Confirmer un premier Passage et inscrire le second pendant le chant. Retirer le second depuis la Console. Vérifier que le chant continue et que, sous « Passage courant », la Console affiche « File d'attente vide : la Manche se terminera après ce Passage et son vote. ».
3. Laisser le premier Passage se terminer, puis voter depuis la Manette du public. Vérifier que la note de la Console devient « File d'attente vide : la Manche se terminera à la clôture du vote en cours. » pendant le vote et que le Karaoké reste affiché. À la clôture du vote, vérifier que le Karaoké se retire des trois écrans comme après « Terminer la Manche », puis recharger les écrans pour vérifier leurs captures.
4. Rejouer et inscrire un Passage depuis une Manette pendant le dernier vote. Vérifier l’appel immédiat et la poursuite de la Manche à la clôture de ce vote.
5. Dans une Manche neuve, laisser expirer l’unique appel. Pendant l’appel, vérifier que la Console affiche « File d'attente vide : la Manche se terminera après ce Passage, puis son vote s'il est chanté. ». Vérifier la fin automatique sur les trois écrans. Dans une autre Manche, mettre l’unique appel en pause, cliquer sur « Passer » et vérifier que la Manche reste en pause jusqu’à « Reprendre », qui la termine.
6. Rejouer le chant et le vote en Pilotage Manuel. Vérifier l’absence de la note sur la Console et la poursuite de la Manche après la clôture du vote.

Vérification dans un navigateur à effectuer.

## Freestyle (#70)

La Console prépare la Manche dans **Programme**. Une fois synchronisé, l’Écran
de salle déclare les Instrumentales dès qu’il a un dossier choisi ou que le
son est autorisé et la Bibliothèque de base disponible.
La lecture utilise le même lecteur local et le même déblocage du son que le
Karaoké. La déclaration et les vues ne transportent que les fiches décrites
dans l’[ADR 0010](adr/0010-source-des-instrumentales-du-freestyle.md).

1. Dans le dossier de musique, crée le sous-dossier direct `Instrumentales`
   et place deux fichiers audio. Le nom du sous-dossier est reconnu sans
   tenir compte de la casse ou des accents. Nomme le premier
   `À la lueur [120 bpm].mp3`. Pour le second, tu peux placer à côté des
   fichiers un `instrumentales.json` indexé par leur nom exact.

   ```json
   {
     "Rythme de nuit.mp3": {
       "titre": "Rythme de nuit",
       "tempoBpm": 92,
       "departBeatMs": 250
     }
   }
   ```

   La fiche JSON complète ou remplace les champs déduits du nom. Sans
   renseignement, le départ du beat vaut 0 ms. L’Écran de salle mesure la
   durée de chaque fichier et écarte celui dont la durée reste inconnue.
   Ajoute un fichier plus court que la Grille retenue, introduction
   comprise : la Console doit refuser une Manche qui le sélectionne
   (`INSTRUMENTALE_TROP_COURTE`), et le tirage « Au hasard » ne le propose
   jamais.

2. Sélectionne le dossier parent à l’installation de l’Écran. Une fois la
   Soirée ouverte, vérifie les Instrumentales proposées dans la Console.
   Essaie avec un troisième fichier sans tempo exploitable et vérifie que
   sa fiche est écartée. Avec un Écran ouvert par la clé de Soirée, choisis le
   dossier pendant la mise en route. Après une confirmation inconnue ou une
   erreur 5xx, l’Écran retente deux fois avec la même clé. En cas de refus
   4xx ou d’échec des réessais, la Console indique le problème. Mets en route
   un second Écran avec la clé et le même dossier. Ce dernier devient le
   lecteur désigné et joue seul l’Instrumentale. Le premier affiche la Grille.

3. Dans la Console, sélectionne **Freestyle**, puis règle le thème, le
   schéma, la difficulté, le nombre de mesures (8, 16 ou 32) et les
   Instrumentales proposées. Utilise **Actualiser le catalogue** si le
   dossier a changé depuis l’ouverture du formulaire. Ajoute la Manche.
   Deux parcours sont possibles :

   - Avec les identités de démonstration décrites en haut de cette page,
     crée la Manche par `POST /api/test/soirees/{soireeId}/manches` avec
     le même corps que `ajouterManche`, après la déclaration du dossier,
     puis démarre-la par `POST /api/test/soirees/{soireeId}/manches/{mancheId}/demarrer`
     avec l’identité Animateur et un `Idempotency-Key`.
   - Pour vérifier le Programme de la Console, utilise une Soirée enregistrée
     et la clé de son Écran de salle. Après avoir préparé la Manche, ouvre
     la Soirée, fais rejoindre deux Joueurs, puis lance-la depuis la Console
     avec « Lancer la Soirée » (#12).

4. Inscris un Passage depuis une Manette en choisissant un titre, puis
   essaie **Au hasard** depuis une autre. En Pilotage manuel, l’Animateur
   appelle le premier Passage de la File. Depuis la Manette appelée,
   appuie sur **Je suis prêt**. Vérifie à 5 m que les temps, le mot et
   l’Interprète sont lisibles. Avec un départ à 250 ms et un tempo à
   120 BPM, le premier mot tombe au troisième temps, à 1 250 ms du fichier.
   Les mots masqués gardent leur place. Active la réduction des animations
   du système pour vérifier le repère fixe sur le temps courant.

5. Mets en pause puis reprends la Manche. Vérifie que la balle et la
   Grille se figent, que la Musique d’attente reste suspendue, et que la
   reprise recale la lecture. Coupe puis rétablis la connexion pendant un
   Passage : l’Instrumentale continue de jouer pendant la coupure, puis la
   capture la recale sur la position du serveur sans pause et sans rejouer
   l’animation d’appel. Si le fichier s’arrête avant la fin prévue, la
   dernière mesure reste affichée et la Musique d’attente ne reprend
   qu’à la fin du Passage. Vérifie aussi **Passer** avec un fichier devenu
   indisponible, le retour de la Musique d’attente après l’arrêt et le
   bouton **Retirer** d’un Passage en attente sur la Console.

6. Laisse un Passage arriver à sa fin prévue. Vote d’une autre Manette
   avec une note de 1 à 5. L’Écran de salle affiche le vote ouvert au centre
   tant qu’aucun Passage n’est en scène. Les résultats des votes précédents
   restent dans la colonne pendant leur durée d’affichage. Termine la Manche
   depuis la Console. Vérifie l’ordre du Palmarès sur la Console et sur
   l’Écran de salle, puis compare le Classement général avant et après.

7. Termine la Soirée juste après une Manche de Freestyle notée. Vérifie
   que la salle affiche le « Podium final » sans le Palmarès, et que la
   Console affiche toujours le Palmarès du Freestyle (#224).

8. **Écran de salle sans débordement (#276).** En 1280 × 720 puis en 1920 × 1080,
   pendant un Passage à plusieurs, vérifie que la page ne défile pas et que le nom de
   l’Interprète, la mesure, les quatre temps, le mot, « Ensuite : … » et le talon (QR code,
   code, adresse) restent entiers, ordre des Couplets compris dans la colonne.

Sur l'Écran de salle, le mot de chaque mesure reste affiché toute la mesure, pour qu'il
se lise à 5 m. Il s'allume sur son temps, et le mot de la mesure suivante est annoncé
dessous (« Ensuite : … »). Un mot masqué par la difficulté devient « À toi de trouver »,
et son annonce devient « … ».

Recette exécutée le 24/11/2026 sur l'application réelle (PostgreSQL), dans Chromium sans
interface, avec trois fichiers WAV synthétiques. Deux Instrumentales sont déclarées, dont
l'une par `instrumentales.json`, et le fichier sans tempo est écarté. Le parcours passe par
les deux inscriptions, dont une au hasard, l'appel, « Je suis prêt », la Grille en AABB, la
pause et la reprise, la fin prévue et le Vote. Aucun des quatre écrans ne déborde. Restent
à vérifier à l'oreille, sur le matériel du Lieu : le calage du son sur la balle et la
lisibilité à 5 m.

Les amorces thématiques et les familles de rimes proviennent du dictionnaire fourni avec le Freestyle (#69).

### Recette du Freestyle à plusieurs (#74)

Reprendre le parcours ci-dessus avec une Soirée enregistrée, la Console ouverte depuis la préparation avec la session Animateur, l’Écran de salle et les Manettes de quatre Joueurs. Trois seront Interprètes et le quatrième votera. Prendre une Instrumentale à 120 BPM, départ du beat à 250 ms, une Grille de 8 mesures et **Mesures par Couplet** à 2. Une mesure dure alors 2 s et la Grille compte quatre Couplets.

1. Dans la Console, vérifier que **Mesures par Couplet** propose 2, 4 et 8, avec 4 par défaut, puis ajouter la Manche à 2.
2. Sur la Manette du Joueur 1, vérifier que « Rapper avec (trois au plus) » liste les autres Joueurs présents, sans le Joueur 1, et qu’une quatrième case se désactive. Cocher les Joueurs 2 et 3, puis **M’inscrire**. La Console affiche « Joueur 2 n’a pas encore répondu (Passage 1) » ; l’Écran de salle ne montre aucune Invitation.
3. Sur la Manette du Joueur 2, lire « Joueur 1 t’invite à rapper. » avec l’Instrumentale, puis **Accepter**. Faire de même avec le Joueur 3. Le Joueur 1 lit « a accepté » pour chacun, et le ticket porte les trois pseudos sur les trois écrans.
4. Appeler le Passage, puis **Je suis prêt** depuis n’importe quel Interprète. Vérifier que l’Écran de salle affiche « Ordre des Couplets : … » avec les trois pseudos, que le titre nomme l’Interprète du premier Couplet et que « Couplet 1 sur 4 · mesures 1 à 2 » est lisible à 5 m. La Console montre le même ordre. Recharger l’Écran de salle : l’ordre ne change pas.
5. À 2,25 s de lecture, au début de la mesure 2, l’Écran de salle annonce « À <Interprète suivant> dans une mesure ». Sur un vrai téléphone, seule la Manette de cet Interprète vibre, une fois, et affiche « À toi dans une mesure ! » ; les deux autres Manettes ne vibrent pas. Recharger cette Manette pendant l’annonce : le texte reste, sans nouvelle vibration.
6. À 4,25 s, le titre passe au deuxième Interprète et « Couplet 2 sur 4 ». Mettre la Manche en pause entre deux annonces, attendre, reprendre : l’annonce suivante arrive avec le temps restant, recalée sur la balle. Le quatrième Couplet revient au premier Interprète de l’ordre.
7. À la fin prévue, la Manette du Joueur du public propose **Désigne le meilleur Interprète** avec un bouton par Interprète, sans note de 1 à 5. Choisir un Interprète et **Envoyer mon choix** : « Ton choix est enregistré : … ». Les Manettes des trois Interprètes affichent « Le public vote pour ton Passage. ».
8. Jouer ensuite un Passage à un seul Interprète : il n’a ni ordre ni annonce, et le public le note de 1 à 5.
9. Terminer la Manche. Le Palmarès de l’Écran de salle classe d’abord l’Interprète désigné (« 1 victoire »), puis les Passages seuls par note ; la Console garde aussi les Interprètes sans victoire, sans rang. Le Classement général ne change pas.
10. À 390 × 844, vérifier que la liste des invités, la section **Invitations** et les boutons de désignation tiennent sans déborder, et qu’un lecteur d’écran annonce « À toi dans une mesure ! » une seule fois.

Recette exécutée le 25/11/2026 sur l’application réelle (PostgreSQL), dans Chromium sans interface, à 120 BPM avec des Couplets de 2 mesures. Le Joueur 1 invite les Joueurs 2 et 3, qui acceptent. Au départ, la salle affiche l’ordre tiré au sort ; « À … dans une mesure » s’affiche une mesure avant chaque changement de Couplet, et chaque Interprète annoncé reçoit une seule vibration. Les Interprètes n’ont pas le vote ; le Joueur 4 désigne le Joueur 3, et le Palmarès affiche « 1 victoire ». L’ordre et le Couplet courant sont dans la zone latérale, pour que la Grille reste entière à 1080 px. Aucun écran ne déborde. Restent la vibration et la lecture à 5 m sur le vrai matériel.

## Transition entre Manches (#123)

En Pilotage Automatique, la fin d’une Manche ouvre une transition de quinze secondes (`croustyquizz.manche.dureeTransitionSecondes`). Les trois coquilles la rendent dans leur zone `data-zone-transition` par `js/transition.mjs`. Chaque rendu calcule le délai depuis `contexte.maintenantServeur()` et programme le suivant à la prochaine seconde du compte à rebours. La minuterie s’arrête à zéro, quand `transitionManche` redevient nul ou au départ de la page. Sur l’Écran de salle, l’annonce et le compte à rebours ouvrent la scène. Dessous, le Palmarès du Karaoké affiche jusqu’à trois Passages classés et, si nécessaire, le nombre d’autres Passages. Le Palmarès du Freestyle affiche jusqu’à trois Interprètes classés par victoires et trois Passages à un seul Interprète classés par note. En l’absence de Palmarès, la salle montre jusqu’à trois lignes du Classement général. À la fin de la Soirée, le Podium final prend la place de la transition sur la salle et le Palmarès du Karaoké s’affiche à côté si une Manche de Karaoké a été terminée. La Console affiche « Transition : Prochaine Manche : Karaoké dans 12 s » dans son panneau principal, la Manette « Prochaine Manche dans 12 s » ou « Fin de la Soirée dans 12 s ».

1. En profil `dev`, se connecter au compte du Lieu et créer dans `/preparer-soiree.html` une Soirée en Pilotage Automatique. Ouvrir sa Console depuis la préparation et ajouter deux Manches de Karaoké. Ouvrir la Soirée aux Joueurs, ouvrir l’Écran de salle depuis la préparation, puis une Manette par le QR code ou `/rejoindre.html`.
2. Lancer la Soirée. Inscrire un Passage depuis la Manette, le jouer et attendre la clôture du vote avec la File vide. Rejouer en cliquant sur « Terminer la Manche » pendant un Passage pour vérifier la transition après une intervention de l’Animateur.
3. Vérifier sur l’Écran de salle, en 1920 × 1080 : en tête « Prochaine Manche : Karaoké » et « dans 15 s », qui décompte chaque seconde ; dessous le Palmarès du Karaoké, sans aplat citron. Sur la Console : « Transition : Prochaine Manche : Karaoké dans 14 s », avec « Manche suivante » et « Terminer la Soirée » toujours disponibles. Sur la Manette, en 390 × 844 : « Prochaine Manche dans 14 s ».
4. Recharger l’Écran de salle pendant la transition : le compte à rebours reprend où il en était, sans repartir de 15.
5. À zéro, la deuxième Manche démarre seule sur les trois écrans et la transition disparaît.
6. Terminer la deuxième Manche. Les trois écrans annoncent « Fin de la Soirée » ; quinze secondes plus tard, ils affichent « Soirée terminée » sans action de l’Animateur.
7. Dans une Soirée neuve du même type, cliquer sur « Manche suivante » pendant la transition : la Manche démarre aussitôt et rien ne se passe à l’échéance. Rejouer avec « Terminer la Soirée » pendant la transition, puis pendant une Manche : aucune transition ne s’ouvre.
8. Arrêter le serveur pendant une transition et le relancer avant l’échéance : la Manche suivante démarre au terme prévu. Relancé après l’échéance, elle démarre dès le redémarrage.
9. Dans une Soirée en Pilotage Manuel, terminer une Manche : aucune transition, « Manche suivante » reste à l’Animateur.

Après un Blind test qui a attribué des Points, la salle montre trois lignes du Classement général sous l’annonce ; le Blind test demande le catalogue réel. `PilotageAutomatiqueTest` exécute ces parcours avec PostgreSQL, deux Manches factices et une Horloge factice, redémarrage compris ; `tools/ecrans/transition.test.mjs` et `vue-commune.test.mjs` couvrent le compte à rebours et les libellés.

## Photos de la salle (#72)

La Manette propose « Envoyer une photo » tant que les envois sont ouverts.
Le champ n’impose pas l’appareil photo (`accept="image/*"`, sans `capture`) :
le téléphone propose de prendre une photo ou d’en choisir une dans la
photothèque. La Manette respecte l’orientation de l’image, la réduit à 1600
pixels de côté au plus et la réencode en JPEG avant l’envoi. Ce réencodage
retire les métadonnées EXIF, dont la position GPS. Si le JPEG dépasse 1,5 Mo,
la Manette réduit de nouveau ses dimensions. Une image illisible ou trop lourde
affiche une erreur sous le champ. « Photo envoyée » confirme la réponse du
serveur. Pendant l’envoi, le champ reste focalisable mais `aria-disabled` et
n’ouvre pas le sélecteur. Après une confirmation inconnue ou un refus, choisir
de nouveau le même fichier (même nom, taille et date) renvoie le même JPEG avec
la même `Idempotency-Key` : un envoi déjà enregistré rend son reçu au lieu d’un
doublon. Seuls un autre fichier ou un succès tirent une nouvelle clé. Si
l’Animateur coupe les envois pendant un envoi déjà parti, la Manette masque le
champ sans annuler la requête et affiche sa réponse.

Le serveur borne la mémoire avant de lire le corps : `Content-Length` au-delà de
1,5 Mo refusé, quatre envois lus à la fois au plus, gardes de Soirée, de Joueur
et de file vérifiées sous le verrou avant la lecture puis de nouveau à l’ajout.
Chaque Soirée garde au plus 16 Mo de photos (en attente, acceptées et à
l’affiche) et trente photos acceptées, et toutes les Soirées 64 Mo. Une Soirée
sans commande photo ni changement d’affiche pendant douze heures perd ses
photos et ses reçus ; un réglage coupé reste coupé.

Le panneau « Photos de la salle » de la Console suit l’ordre d’arrivée. Chaque
vignette et son pseudo permettent d’accepter ou de refuser la photo. Pendant
la commande, le bouton garde le focus avec `aria-disabled`. Une fois la photo
modérée, le focus passe au même bouton de la ligne suivante, sinon de la
précédente, ou au titre du panneau quand la file est vide. L’interrupteur
« Recevoir les photos des Joueurs » garde ce libellé fixe, qui est aussi son nom accessible ;
la case indique l’état. Couper les envois masque la commande sur les Manettes
et laisse les photos déjà reçues dans leurs files. L’Écran de salle affiche les
photos dans l’ordre d’acceptation, huit secondes chacune hors Manche, dans le
cadre principal, et masque alors la note d’attente et le classement de salle.
Un début de Manche retire immédiatement la photo à l’affiche. Elle repassera
au prochain créneau. Une Manche en pause occupe la scène.

Recette sur téléphone Android et iPhone : prendre une photo et en choisir une
depuis la photothèque, puis vérifier l’orientation d’un portrait et d’un paysage.
Sur iPhone, inclure une photo au format HEIC et vérifier le message si le
navigateur ne la décode pas. Provoquer un refus et réessayer sans recharger.
Côté Console, couper puis rouvrir les envois et valider des photos dans un ordre
autre que celui de leur arrivée. Sur deux Écrans de salle, recharger l’un d’eux
au milieu d’un affichage. Vérifier la même photo et la même fin d’affichage,
puis démarrer et terminer une Manche. Vérifier le portrait et le paysage à 5 m.

Recette exécutée le 24/11/2026 sur l'application réelle (PostgreSQL), dans Chromium sans
interface : Soirée enregistrée et ouverte, deux Écrans de salle ouverts par leur clé, deux
Manettes arrivées par le code, et la Console. Une image illisible est refusée sous le champ,
puis un nouvel essai passe sans recharger. Un paysage de 3000 × 2000 et un portrait de
1200 × 1800 arrivent en 1600 × 1066 et 1066 × 1600. La photo de Sam, acceptée avant celle
de Léa, passe la première sur les deux Écrans, et un Écran rechargé retrouve la même photo.
L'affiche se vide après le dernier créneau. Couper les envois retire le champ des Manettes.
Aucun des écrans ne déborde. Restent l'orientation EXIF, le HEIC, l'appareil photo sur
téléphone et la lecture à 5 m.

## Recette du Pilotage Libre-service (#315)

1. Depuis un compte de Lieu, choisis une Salle et le Pilotage « Libre-service » pour créer une Soirée. Ouvre-la aux Joueurs, puis ouvre la Console. L’Écran installé dans la Salle affiche la Soirée.
2. Rejoins la Soirée depuis deux Manettes indépendantes de 390 × 844. Dans « La soirée », ajoute deux Manches de Karaoké. Lance la Soirée avec la première Manette et vérifie que l’Écran de salle annonce son pseudo. Vérifie l’affichage en 1920 × 1080 et 1280 × 720.
3. Inscris une Chanson depuis la première Manette. Le Passage est appelé automatiquement. Avec la deuxième Manette, ouvre la confirmation « Passer ce Passage ? », annule une fois, puis confirme. L’Écran de salle annonce le pseudo de la deuxième Manette et le Passage est clos. La Console peut mettre la Manche en pause et une Manette peut la reprendre.
4. Coupe la Musique d’attente puis relance-la depuis l’autre Manette. Vérifie la mise à jour de la Console et des deux Manettes. Le son s’autorise à l’installation. Pendant la Soirée, l’Écran de salle affiche les annonces de jeu et le crédit musical. Vérifie dans la Console l’état du son et les éventuels incidents, y compris pour un Écran ouvert par une clé de Soirée.
5. Termine la Manche après confirmation. Lance la suivante depuis l’autre Manette. La fin de la dernière Manche laisse la Soirée en cours : une Manette peut ajouter une autre Manche, et seule la Console peut terminer la Soirée.
6. Coupe temporairement la connexion d’une Manette. Les commandes de « La soirée » sont désactivées pendant la coupure et la reprise de la synchronisation. Rejoins ensuite une Soirée en Pilotage Manuel pour vérifier que le panneau n’y apparaît pas.

## Campagnes SMS (#33)

1. Dans `/inscription.html`, crée un Lieu de test. Depuis **Soirées du Lieu**, ouvre **Campagnes SMS**.
   Vérifie que le menu du compte propose aussi cette page et signale la page courante.
2. Sans Contacts, vérifie le message sur le Consentement donné depuis la Manette. Rédige un SMS
   puis clique sur **Prévisualiser**. Les compteurs évoluent pendant la saisie. L’aperçu affiche
   la mention STOP avec un lien fictif, zéro destinataire et un coût de 0,00 €. L’envoi reste désactivé.
3. Pour essayer l’envoi simulé, inscris un Contact depuis la Manette selon la recette ci-dessous.
   Ouvre à nouveau la page et rédige un SMS. L’aperçu compte un Contact. **Envoyer** ou **Programmer** ouvre une confirmation qui rappelle
   le coût, les destinataires et le créneau en heure de Paris. Annule une première fois, puis confirme.
   L’historique affiche la Campagne et ses compteurs. Une Campagne programmée garde ce statut jusqu’au créneau prévu.
4. Sur téléphone, tablette et ordinateur, vérifie que le texte long et le lien STOP passent à la ligne,
   que les commandes mesurent au moins 44 px et qu’Échap rend le focus au bouton qui a ouvert la confirmation.
5. Saisis un texte de 98 caractères avec une apostrophe typographique `’` et des caractères GSM-7
   pour le reste. Le compteur du brouillon indique trois segments avec le lien STOP d’exemple.
   Clique sur **Remplacer les caractères spéciaux** : l’apostrophe droite ramène le brouillon à un
   segment. Prévisualise à nouveau pour obtenir le nombre de segments calculé par le serveur.

Le prestataire factice simule les envois sans connexion réseau.

### Recette avec Twilio

1. Sur Render, active Twilio en recette avec le modèle d’essai par défaut, `sms_marketing_promotions`. [Configuration Render](deploiement.md#campagnes-sms-avec-twilio-en-recette-33).
2. Vérifie le numéro de Tibxla dans Twilio au format `+33 6…` (sans le `0` après `+33`), puis inscris-le comme unique Contact consentant du Lieu de test (#32).
3. Dans **Campagnes SMS**, vérifie le bandeau **Compte d’essai Twilio**. Prévisualise un texte court, vérifie que l’aperçu compte un destinataire et confirme pendant un créneau d’envoi.
4. Dans l’historique, vérifie que la Campagne se termine avec un envoi accepté. Sur le téléphone de Tibxla, constate la réception du message type et la mention d’essai.

## Contacts du Lieu (#32)

1. Crée un Lieu fictif depuis `/inscription.html`, puis prépare et ouvre une Soirée aux Joueurs.
   Dans un autre profil de navigateur, rejoins la Soirée par son code et choisis un pseudo.
2. Sur la Manette, ouvre **Recevoir les offres du Lieu par SMS**, sous la zone de jeu.
   Vérifie que la mention nomme le Lieu, explique l’usage des coordonnées, les trois ans de
   conservation et le retrait par le lien personnel inclus dans chaque SMS. Vérifie que la case est décochée et
   que le formulaire se ferme avec Échap ou le bouton de fermeture. En fin de Soirée,
   l’invitation apparaît et le formulaire reste fermé.
3. Saisis un prénom et un nom de fiction et le numéro fictif `06 39 98 00 32`.
   Tente l’inscription sans cocher la case, puis coche-la et valide. La Manette affiche
   « C'est noté. Chaque SMS du Lieu contient ton lien pour te désinscrire. »
4. Dans le menu du compte du gérant, ouvre **Contacts du Lieu**. Vérifie le numéro
   normalisé, la date et **Texte accepté**. Exporte le CSV et ouvre ensuite **Campagnes SMS**.
   Prévisualise un message et vérifie que l’aperçu compte un destinataire. Avec la session
   d’un autre Lieu, la liste et le CSV sont vides.
5. Dans un SMS composé par CroustyQuizz, ouvre le lien de la mention STOP et confirme avec
   **Me désinscrire**. Recharge la liste du gérant.
   Le Contact a disparu de la liste et du CSV et le prochain aperçu compte zéro destinataire.
   Rouvre le même lien et confirme à nouveau. La désinscription est toujours confirmée.
   `ContactsHttpTest` vérifie ce parcours avec un SMS simulé.

## Délégation (#67)

L’Animateur confie à un Joueur présent une Délégation : `FILE_ATTENTE`, `MUSIQUE_ATTENTE` ou `PHOTOS`, seuls ou ensemble (`docs/api/README.md`, « Délégation (#67) »). La Manette déléguée affiche la section « Ta Délégation » (`js/delegation-manette.mjs`), dans le menu secondaire, repliée sous son titre. Elle nomme les pouvoirs reçus et présente leurs commandes. Avec la File d’attente : « Appeler le suivant », « Passer », puis « Monter », « Descendre » et « Priorité » sur chaque Passage en attente. Avec la Musique d’attente : couper ou relancer. Avec les photos : chaque photo en attente, sa vignette, puis « Accepter » et « Refuser ». La vue fournit les droits (`peutAppeler`, `peutPasser`, `peutGererFile`). La coquille annonce l’envoi, puis le reçu ou le `detail` du refus, sans succès anticipé ni nouvel essai. Pendant un envoi, le bouton garde le focus avec `aria-disabled`. Les boutons restent ordinaires : l’action citron de la Manette reste celle du jeu. Au retrait, la section disparaît et le focus revient au bouton « Menu » s’il était dans la section. Un pouvoir retiré seul rend le focus au titre « Ta Délégation ». La Console liste les Délégations en cours dans un panneau replié sous les Joueurs, en lecture seule.

L’écran d’attribution et de retrait relève de la Console (`animateur`). Il appelle `attribuerDelegation` (`PUT /api/soirees/{soireeId}/delegations/{joueurId}`, corps `{ "pouvoirs": [...] }`) et `retirerDelegation` (`DELETE`, même route). Il lit la liste en cours dans le champ `delegations` de la vue de la Console, avec le pseudo de chaque Joueur. En attendant cet écran, la recette passe par la console de développement du navigateur de la Console.

1. En `dev` ou `recette`, se connecter au compte du Lieu, créer une Soirée Solo en Pilotage Manuel dans `/preparer-soiree.html`, ajouter un Karaoké, puis ouvrir la Soirée. Ouvrir la Console depuis la préparation. Faire arriver Alizé et Basile par `/rejoindre.html`, chacun dans son navigateur, et lancer la Soirée. Chacun inscrit une Chanson.
2. Dans la console de développement de la Console, lire l’UUID d’Alizé dans `vue.joueurs` de `GET /api/soirees/<UUID>/etat/console`. Récupérer le jeton de la session avec `const { token } = await (await fetch('/api/csrf')).json()`, puis appeler `fetch('/api/soirees/<UUID>/delegations/<joueurId>', { method: 'PUT', headers: { 'X-CSRF-TOKEN': token, 'Content-Type': 'application/json' }, body: JSON.stringify({ pouvoirs: ['FILE_ATTENTE', 'PHOTOS'] }) })`. Envoyer le même en-tête CSRF pour les mutations suivantes de la Console.
3. Ouvrir « Menu » sur la Manette d’Alizé, puis vérifier que la Manette d’Alizé affiche « Ta Délégation » et « L’Animateur t’a confié la File d’attente et les photos. », la File d’attente complète et aucune commande de Musique d’attente. La Manette de Basile ne montre rien. La Console liste « Alizé · File d’attente, Photos ».
4. Depuis la Manette d’Alizé, appeler le Passage en tête puis le passer. Vérifier que la Console et l’Écran de salle suivent. Depuis la Console, sans resynchroniser, rejouer l’appel du même Passage dans la console de développement : le serveur répond `409 COMMANDE_PERIMEE` et rien ne change.
5. Basile envoie une photo. Vérifier qu’elle apparaît chez Alizé, que « Accepter » reste indisponible jusqu’à l’affichage de la vignette, puis l’accepter.
6. Placer le focus sur un bouton de la section, puis retirer la Délégation avec `method: 'DELETE'`. La section disparaît, le focus revient au bouton « Menu » et un lecteur d’écran ne lit plus la section. Depuis la console de développement de la Manette d’Alizé, une nouvelle commande de la File d’attente reçoit `403 ACCES_REFUSE`, avec un motif affichable.
7. Terminer la Soirée et vérifier que la Console n’affiche plus de Délégation.

Le test `DelegationTempsReelTest` exécute ce parcours en HTTP et STOMP sur PostgreSQL, avec les deux pilotes et un appel concurrent ; `tools/ecrans/delegation-manette.test.mjs` couvre la section de la Manette. Restent à vérifier dans un vrai navigateur : la disposition à 390 × 844, le focus au retrait avec un lecteur d’écran, la vignette d’une vraie photo et le bandeau d’un refus.
