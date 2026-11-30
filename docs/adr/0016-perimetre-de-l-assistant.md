---
status: accepted
---

# Périmètre de l'Assistant

## Contexte

L'ADR 0002 confie la rédaction à l'Assistant de l'Animateur, qui passe par un serveur MCP authentifié par une Clé d'Assistant. Restaient à trancher au nom de qui il agit, ce qu'il a le droit de faire et comment ses outils sont décrits. Décidé le 30/11/2026 avec nRayen (#28, #363).

## Décision

1. **L'Assistant agit pour le Lieu, sans être un Acteur.** Sa Clé désigne un Lieu, et les services de préparation reçoivent ce Lieu comme ils reçoivent celui de la session d'un Animateur. L'Assistant n'est ni un `Acteur` (réservé à ceux qui jouent ou pilotent une Soirée en cours) ni l'Animateur qui a généré la Clé : on distingue ce qu'un humain a fait de ce qu'un Assistant a fait, et une Clé survit au départ de son créateur.
2. **Mêmes états que la Console.** L'Assistant prépare une Soirée en Préparation ou Ouverte, comme la Console. Une Soirée En cours ou Terminée se consulte seulement. Le service vérifie l'état : aucune règle propre à l'Assistant.
3. **Ajouter, jamais modifier ni supprimer.** L'Assistant crée une Soirée, ajoute des Manches, des Questions et des Morceaux, et consulte les Soirées du Lieu, leur programme et leur Classement général. Modifier et supprimer restent dans la Console : une phrase mal comprise ne détruit rien.
4. **Les outils MCP hors OpenAPI.** Un client MCP reçoit le nom, la description et le schéma des paramètres de chaque outil à la connexion : ce schéma vient du code, et `docs/assistant.md` liste les outils, leurs refus et la procédure de connexion. Un test vérifie que les outils exposés sont ceux de la page. La gestion des Clés depuis la Console reste une API HTTP décrite dans `docs/api/` (ADR 0003).
5. **Pas d'idempotence sur les outils.** Un Assistant ne fournit pas toujours de clé d'envoi. La description d'un outil de création demande de consulter les Soirées avant de réessayer ; un doublon éventuel se supprime dans la Console.

## Options écartées

- **Se faire passer pour l'Animateur créateur de la Clé** : on ne sait plus qui a agi, et la Clé dépend d'un compte qui peut quitter le Lieu.
- **Un nouveau type d'`Acteur`** : toucherait le contrat commun des Manches et le temps réel pour un acteur qui ne joue jamais.
- **Préparer seulement en Préparation** : une règle en plus de la Console, alors qu'ajouter une Manche pendant que les Joueurs arrivent est utile.
- **Questions à valider avant d'être jouables** : un nouvel état dans le Quiz et un écran de validation ; les Questions portent la source « Assistant » et restent modifiables, l'Animateur les a lui-même demandées.

## Conséquences

- Seules les Questions portent la source « Assistant » ; une Soirée ou une Manche créée par l'Assistant ressemble à une autre.
- Une Console ouverte voit les ajouts de l'Assistant par les événements de programme déjà publiés.
- La précision de l'ADR 0002, « jamais une Soirée en cours », se lit « en Préparation ou Ouverte seulement ».
