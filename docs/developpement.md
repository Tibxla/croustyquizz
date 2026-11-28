# Développement

Lance l’application avec `./mvnw spring-boot:run` (`.\mvnw.cmd spring-boot:run`
dans PowerShell). Docker fournit PostgreSQL. Ouvre `http://localhost:8080` sur
la machine de développement. Pour changer de port, indique par exemple
`-Dspring-boot.run.arguments=--server.port=8314`.

## Tester une télé installée

1. Inscris un Lieu depuis `/inscription.html`, puis ouvre « Salles du Lieu ».
2. Choisis « Installer l’Écran de cette Salle ». Ouvre le lien généré dans un
   onglet Chrome du profil qui servira à la télé. Choisis la Bibliothèque de base
   ou un dossier de musique. Place les morceaux de Musique d’attente dans un
   sous-dossier `Attente`.
3. Termine l’installation. Ouvre une Soirée dans cette Salle et vérifie qu’elle
   apparaît sur l’Écran, puis révoque l’accès depuis la Console. Le parcours détaillé
   est dans [la recette des écrans](ecrans.md#installer-un-écran-dans-sa-salle-314).

### Chrome en plein écran avec le son autorisé

Installe l’Écran depuis son lien dans le profil indiqué par `--user-data-dir`.
Les lancements suivants utilisent l’adresse fixe `/ecran.html` dans ce même
profil. Garde `localhost` pour tester la mémorisation d’un dossier local. Sur
une autre machine, utilise une adresse HTTPS pour bénéficier du sélecteur de
dossier et de sa mémorisation quand Chrome conserve la permission.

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

Pour l’installation ou pour placer la fenêtre sur une télé en second écran,
retire d’abord `--kiosk`. En mode d’affichage étendu, déplace la fenêtre Chrome
sur la télé, puis presse F11. Sous Windows, `Win+Maj+←` ou `Win+Maj+→` déplace
la fenêtre vers l’autre écran. Sélectionne la sortie HDMI de la télé ou
l’enceinte dans les réglages du son. Pour un démarrage automatique en mode
kiosque, configure la télé comme écran principal de ce poste.

Hors du raccourci, utilise « Activer le son » pendant l’installation si Chrome
le bloque. Après fermeture de Chrome, la politique de lecture du navigateur
s’applique à la nouvelle ouverture. La Console indique « Son bloqué » si
l’Écran doit être relancé avec le raccourci.
