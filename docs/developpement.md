# Guide de développement

Ce guide réunit ce qu'il faut pour travailler sur CroustyQuizz : installer, lancer, tester, mesurer la qualité et livrer. La présentation du projet est dans le [README](../README.md) ; les règles de branches, de commits et de relecture sont dans [`CONTRIBUTING.md`](../CONTRIBUTING.md).

## Prérequis

- **Git**.
- **Un JDK 21 ou plus récent**, par exemple [Temurin](https://adoptium.net/). Maven n'est pas nécessaire : le projet fournit son propre lanceur, `mvnw`.
- **Docker**, qui doit tourner pendant qu'on lance l'application ou les tests.
  - Linux : Docker Engine.
  - macOS : Docker Desktop.
  - Windows : Docker Desktop avec WSL 2. Dans un PowerShell ouvert en administrateur, lancer `wsl --install`, redémarrer, installer [Docker Desktop](https://www.docker.com/products/docker-desktop/) en gardant l'option « Use WSL 2 based engine », puis démarrer Docker Desktop avant de travailler.
- **Node 24**, seulement pour valider les contrats d'API et lancer les tests des écrans.

## Premier lancement

```bash
git clone https://github.com/Tibxla/croustyquizz.git
cd croustyquizz
git config core.hooksPath .githooks
./mvnw spring-boot:run
```

`git config core.hooksPath .githooks` est à faire une fois par clone : le crochet refuse les messages de commit hors du format de `CONTRIBUTING.md`.

Sous Windows, dans PowerShell, remplacer `./mvnw` par `.\mvnw.cmd`. Dans Git Bash, `./mvnw` fonctionne.

Le premier lancement télécharge Maven, les dépendances et l'image PostgreSQL : compter quelques minutes. L'application démarre ensuite sa base toute seule et répond sur http://localhost:8080. `docker compose down -v` efface la base locale pour repartir de zéro.

### Soirées de démonstration et accès temps réel

En `dev` et `recette`, seules les Soirées de démonstration, dont l'UUID est absent de la base, autorisent un abonnement STOMP anonyme au canal de salle. Le jeton d'Animateur de démonstration est réservé à ces mêmes Soirées. Pour une Soirée enregistrée, l'Écran de salle transmet sa clé de Soirée ou son jeton d'installation dans l'en-tête `Authorization` de `CONNECT`, et le Joueur transmet son jeton de reconnexion. La Console utilise la session de l'Animateur. À chaque abonnement de l'Animateur, le serveur vérifie que la Soirée appartient à son Lieu. Voir les [contrats HTTP et STOMP](api/README.md) et la [recette d'une Soirée de démonstration](ecrans.md).

### Tester l’installation de l’Écran d’une Salle

Pour changer de port, lancer par exemple `./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8314`.

1. Inscrire un Lieu depuis `/inscription.html`, puis ouvrir « Salles du Lieu ».
2. Choisir « Installer l’Écran de cette Salle » et ouvrir le lien dans le profil Chrome réservé à l’Écran. La Bibliothèque de base est sélectionnée par défaut. Pour tester l’ajout d’un dossier du Lieu, y placer des morceaux dans le sous-dossier `Attente`, puis le choisir à l’installation. Sur `localhost`, Chrome peut mémoriser le dossier et sa permission de lecture.
3. Terminer l’installation, ouvrir une Soirée dans cette Salle et vérifier qu’elle s’affiche avec la Musique d’attente et son crédit. Voir la [recette détaillée](ecrans.md#installer-un-écran-dans-sa-salle-314).

#### Chrome en plein écran avec le son autorisé

Pour ouvrir le lien d’appairage, utiliser le même `--user-data-dir`, viser le lien et retirer temporairement `--kiosk`. Après l’installation, fermer les fenêtres de ce profil, puis ouvrir l’adresse fixe `/ecran.html` avec les options ci-dessous.

**Linux**

```bash
google-chrome --user-data-dir="$HOME/.config/croustyquizz-ecran" \
  --autoplay-policy=no-user-gesture-required --kiosk http://localhost:8080/ecran.html
```

**Windows, PowerShell**

```powershell
& "$env:ProgramFiles\Google\Chrome\Application\chrome.exe" `
  "--user-data-dir=$env:LOCALAPPDATA\CroustyQuizzEcran" `
  --autoplay-policy=no-user-gesture-required --kiosk http://localhost:8080/ecran.html
```

Avec une télé en second écran, démarrer sans `--kiosk`, déplacer la fenêtre sur la télé et appuyer sur F11. Sans l’option de lecture automatique, cliquer sur « Activer le son » si Chrome le demande à l’installation. Après un redémarrage, consulter « Plus » → « Écrans des Salles » dans la Console pour vérifier le son. Pour installer l’Écran sur le poste d’un Lieu, suivre le [guide de déploiement](deploiement.md#installer-lécran-de-salle-sur-la-machine-de-la-télé).

## Tests

```bash
./mvnw verify                       # build, tests, couverture JaCoCo et alertes PMD bloquantes
./mvnw test -Dtest=NomDuTest        # un seul test
npm ci --prefix tools/api           # une fois
npm test --prefix tools/api         # contrats, exemples, confidentialité et tests des écrans
```

Les tests de bout en bout démarrent leur propre PostgreSQL jetable (Testcontainers) : Docker doit tourner. Les tests des écrans (`tools/ecrans/`, `node --test`) sont inclus dans `npm test --prefix tools/api`.

## Indicateurs de qualité

`./mvnw verify` exécute les tests, mesure leur couverture avec **JaCoCo** et analyse le code Java de production avec **PMD**. PMD applique les catégories **Error Prone** et **Best Practices** ; une alerte fait échouer le build. Aucun seuil de couverture n'est imposé à ce stade.

Pour consulter les résultats localement :

- `target/site/jacoco/index.html` : couverture des lignes et des branches du code Java de production.
- `target/site/pmd.html` : alertes PMD, avec leurs fichiers et leurs règles.
- `python3 tools/mesures-qualite.py` : synthèse JSON et badges SVG dans `target/qualite/`, calculés à partir des rapports XML.

La CI conserve les rapports et les résultats de tests comme artefacts téléchargeables depuis chaque exécution. Après un build réussi sur `develop` ou `main`, elle publie les badges et le commit analysé sur la branche [`mesures-qualite`](https://github.com/Tibxla/croustyquizz/tree/mesures-qualite). Les badges du README reflètent le **dernier build réussi de `develop`** : le badge CI montre un échec plus récent. Le badge de version reflète le `pom.xml`.

La couverture porte sur le code existant, pas sur les fonctionnalités encore à développer. Un résultat PMD sans alerte indique l'absence de problèmes détectés par les règles configurées ; il ne garantit pas l'absence de bugs.

## Livrer et déployer

- La CI redéploie la **recette** (https://croustyquizz-recette.onrender.com) après chaque fusion sur `develop`.
- Un tag `vX.Y.Z` sur `main` déclenche les vérifications, la publication de l'image sur GHCR, la création d'une GitHub Release avec le JAR exécutable et le déploiement de la **production** (https://croustyquizz-prod.onrender.com).
- Sur le serveur de démo, `tools/demo.sh demarrer` et `tools/demo.sh arreter` lancent l'application le temps d'une séance seulement.

La [procédure de déploiement](deploiement.md) décrit l'installation, les variables d'environnement, la sécurité, l'accès HTTPS, le plan de secours et le passage chez un autre hébergeur.

## Dossiers de rendu

Les dossiers demandés par le cours sont dans les sous-dossiers de `doc/`. Pour régénérer un PDF, installer [Pandoc](https://pandoc.org/installing.html) et Chrome ou Chromium, puis lancer depuis la racine :

```bash
python3 tools/generer-dossier.py          # Rendu 1, quatre pages
python3 tools/generer-dossier.py rendu-2  # Rendu 2, sans limite de pages
python3 tools/generer-dossier.py rendu-3  # Rendu 3, sans limite de pages
python3 tools/generer-dossier.py rendu-final
```

Le script produit le PDF à partir du Markdown et de `tools/dossier-lancement.css` (plus `tools/dossier-continu.css` à partir du Rendu 2). Le HTML intermédiaire est généré dans `target/`, ignoré par Git. Si nécessaire, définir `CHROME_BIN` avec le chemin du navigateur. Vérifier la mise en page après chaque modification (quatre pages pour le Rendu 1).
