# Assistant de l'Animateur (serveur MCP)

L'Assistant de l'Animateur (Claude, ChatGPT ou tout client MCP) prépare des Soirées pour un Lieu : CroustyQuizz
expose un serveur MCP, l'Assistant rédige, CroustyQuizz vérifie et range avec les règles de la Console (ADR 0002).
Son périmètre est fixé par l'ADR 0016 : il agit pour le Lieu de sa Clé, ajoute et consulte, sans jamais modifier ni
supprimer, et ne prépare qu'une Soirée en Préparation ou Ouverte.

Cette page est le contrat des outils MCP. Leur schéma exact (noms, descriptions, paramètres) vient du code et
le client le reçoit à la connexion ; `OutilsAssistantMcpTest` vérifie que les outils exposés sont ceux du tableau.
La gestion des Clés, elle, est une API HTTP décrite dans `docs/api/` (ADR 0003).

## Connexion

- **Adresse** : `https://<serveur>/mcp`, transport HTTP « streamable », sans état (une requête par appel, sans session).
- **Authentification** : en-tête `Authorization: Bearer <Clé d'Assistant>`. La Clé se génère dans la Console, page
  « Assistant du Lieu » (`/assistant.html`), et n'est affichée qu'une fois.
- Sans Clé, avec une Clé inconnue ou révoquée : `401 AUTHENTIFICATION_REQUISE` avec `WWW-Authenticate: Bearer`.
- Un en-tête `Origin` doit désigner l'adresse publique du serveur, sinon `403 ACCES_REFUSE`, même avec une Clé valide
  (Streamable HTTP, protection contre le DNS rebinding). Un client MCP n'en envoie pas.
  Au-delà de 120 requêtes puis 2 par seconde depuis une adresse IP : `429 TROP_DE_REQUETES`
  (`docs/api/README.md`, « Limite de requêtes »).
- Le serveur n'existe que si `croustyquizz.assistant.actif` vaut `true` (dev et recette jusqu'à #365) ; sinon `/mcp`
  répond 404.

La procédure pas à pas pour Claude et ChatGPT, avec la vidéo de secours, arrive avec #365.

## Outils

Chaque outil rend du JSON. Les identifiants sont des UUID ; une Soirée d'un autre Lieu est introuvable, comme une
Soirée qui n'existe pas.

| Outil | Paramètres | Rend |
|---|---|---|
| `lister_soirees` | aucun | `{ soirees: [...] }`, les Soirées du Lieu de la plus récente à la plus ancienne, comme `listerSoirees` |
| `consulter_soiree` | `soireeId` | `{ soiree, manches: [...] }` : la Soirée comme `consulterSoiree`, ses Manches dans l'ordre du programme (`id`, `ordre`, `mode`, `etat`, `reglages`) et, pour un Blind test sur une Sélection composée, ses `morceaux` |
| `creer_soiree` | `titre`, `format` (`SOLO` ou `EQUIPE`, `SOLO` par défaut), `pilotage` (`MANUEL`, `AUTOMATIQUE` ou `LIBRE_SERVICE`, `MANUEL` par défaut) | la Soirée créée, en Préparation, dans la Salle par défaut |
| `ajouter_manche` | `soireeId`, `mode` (`BLIND_TEST`, `KARAOKE` ou `FREESTYLE`), `reglages` (objet, facultatif sauf pour le Freestyle) | la Manche ajoutée à la fin du programme, avec les réglages de `ajouterManche` (`docs/api/schemas.yaml`, `CreationManche`) |
| `chercher_morceaux` | `soireeId`, `mancheId`, `recherche` | `{ morceaux: [...] }`, au plus 20 Morceaux du catalogue qui ont un extrait, comme `rechercherMorceaux` |
| `ajouter_morceaux` | `soireeId`, `mancheId`, `idsDeezer` (liste) | `{ morceaux: [...] }`, la Sélection complète : les Morceaux ajoutés à la fin, ceux déjà présents ignorés |
| `consulter_classement` | `soireeId` | `{ classement: [...] }`, le Classement général d'une Soirée Terminée |

Les réglages sont ceux de `CreationManche` :

- **Blind test**, facultatifs : `{ "source": { "type": "SELECTION" } }` pour composer Morceau par Morceau (chercher
  des Morceaux puis les ajouter, 50 au plus), ou `{ "nombreMorceaux": 10, "source": { "type": "PLAYLIST", "idDeezer": 908622995 } }`
  pour une playlist ou un genre Deezer. Sans réglages : 10 Morceaux du genre 132.
- **Karaoké**, facultatifs : `{ "limitePassagesEnAttente": 1 }` (de 1 à 20).
- **Freestyle**, obligatoires : `theme` (`SOIREE`, `VILLE` ou `SPORT`), `schemaDeRimes` (`AABB`, `ABAB` ou `AAAA`),
  `difficulte` (`TOUS`, `PREMIER`, `DERNIER` ou `AUCUN`), `nombreMesures` (8, 16 ou 32), `mesuresParCouplet` (2, 4 ou 8,
  facultatif) et `instrumentaleIds`. Les Instrumentales sont déclarées par l'Écran de salle et ne se consultent que
  dans la Console : sans leurs identifiants, l'Assistant laisse l'Animateur ajouter le Freestyle depuis sa Console.
- **Quiz** : refusé (`ETAT_INCOMPATIBLE`) tant que son déroulement n'est pas livré, pour que la Soirée préparée se
  lance. La Console peut, elle, préparer un Quiz à l'avance.

Il n'existe aucun outil de modification ni de suppression : retirer une Manche, réordonner le programme ou retirer un
Morceau se fait dans la Console. Les Questions de Quiz rédigées par l'Assistant arrivent avec #365.

## Refus

Un refus rend un résultat d'outil en erreur (`isError: true`) dont le texte commence par le code du contrat HTTP,
puis le détail lisible : `ETAT_INCOMPATIBLE : La Soirée a commencé. Sa Sélection est figée.`

| Code | Quand |
|---|---|
| `RESSOURCE_INTROUVABLE` | Soirée ou Manche inconnue, ou d'un autre Lieu |
| `REQUETE_INVALIDE` | paramètre absent ou mal formé, réglages de Manche invalides ou absents pour le Freestyle |
| `DONNEES_INVALIDES` | titre de Soirée vide ou trop long |
| `ETAT_INCOMPATIBLE` | Soirée En cours ou Terminée (préparation), Soirée pas encore Terminée (classement), Manche qui n'est pas un Blind test composé, Mode de jeu dont le déroulement n'est pas livré (Quiz) |
| `SELECTION_INVALIDE` | Morceau inconnu du catalogue, ou plus de 50 Morceaux : la Sélection ne change pas |
| `SOURCE_MUSICALE_INDISPONIBLE` | catalogue Deezer injoignable |

`consulter_soiree` lit la Soirée, son programme et ses Sélections d'un seul tenant, sous le verrou de la Soirée : une
composition ou un retrait fait depuis la Console au même moment n'y apparaît pas à moitié.

Pas d'idempotence (ADR 0016) : la description de chaque outil de création demande à l'Assistant de relire les Soirées
avec `lister_soirees` ou `consulter_soiree` avant de réessayer après une erreur de réseau.
