# Déployer la démo

L'application et PostgreSQL tournent sur le serveur de Tibxla avec Docker Compose,
**seulement pendant une séance de test ou une démo** : `tools/demo.sh` les démarre
et les arrête, rien ne redémarre seul avec la machine. Pendant une démo, Tailscale
Funnel donne une adresse HTTPS publique aux Manettes, à la Console d'animation et à
l'Écran de salle. PostgreSQL ne publie aucun port.

## Les environnements

| Environnement | Où | Version | Base |
|---|---|---|---|
| Développement | la machine de chacun, `./mvnw spring-boot:run` | la branche de travail | PostgreSQL de `compose.yaml` |
| Recette | Render, https://croustyquizz-recette.onrender.com | `develop`, redéployée après chaque fusion | Neon, projet `croustyquizz-recette` |
| Production | Render, https://croustyquizz-prod.onrender.com (créée au jalon `v0.1.0`) | chaque livraison `vX.Y.Z` de `main` | Neon, projet `croustyquizz-prod` |
| Démo de secours | serveur de Tibxla, `tools/demo.sh`, à la demande | `main` ou `vX.Y.Z` | PostgreSQL de `compose.prod.yaml` |

Aucun ne partage de base avec un autre. La démo de secours ne sert que si la production
Render ne tient pas une Soirée (test de charge à faire avant la démo notée). La suite de ce
document la décrit ; la recette et la production ont leur section, plus bas.

## Prérequis

- Un serveur Linux x86_64 allumé pendant la Soirée, avec une connexion Internet.
- Docker Engine et le plugin Docker Compose, accessibles au compte de Tibxla.
- Tailscale installé et connecté au compte de Tibxla. Activer MagicDNS, HTTPS et
  l'autorisation Funnel dans le réseau Tailscale selon la
  [documentation Tailscale](https://tailscale.com/kb/1223/funnel).
- Git pour récupérer les fichiers du dépôt. Aucun JDK ni Maven n'est nécessaire
  sur le serveur : l'image contient l'application prête à lancer.
- Une image disponible dans `ghcr.io/tibxla/croustyquizz`. Après la première
  publication, Tibxla doit rendre le paquet GHCR public dans les paramètres du
  paquet GitHub pour permettre le téléchargement sans authentification.

## Livraison depuis GitHub

Le workflow `livraison.yml` relance `./mvnw -B verify` avec Java 21. Il publie
ensuite l'image sur GHCR : `main` pour un push sur `main`, `X.Y.Z` et `latest`
pour un tag `vX.Y.Z`. Les tests avec Testcontainers tournent sur le runner GitHub,
avant la construction de l'image. Le Dockerfile compile sans exécuter les tests.

Le tag doit viser un commit présent sur `main`, conformément à `CONTRIBUTING.md`.
Les jalons prévus sont `v0.1.0`, `v0.2.0` et `v1.0.0`. Après la publication de
l'image d'un tag, le workflow crée une GitHub Release avec les notes générées et
le JAR exécutable vérifié. Le nom du JAR conserve la version du `pom.xml`.
Le workflow utilise `GITHUB_TOKEN`, sans secret de registre supplémentaire.

Un lancement manuel depuis GitHub Actions suit les mêmes règles : sur `main`,
il publie l'image `main` ; sur un tag valide, il publie l'image et la release ;
sur une autre branche, il lance seulement les vérifications.
Le workflow ne se connecte pas au serveur. Tibxla choisit quand y installer une
version après une livraison réussie.

## Première installation

Sur le serveur, récupérer les fichiers puis préparer les variables :

```bash
git clone https://github.com/Tibxla/croustyquizz.git
cd croustyquizz
git switch main
cp .env.example .env
chmod 600 .env
```

Dans `.env`, renseigner `POSTGRES_PASSWORD` avec un mot de passe long et unique.
Conserver `POSTGRES_DB` et `POSTGRES_USER`, ou choisir leurs valeurs avant le
premier démarrage. Inscrire la version choisie, sans `v`, dans
`CROUSTYQUIZZ_VERSION`, par exemple `0.1.0` une fois cette livraison disponible.
Renseigner `CROUSTYQUIZZ_CONTACTS_ADRESSE_PUBLIQUE` avec l’adresse HTTPS publique
de CroustyQuizz (Tailscale Funnel ou proxy, chemin de contexte compris). Les liens
de désinscription inclus dans les SMS utilisent cette adresse. Sur Render,
`RENDER_EXTERNAL_URL` fournit la valeur par défaut. Hors du profil `dev`, une
adresse de boucle locale comme `localhost`, `127.0.0.1` ou `[::1]` bloque le démarrage.
Le fichier `.env` reste sur le serveur et n'est jamais ajouté à Git.
Changer ces variables après l'initialisation ne change pas les identifiants de
la base déjà stockée dans le volume.

Démarrer ensuite avec `tools/demo.sh demarrer` (section suivante). L'application
attend que PostgreSQL soit sain. Flyway applique les migrations au démarrage,
puis Hibernate vérifie le schéma. Le volume nommé `donnees-postgres` conserve la
base lors du remplacement des conteneurs. PostgreSQL 18 utilise le montage
`/var/lib/postgresql`, comme décrit dans la
[documentation Docker](https://docs.docker.com/guides/postgresql/immediate-setup-and-data-persistence/).

Le profil `prod` reçoit la connexion via `SPRING_DATASOURCE_URL`,
`SPRING_DATASOURCE_USERNAME` et `SPRING_DATASOURCE_PASSWORD`, renseignées par
Compose. Il désactive le support Docker Compose de Spring. Le plugin Maven de
Spring Boot exclut aussi cette dépendance du JAR exécutable
([documentation Spring Boot](https://docs.spring.io/spring-boot/maven-plugin/packaging.html)).
Le profil `dev` n'est pas actif.

## Démarrer et arrêter une séance

Depuis le dossier du dépôt sur le serveur, avec la version choisie dans `.env`
(`CROUSTYQUIZZ_VERSION`, sans `v`) :

```bash
tools/demo.sh demarrer   # télécharge l'image si besoin, démarre, attend la réponse HTTP
tools/demo.sh etat       # conteneurs et exposition en cours
tools/demo.sh arreter    # ferme l'adresse publique, arrête les conteneurs
```

`demarrer` affiche `CroustyQuizz répond sur http://127.0.0.1:8080/` quand la page
d'accueil répond. Sans réseau, il démarre avec l'image déjà présente sur la machine.
`arreter` garde la base dans son volume : la séance suivante la retrouve. Les
conteneurs sont relancés après un plantage pendant la séance (trois fois au plus),
jamais au démarrage de la machine.

Pour les tests de l'équipe sans exposition à Internet, partager le port local sur le
réseau Tailscale seulement (les camarades invités sur le réseau de Tibxla) :
`tailscale serve --bg --https=8443 8080`, puis `tailscale serve --https=8443 off`.

Pour changer de version : sauvegarder la base, modifier `CROUSTYQUIZZ_VERSION` dans
`.env`, puis `tools/demo.sh arreter` et `tools/demo.sh demarrer`. Choisir une version
numérotée pour une démonstration, afin de pouvoir la retrouver.

Flyway applique les migrations hors ordre dans tous les profils (`CONTRIBUTING.md`,
« Base de données ») : une migration plus ancienne que la dernière appliquée, arrivée
par une branche fusionnée plus tard, est appliquée au démarrage. Si Flyway refuse quand
même de démarrer (migration modifiée après sa fusion, base abîmée), conserver les logs
(`docker compose -f compose.prod.yaml logs app`) et faire corriger la migration avant
de poursuivre.

## Exposer en HTTPS le temps d'une démo

L'adresse publique s'ouvre seulement pendant une démo, et seulement quand ces
conditions sont remplies (issue #4) :

1. la Console d'animation est protégée par un compte (#5) ;
2. les routes `/api/test/` du prototype temps réel sont coupées en profil `prod` ;
3. le Buzz, les Réponses et l'accès à une Soirée ont une limite de requêtes ;
4. la connexion de l'Animateur est limitée par e-mail normalisé et par adresse IP,
   et l'inscription par adresse IP (#238).

Vérifier les limites par adresse derrière Funnel avant la première démo publique
(section « Limite de requêtes »).

Tant qu'elles ne le sont pas, `tools/demo.sh demarrer --public` refuse d'ouvrir
l'adresse. Une fois vérifiées, écrire `CROUSTYQUIZZ_PUBLIC=autorise` dans `.env`, puis :

```bash
tools/demo.sh demarrer --public   # tailscale funnel --bg --https=443 8080
tools/demo.sh arreter             # à la fin de la démo, toujours
```

Funnel termine le HTTPS et relaie les requêtes vers le port local 8080 ; l'adresse
IP du serveur n'est pas publiée et aucun port n'est ouvert sur la box. `arreter`
ferme uniquement l'entrée HTTPS de CroustyQuizz (`--https=443 off`) : les autres
services de `tailscale serve` restent en place. Ne jamais utiliser
`tailscale funnel reset`, qui les effacerait.

Sur un téléphone, couper le Wi-Fi et ouvrir l'adresse en 4G, sans Tailscale sur le
téléphone. Vérifier le certificat HTTPS et la page d'accueil. Quand le parcours
métier est disponible, créer une Soirée depuis la Console d'animation, ouvrir sa
Manette par le QR code et vérifier une mise à jour sur l'Écran de salle. Un essai
local seul ne valide pas l'acceptation de l'issue #4.

## Sécurité du serveur

`compose.prod.yaml` limite ce qu'une faille de l'application pourrait faire sur la
machine de Tibxla :

- l'application tourne sous un utilisateur sans droits (UID 10001), sur un système de
  fichiers en lecture seule, sans aucune capacité Linux ni gain de privilèges ;
- elle n'a accès à aucun dossier de la machine ; seule la base a un volume, le sien ;
- mémoire, processeur et nombre de processus sont plafonnés (1 Go et 2 processeurs
  pour l'application, 512 Mo pour la base) : une séance ne peut pas étouffer les
  autres services ;
- la base est sur un réseau interne sans accès sortant, joignable par l'application seule ;
- l'application n'écoute que sur `127.0.0.1` ; les journaux sont limités à 30 Mo par
  conteneur.

Vérifié le 10/11 sur une installation d'essai : écriture refusée dans `/app`, UID
10001, base sans accès à Internet. Le secret de la base reste dans `.env`
(`chmod 600`), jamais dans Git.

## Limite de requêtes

`LimiteDeRequetes` (package `tempsreel`) protège le Buzz, les Réponses, l'accès à une
Soirée (#4), la connexion et l'inscription de l'Animateur (#238) et l'inscription
comme Contact du Lieu (#32). Chaque seuil a un seau à jetons par clé dans la mémoire
de l'instance. Un seau accepte une rafale, puis regagne un jeton à chaque
intervalle. Au-delà, le serveur répond `429 TROP_DE_REQUETES` avec `Retry-After`, sans
reçu ni mutation métier. La Manette affiche le message sans réessayer automatiquement.

| Route | Clé | Rafale | Puis | Pourquoi |
|---|---|---|---|---|
| Buzz | jeton du Joueur | 10 | 1 toutes les 200 ms | La Manette attend la réponse avant un nouveau Buzz ; un doigt ne tient pas 5 Buzz par seconde. |
| Brouillon, Proposition, Vote, Réponse du Quiz | jeton, avec un seau par action | 20 | 1 toutes les 100 ms | La note et la désignation partagent le seau du Vote. Le brouillon du Blind test part au plus toutes les 500 ms pendant la saisie. |
| Arrivée par code, codes inconnus | adresse IP | 20 | 1 toutes les 3 s | Seuls les `404 CODE_ACCES_INVALIDE` comptent, une fois la réponse connue : au-delà, le `404` devient `429`. Le bon code n'est jamais refusé par ce seau. |
| Arrivée par code, toutes | adresse IP | 120 | 1 toutes les 3 s | Deux salles de 60 Joueurs derrière le même Wi-Fi arrivent d'un coup ; les retardataires passent ensuite à 20 par minute, et un script qui crée des Joueurs en boucle est freiné. C'est aussi ce seuil qui borne un script qui cherche un code : à 20 essais par minute parmi 32⁶ codes (10⁹), une adresse mettrait en moyenne une dizaine d'années à tomber sur l'une de dix Soirées ouvertes. |
| Accès de l'Écran de salle | adresse IP | 10 | 1 toutes les 6 s | L'Animateur ouvre un ou deux Écrans par Soirée. |
| QR code | clé d'Écran | 10 | 1 par seconde | L'Écran ne le charge qu'au changement de code. |
| Connexion de l'Animateur | adresse IP | 20 | 1 toutes les 3 s | Borne les calculs BCrypt depuis un réseau, même si les e-mails changent à chaque essai. |
| Connexion de l'Animateur, échecs d'identification | couple e-mail normalisé et adresse IP | 5 | 1 toutes les 30 s | Les échecs depuis un réseau laissent les essais des autres réseaux disponibles. |
| Inscription de l'Animateur | adresse IP | 20 | 1 toutes les 30 s | Accueille plusieurs Animateurs derrière le même NAT et freine la création en série de comptes. |
| Inscription comme Contact du Lieu | adresse IP, toutes Soirées confondues | 60 | 1 toutes les 6 s | Permet aux Joueurs d'une salle de s'inscrire en même temps sur le même réseau. |

Le seuil des codes est plus large que 10 par minute : dans un lieu, tous les téléphones
sur le Wi-Fi sortent par la même adresse IP, et une salle de 60 se trompe de code plus
d'une fois. Pour la même raison, une arrivée réussie ou refusée pour son pseudo ne
consomme aucun essai de code : `BuzzDeSoireeHttpTest` fait arriver puis buzzer 60
Manettes depuis la même adresse, avec la limite active, et `LimiteDeRequetesHttpTest` en
fait arriver 60 en même temps. Le seau des codes n'est pris qu'après un `404` : un code
qui mène à une Soirée ouverte passe toujours, même quand un voisin du même Wi-Fi a épuisé
les essais du réseau. Comme le bon code n'est jamais refusé, un `429` sur un code faux
n'apprend rien de plus qu'un `404` à un script : c'est la limite de toutes les arrivées qui
le freine. Une requête sans jeton compte
sur son adresse IP. Une adresse IPv6 compte par bloc de 64 bits, qu'un abonné reçoit en
entier. Les seaux redevenus pleins sont oubliés une fois par minute. Chaque seuil a sa
propre table, plafonnée à 20 000 clés : des jetons inventés ne remplissent que la table de
leur route, et les arrivées ne comptent que des adresses. Au plafond, une nouvelle clé
passe sans être comptée, sauf un code inconnu, qui reçoit `429` ; le journal l'avertit.
Remplir la table des arrivées demande donc 20 000 adresses réelles : contre un tel
attaquant, une limite par adresse ne peut rien de toute façon.

**Adresse IP derrière un relais.** Le filtre lit `request.getRemoteAddr()`, jamais
`X-Forwarded-For` lui-même. Avec `server.forward-headers-strategy: native`, Tomcat y
place l'adresse du client tirée de `X-Forwarded-For`, mais seulement si la connexion
vient d'un relais d'adresse locale ou privée (`127.0.0.0/8`, `10.0.0.0/8`,
`172.16.0.0/12`, `192.168.0.0/16`, `100.64.0.0/10`…). Il parcourt l'en-tête de droite à
gauche et s'arrête à la première adresse publique : un client qui envoie son propre
`X-Forwarded-For` ne choisit donc pas sa clé, puisque le relais ajoute l'adresse réelle
à droite. Sur le serveur de Tibxla, Funnel relaie vers `127.0.0.1:8080` et le conteneur
voit la passerelle Docker (`172.x`), toutes deux de confiance. Chez Render, rien ne montre
encore que le relais arrive par une adresse privée ni qu'il n'y a qu'un saut : à vérifier
sur la recette comme ci-dessous. Si un relais public s'intercale (un CDN), ajouter ses
plages dans `server.tomcat.remoteip.trusted-proxies`.

À vérifier sur la recette, publique elle aussi, dès la fusion dans `develop`, puis avant
la première démo publique : si le relais
n'envoyait pas `X-Forwarded-For`, tous les téléphones auraient la même clé : toutes les
arrivées du service partageraient 120 arrivées puis 1 toutes les 3 s, et 20 codes faux par
minute suffiraient à faire refuser tous les codes faux suivants. Le seau des codes regagne un essai
toutes les 3 s, à peu près le temps de taper un code à la main : les essais doivent
partir en rafale. Depuis un téléphone en 4G en partage de connexion, ou depuis un
ordinateur qui l'utilise, envoyer 25 codes faux d'un coup :

```bash
for i in $(seq 25); do
  curl -s -o /dev/null -w '%{http_code}\n' -X POST https://croustyquizz-recette.onrender.com/api/soirees/rejoindre \
    -H 'Content-Type: application/json' -d '{"codeAcces":"ZZZZZZ","pseudo":"Essai"}'
done | sort | uniq -c
```

Le résultat doit compter une vingtaine de `404`, et des `429` pour le reste. Sur la page
d'arrivée, un code faux tapé aussitôt depuis ce réseau affiche « Trop de requêtes en peu de
temps. Réessaie dans 3 secondes. » (ou moins) sous le formulaire. Le journal (`docker compose -f compose.prod.yaml logs app`, ou les
journaux Render) doit montrer `Limite de requêtes atteinte : codes-inconnus pour
ip:<adresse du téléphone>`, et non une adresse privée. Le bon code, tapé depuis ce même
réseau, doit encore faire rejoindre, et un second téléphone, sur une autre connexion,
aussi.

**Régler.** Les seuils sont dans `application.yaml`, sous `croustyquizz.limites`, et se
remplacent par des variables d'environnement : `CROUSTYQUIZZ_LIMITES_BUZZ_RAFALE=20`,
`CROUSTYQUIZZ_LIMITES_CODESINCONNUS_INTERVALLE=5s`, `CROUSTYQUIZZ_LIMITES_PLAFONDCLES`…
(une durée s'écrit `200ms`, `3s` ou `1m`). Chez Render, les ajouter aux variables du
service. Pour couper la limite pendant une démo qu'elle gênerait, écrire
`CROUSTYQUIZZ_LIMITES_ACTIF=false` dans `.env`, que `compose.prod.yaml` transmet, puis
`tools/demo.sh arreter` et `tools/demo.sh demarrer` ; ne jamais garder l'adresse
publique ouverte ainsi après la démo.

## Sauvegarder et restaurer la base

Avant chaque changement de version, créer une sauvegarde avec `pg_dump` au
format personnalisé. Utiliser un nom de fichier différent à chaque sauvegarde :

```bash
mkdir -p ../sauvegardes-croustyquizz
chmod 700 ../sauvegardes-croustyquizz
docker compose -f compose.prod.yaml exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > ../sauvegardes-croustyquizz/avant-livraison.dump
```

Vérifier que la commande réussit et que le fichier n'est pas vide. Conserver une
copie hors du serveur, avec un accès limité. Le dossier de sauvegardes est à côté
du clone Git pour éviter de le versionner.

Pour restaurer la base, arrêter l'application afin de suspendre les écritures.
La restauration remplace le contenu de la base par celui de la sauvegarde :

```bash
docker compose -f compose.prod.yaml stop app
docker compose -f compose.prod.yaml exec -T postgres sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists --no-owner --single-transaction --exit-on-error' < ../sauvegardes-croustyquizz/avant-livraison.dump
# Continuer seulement si pg_restore a réussi et si la version dans .env convient.
docker compose -f compose.prod.yaml up -d app
```

Ne jamais supprimer le volume pour une mise à jour. Un `down -v` effacerait la base.

## Revenir à la version précédente

Remettre le numéro précédent dans `CROUSTYQUIZZ_VERSION` (`.env`), puis
`tools/demo.sh arreter` et `tools/demo.sh demarrer`, qui attend de nouveau la
réponse HTTP. Par exemple, pour revenir de `0.2.0` à `0.1.0`, écrire `0.1.0`.

Une ancienne image ne remet pas la base dans son ancien état. Si les migrations
de la nouvelle version sont incompatibles avec l'ancienne, arrêter l'application,
restaurer la sauvegarde prise avant la livraison, puis relancer l'ancienne version.
Les données saisies depuis la sauvegarde seront perdues.

## Plan de secours : portable en partage de connexion

Avant la démonstration, préparer un portable x86_64 avec Docker, Compose et
Tailscale, les fichiers du dépôt et son propre `.env`. Télécharger la même image
numérotée et `postgres:18` à l'avance avec la commande `pull`. Préparer une copie
de la sauvegarde si les données de démonstration doivent être reprises.

Si le serveur ou son accès Internet tombe, connecter le portable au partage de
connexion d'un téléphone. Lancer Compose sur le portable avec la version prévue,
restaurer la sauvegarde si nécessaire, puis vérifier la réponse HTTP locale.
Ouvrir l'adresse publique avec `tools/demo.sh demarrer --public` sur ce portable. Son adresse publique sera
différente : transmettre la nouvelle adresse aux Joueurs et régénérer les QR codes
utilisés pour accéder aux Manettes. Refaire le test avec un autre téléphone en
4G, Wi-Fi coupé, avant de reprendre la Soirée.

Sans sauvegarde, la base du portable est vierge. Ce secours ne conserve pas les
connexions ni la Soirée en cours : l'Animateur doit préparer une nouvelle Soirée.
Essayer ce parcours avant le jour de la démonstration.

## Recette et production sur Render et Neon

La recette fait tourner `develop`, et la production chaque livraison de `main`, hors du
serveur de Tibxla : l'équipe et les Joueurs y accèdent depuis leur téléphone sans rien
installer : l'application chez Render (offre gratuite,
Francfort), la base chez Neon (PostgreSQL 18, Francfort). Les deux comptes appartiennent
à l'organisation « Croustyquizz » ; y inviter les camarades pour qu'ils voient les journaux.

- **Adresse** : https://croustyquizz-recette.onrender.com, publique. N'y mettre que des
  données fictives.
- **Déploiement** : après chaque fusion dans `develop`, une fois le build et les contrats
  verts, le job « Déployer la recette » de la CI appelle le *deploy hook* de Render (secret
  GitHub `RENDER_DEPLOY_HOOK_RECETTE`) pour ce commit précis ; Render construit l'image
  depuis le `Dockerfile`. Rien à lancer à la main. Render n'a aucun accès au compte GitHub :
  le déploiement automatique de Render est coupé, seule la CI déclenche.
- **Veille** : le service s'endort après 15 minutes sans requête HTTP ni message WebSocket ;
  la visite suivante le réveille en une à deux minutes (démarrage de Spring Boot mesuré à
  86 s sur l'instance gratuite). Pendant une séance, les battements
  STOMP des Manettes le gardent éveillé. La base Neon s'endort après 5 minutes sans connexion
  et se réveille en moins d'une seconde.
- **Limites gratuites** : 512 Mo de mémoire et un CPU partagé, 750 heures par mois chez
  Render ; Render peut redémarrer le service à tout moment, et la dernière vue publiée
  repart alors de la capture de repli (ADR 0004). Neon : 1 Go et 100 heures de calcul par mois.
- **Configuration** : variables du service Render, jamais dans le dépôt :
  `SPRING_PROFILES_ACTIVE=prod,recette` (la production prend `prod` seul : le profil
  `recette` ouvre les pages de test `/test/manette.html` et `/test/ecran.html`), `SPRING_DATASOURCE_URL`
  (`jdbc:postgresql://<hôte Neon>/croustyquizz?sslmode=require`, connexion directe et non
  le « pooler », pour Flyway), `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`,
  `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75 -XX:+UseSerialGC`. Render fournit `PORT`.
- **Repartir d'une base vide** : dans Neon, réinitialiser la branche `main` du projet
  `croustyquizz-recette`, puis redéployer ; Flyway recrée le schéma au démarrage.

La **production** suit le même modèle, avec ses propres service et base : le service
Render `croustyquizz-prod` construit la branche `main`, avec le projet Neon
`croustyquizz-prod` et ses propres identifiants. Le job « Déployer la production » de
`livraison.yml` appelle son *deploy hook* (secret `RENDER_DEPLOY_HOOK_PRODUCTION`) pour le
commit tagué, après la publication de la release. Tant que le secret n'existe pas, le job
le signale sans échouer. Le service et la base sont créés au jalon `v0.1.0`, quand `main`
reçoit sa première version. Ne jamais réinitialiser la base de production : la sauvegarder
avant chaque livraison (Neon garde aussi un historique de restauration).

### Campagnes SMS avec Twilio en recette (#33)

Dans l’onglet **Environment** du service Render `croustyquizz-recette`, ajoute les variables suivantes
pour la [recette Twilio](ecrans.md#recette-avec-twilio). Garde la production en mode simulé.

| Variable Render | Valeur |
|---|---|
| `CROUSTYQUIZZ_CAMPAGNES_PRESTATAIRE` | `twilio` |
| `TWILIO_ACCOUNT_SID` | SID du compte affiché dans la Console Twilio |
| `TWILIO_AUTH_TOKEN` | Jeton d’authentification du compte Twilio |
| `TWILIO_NUMERO_EXPEDITEUR` | Numéro d’essai SMS attribué par Twilio, au format international avec `+` |
| `TWILIO_MODELE_ESSAI` | Facultatif. Par défaut, `sms_marketing_promotions`. |

Enregistre les variables et redéploie la recette. Les trois valeurs Twilio requises alimentent
`croustyquizz.campagnes.twilio.account-sid`, `croustyquizz.campagnes.twilio.auth-token` et
`croustyquizz.campagnes.twilio.numero-expediteur`. Les envois restent simulés si une de ces
valeurs est absente ou vide, ou si le prestataire n’est pas réglé sur `twilio`.

Le réglage `TWILIO_MODELE_ESSAI` alimente `croustyquizz.campagnes.twilio.modele-essai`.
Omettre la variable active le modèle par défaut. Une valeur explicitement vide active l’envoi
du texte composé, prévu pour un éventuel compte payant. Les modèles d’essai sont
`sms_2fa`, `sms_appointment_reminders`, `sms_order_confirmation`, `sms_delivery_updates`,
`sms_customer_support`, `sms_marketing_promotions`, `sms_event_notifications`,
`sms_account_alerts`, `sms_feedback_surveys` et `sms_internal_alerts`.
[Modèles SMS de l’essai Twilio](https://www.twilio.com/docs/usage/trials/try-out-sms#send-an-sms).

Après la démo, retire les variables Twilio et le réglage du prestataire de la recette, puis redéploie.
L’[ADR 0013](adr/0013-prestataire-sms.md) détaille les limites du compte d’essai.

## Changer d'hébergeur

Rien dans l'image ne dépend du serveur de Tibxla ni de Tailscale : `compose.prod.yaml`,
`tools/demo.sh` et Funnel ne sont qu'une façon de la lancer. Un hébergeur de
conteneurs (Render, Koyeb, Cloud Run…) peut prendre la même image s'il fournit :

| Besoin | Valeur |
|---|---|
| Image | `ghcr.io/tibxla/croustyquizz:<version>`, publiée à chaque tag |
| Port | `PORT` si l'hébergeur l'impose, 8080 sinon |
| Configuration | `SPRING_PROFILES_ACTIVE=prod`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` |
| Base | PostgreSQL 18 ; Flyway crée le schéma au premier démarrage |
| Réseau | HTTPS et WebSocket (STOMP) pendant toute la Soirée |
| Instances | une seule, qui reste éveillée pendant la Soirée : les Révisions et la dernière Vue synchronisée sont en mémoire (ADR 0004) |

Vercel et Netlify ne conviennent pas : ils ne font tourner ni conteneur ni JVM, et
ne gardent pas de connexion WebSocket ouverte. Pour migrer les données, utiliser la
sauvegarde `pg_dump` ci-dessus et la restaurer sur la nouvelle base.

## Installer l’Écran de salle sur la machine de la télé

Dans la Console, ouvre « Écrans des Salles », puis « Installer l’Écran de cette
Salle ». La page « Salles du Lieu » propose la même action. Le lien est valable
15 minutes et sert une seule fois. Ouvre-le dans Chrome sur la machine reliée à
la télé. Le profil Chrome de l’Écran conserve son accès pour les Soirées
suivantes.

L’Écran utilise la Bibliothèque de base et peut y ajouter un dossier du Lieu
choisi pendant l’installation. Si Chrome ne peut plus lire le dossier au
prochain lancement, la Bibliothèque de base suffit. Un nouvel appairage
permet de changer le dossier. Le dernier état du lecteur est visible dans
la Console et sur la page « Salles du Lieu ».

Crée un raccourci pour chaque profil d’Écran à partir des
[commandes Chrome](developpement.md#chrome-en-plein-écran-avec-le-son-autorisé).
Remplace `http://localhost:8080` par l’origine HTTPS de ton Lieu.

Sur un PC relié à une télé en second écran, règle l’affichage sur « Étendre ».
Sous Windows, `Win+Maj+←` ou `Win+Maj+→` déplace la fenêtre vers l’autre
écran. Choisis la sortie audio HDMI ou l’enceinte dans les réglages système.
Pour un démarrage sans intervention en mode kiosque, place la télé en écran
principal.

En cas de changement de machine, « Révoquer l’Écran » coupe l’accès depuis
la Console. Installe ensuite l’Écran dans le profil Chrome de la nouvelle
machine.
