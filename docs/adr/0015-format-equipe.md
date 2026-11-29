---
status: accepted
---

# Format Équipe

## Contexte

Une Soirée se crée en Format Solo ou Équipe (#6), mais seul le Solo se jouait : en Équipe, le Classement général restait vide. Le PRD (#2, user stories 22 à 27) et le glossaire fixent déjà le principe : en Format Équipe, l'Équipe est le Concurrent, la première Réponse ou le premier Buzz d'un membre engage toute l'Équipe, sans capitaine, et le Karaoké comme le Freestyle ne font marquer de points à personne. Restaient à trancher la formation des Équipes, la part de l'Animateur et ce que chaque Mode de jeu fait d'une Équipe. Décidé le 29/11/2026 avec nRayen (#26).

## Décision

1. **Choix à l'arrivée.** En Format Équipe, après son pseudo, le Joueur crée une Équipe ou en rejoint une depuis sa Manette. Tant qu'il n'a pas d'Équipe, il suit la Soirée sans jouer : ni Réponse, ni Buzz. Un retardataire choisit de la même façon et joue aussitôt pour son Équipe, comme un retardataire en Solo.
2. **Changement jusqu'au lancement.** Un Joueur change d'Équipe librement tant que la Soirée est ouverte. Une fois la Soirée lancée, l'Équipe d'un Joueur est figée : il n'aide jamais deux Équipes, et chaque Point reste à l'Équipe qui l'a marqué. Un retardataire fige son choix dès qu'il l'a fait.
3. **Création des Équipes, un réglage de la Soirée.** En Format Équipe, l'Animateur choisit qui crée les Équipes : les Joueurs (`JOUEURS`, par défaut) ou lui-même (`ANIMATEUR`). Avec `ANIMATEUR`, la Manette ne propose que de rejoindre une Équipe de la liste. Le réglage se modifie en préparation et tant que la Soirée est ouverte ; les Équipes existantes restent, il ne décide que des créations suivantes.
4. **Nom d'une Équipe.** Mêmes règles qu'un pseudo : de 1 à 30 caractères, filtre des noms injurieux, unique dans la Soirée sans tenir compte des accents, de la casse ni des espaces.
5. **Modération depuis la Console.** Quel que soit le réglage, l'Animateur renomme ou supprime une Équipe. Supprimer une Équipe rend ses membres « sans Équipe », et ils choisissent de nouveau. Une fois la Soirée lancée, supprimer une Équipe qui a des Points est refusé, pour que le Classement ne change pas.
6. **Libre-service.** Sans Animateur dans la salle (ADR 0014), un nouveau pouvoir de Délégation, `EQUIPES`, confie à un Joueur la création, le renommage et la suppression des Équipes, à la place de l'Animateur.
7. **Quiz.** La première Réponse d'un membre est celle de l'Équipe, définitive comme en Solo. Les Manettes des coéquipiers verrouillent leurs propositions et affichent « Léa a répondu B » : à la même table, la réponse de l'Équipe n'est pas un secret. Le temps de départage est celui de cette première Réponse.
8. **Blind test.** Le Buzz d'un membre donne la main à ce seul Joueur, qui saisit la Proposition ; ses coéquipiers voient « Tom a la main » et ne buzzent pas. Une Proposition fausse bloque toute l'Équipe jusqu'au Morceau suivant, et un Morceau compte au plus une bonne réponse par Équipe (ADR 0009, point 12). Les Points vont à l'Équipe.
9. **Affichage.** Le Classement général classe les Équipes. La liste des Joueurs de l'Écran de salle et de la Console se groupe par Équipe (« Les Croustillants (3) : Léa, Tom, Nina »), puis « Sans Équipe ».
10. **Karaoké et Freestyle.** Ils ne font marquer de points à aucune Équipe ; chaque Joueur vote pour son compte, et un Passage réunit des Interprètes d'Équipes différentes (PRD, user stories 27 et 112).

## Conséquences

- Le contrat gagne les Équipes : la création et le choix depuis la Manette, la gestion depuis la Console, le réglage de création sur la Soirée, et le pouvoir `EQUIPES` dans la liste fermée de la Délégation (#67).
- Les Modes de jeu à points (Quiz, Blind test) attribuent leurs Points au Concurrent du Joueur ; `AttributionDePoints` porte déjà un `concurrentId`.
- Un Joueur exclu (#11) quitte son Équipe, qui garde ses Points.
- La mise en œuvre se découpe en sous-issues de #26 : Équipes et réglage, Classement par Équipe, Quiz en Équipe, Blind test en Équipe.
