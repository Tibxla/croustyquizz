---
status: accepted
---

# Choisir la source de Questions en français pour le mode Quiz

Le 30 novembre 2026, l'équipe (Tibxla, Piyakabib, nRayen) retient la décision ci-dessous pour [#13](https://github.com/Tibxla/croustyquizz/issues/13), sera appliquée par [#147](https://github.com/Tibxla/croustyquizz/pull/147) et [#156](https://github.com/Tibxla/croustyquizz/pull/156).

Les Questions du mode Quiz doivent être en français, disponibles en quatre propositions par Question, avec des niveaux de difficulté et des catégories thématiques. L'objectif est de choisir une source exploitable dès maintenant, sans dépendance externe pendant une Soirée, et compatible avec la licence du projet.

## Sources comparées

Six options ont été étudiées et comparées en novembre 2026 :

| Critère | Banque maison du dépôt | Préparation par l'Animateur / import CSV | OpenQuizzDB (fichiers JSON) | Open Trivia DB (API) | OpenTriviaQA-FR (GitHub) | QuizAPI.io |
|---|---|---|---|---|---|---|
| Langue | Français natif | Français natif | Français natif | Anglais uniquement | Français (traduction) | Anglais uniquement |
| Licence | MIT (dépôt) | Propriété du Lieu | CC BY-SA 4.0 | CC BY-SA 4.0 | CC BY-SA 4.0 | Propriétaire |
| Gratuit | oui | oui | oui | oui | oui | non (freemium) |
| Appel réseau pendant une Soirée | non (base locale) | non (Console / CSV) | non (API suspendue le 12/02/2025) | oui (testé : 10 Questions) | non | oui |
| Volume | 36 Questions initiales (extensible) | illimité (à la demande) | ~287 000 sur le site (téléchargement manuel) | ~21 000 | ~5 000 | milliers (technique) |
| Catégories | 6 thèmes de départ | libre | 25+ (cinéma, musique, sport…) | 24 (anglais) | ~15 | Informatique/DevOps |
| Niveaux de difficulté | 3 (`FACILE`, `MOYENNE`, `DIFFICILE`) | 3 (`FACILE`, `MOYENNE`, `DIFFICILE`) | 3 (v3) ou 1 regroupé (v4.0) | 3 (easy/medium/hard) | aucun | 3 |
| 4 propositions exactes | oui | oui | oui (champ `propositions[]`) | oui (`type=multiple`) | oui | oui |
| Adapté soirée Quiz FR | oui (socle fourni) | oui (sur mesure) | en option (si fichiers fournis) | non (anglais) | moyen | non |

### Résultats des essais réels

**OpenQuizzDB** : l'API publique d'OpenQuizzDB a été suspendue le 12 février 2025 (annonce officielle news #396) ; les adresses `/api/` et `/data/json/*.json` redirigent désormais vers la page d'accueil et ne permettent plus de télécharger un lot automatiquement. En outre, la version 4.0 annoncée le 10 juin 2026 (news #470) regroupe parfois les trois niveaux historiques (`debutant`, `confirme`, `expert`) en un seul niveau dans les exports récents, tandis que les archives v3 conservent les trois clés. Faute de téléchargement libre par script, OpenQuizzDB ne peut pas servir de source unique ou automatique du dépôt ; son format JSON reste supporté en option par le script d'import pour qui dispose déjà d'archives JSON locales.

Exemple de structure JSON OpenQuizzDB (v3/v4) acceptée par le script d'import :

```json
{
  "categorie-slogan": "Musique",
  "quizz_fichiers": {
    "fr": {
      "debutant": [
        {
          "question": "Quel est le vrai nom de Lady Gaga ?",
          "propositions": [
            "Stefani Joanne Germanotta",
            "Alecia Beth Moore",
            "Robyn Rihanna Fenty",
            "Melissa Viviane Jefferson"
          ],
          "reponse": "Stefani Joanne Germanotta",
          "anecdote": "Lady Gaga est née le 28 mars 1986 à New York."
        }
      ]
    }
  }
}
```

**Banque maison du dépôt, préparation par l'Animateur et import CSV** : un essai de chargement réel a été effectué le 24 novembre 2026 sur un lot initial de 36 Questions françaises rédigées et vérifiées par l'équipe pour le projet (sous la licence MIT du dépôt), réparties sur 6 catégories (`Sport`, `Animé & Manga`, `Musique`, `Histoire & Politique`, `Cinéma & Séries`, `Culture générale`, 6 Questions par thème couvrant `FACILE`, `MOYENNE` et `DIFFICILE`), dont 10 Questions vérifiées une à une :
- chaque Question possède exactement 4 propositions non vides et distinctes ;
- la bonne Réponse figure exactement une seule fois parmi les 4 propositions (toute Question ayant 0 ou plusieurs correspondances, ou des propositions dupliquées, est refusée à l'import car impossible à corriger).

En complément de ce socle de démonstration immédiatement jouable, l'Animateur peut créer ses propres Questions depuis la Console ou importer un fichier CSV (#15).

**Open Trivia DB** : appel `GET https://opentdb.com/api.php?amount=10&type=multiple` testé avec succès (10 Questions à 4 propositions, 3 niveaux, 24 catégories), mais 100 % en anglais sans paramètre de langue. Écarté.

**OpenTriviaQA-FR** : ~5 000 Questions traduites sans niveau de difficulté et au format texte hétérogène. Écarté.

**QuizAPI.io** : anglais uniquement, orienté informatique/DevOps. Écarté.

## Décision

Nous retenons une **banque de Questions locale en base PostgreSQL**, fondée sur :
1. **Une banque maison versionnée en migration Flyway** (36 Questions françaises rédigées pour le projet sur 6 catégories et 3 niveaux de difficulté, sous la licence MIT du dépôt) garantissant le fonctionnement immédiat en développement, en recette et en démonstration.
2. **La création de Questions par l'Animateur et l'import CSV** depuis la Console (#15) pour enrichir la banque du Lieu à la demande.
3. **Un script d'import statique en option (`tools/importer-questions-quiz.py`)** acceptant le format JSON OpenQuizzDB pour convertir des archives JSON locales en nouvelle migration Flyway.

Aucune adresse externe n'est appelée pendant une Soirée.

## Conséquences

### Modèle de données et niveaux de difficulté

L'interface `SourceDeQuestions` est implémentée par un dépôt JDBC/JPA qui tire aléatoirement des Questions depuis `quiz_question` et `quiz_proposition` selon les critères (catégories, difficulté, nombre), en mélangeant l'ordre des 4 propositions au tirage.

Correspondance des niveaux d'un fichier JSON OpenQuizzDB vers `Difficulte` :

| OpenQuizzDB | CroustyQuizz `Difficulte` |
|---|---|
| `debutant` | `FACILE` |
| `confirme` | `MOYENNE` |
| `expert` | `DIFFICILE` |

Lorsqu'un fichier JSON ne fournit qu'un niveau unique regroupé (v4.0) ou une clé absente de cette table, le script d'import utilise la difficulté passée en paramètre (`--difficulte FACILE|MOYENNE|DIFFICILE`), et `MOYENNE` par défaut.

### Script d'import et migrations Flyway

Le script `tools/importer-questions-quiz.py` lit des fichiers JSON au format OpenQuizzDB, écarte toute Question qui n'a pas exactement 4 propositions non vides et distinctes ou dont la bonne Réponse (`reponse`) ne correspond pas exactement à une seule des 4 propositions, et génère une migration Flyway `V<horodatage>__<sujet>.sql`.

Une migration Flyway déjà fusionnée dans `develop` ne se modifie jamais : tout ajout ultérieur d'un nouveau lot de Questions fait l'objet d'une nouvelle migration `V<horodatage>__import_questions_quiz_<lot>.sql` (ou d'un import CSV en base). Les migrations du Quiz datées du 24 novembre 2026 s'appliquent après des migrations plus récentes déjà présentes sur `develop` grâce au réglage `spring.flyway.out-of-order: true`.

### Licence et attribution

Le code du dépôt CroustyQuizz et la banque initiale de 36 Questions rédigées pour le projet sont sous licence MIT (`LICENSE`). Si un lot externe issu d'OpenQuizzDB est importé ultérieurement via le script, ce lot reste sous licence [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.fr) ([conditions OpenQuizzDB](https://www.openquizzdb.org/licence/)) :
- la migration générée porte l'en-tête de crédit : « Questions issues d'OpenQuizzDB (Philippe Bresoux, https://www.openquizzdb.org), sous licence CC BY-SA 4.0 — partagées dans les mêmes conditions » ;
- la section « Licence » du `README.md` précise que le code et la banque initiale sont sous MIT et que tout lot importé d'OpenQuizzDB reste sous CC BY-SA 4.0.
