# CroustyQuizz

Plateforme d'animation de soirées pour les lieux qui accueillent du public : le lieu lance un jeu, les clients jouent depuis leur téléphone.

## Soirée

**Lieu** :
Établissement qui organise des Soirées : bar, salle, association.
_Éviter_ : bar, client, établissement

**Salle** :
Espace d'un Lieu où se joue une Soirée, avec son propre Écran de salle : la salle commune d'un bar, ou une box privatisée. Un Lieu peut en avoir plusieurs. L'Écran d'une Salle s'y installe une seule fois et affiche ensuite la Soirée en cours sans que personne n'y touche.
_Éviter_ : box (sauf pour en décrire une), pièce, room, espace

**Soirée** :
Événement organisé dans une Salle d'un Lieu, que les Joueurs rejoignent une seule fois grâce à un code d'accès. Une Soirée enchaîne plusieurs Manches.
_Éviter_ : session, partie

**Manche** :
Séquence d'un seul Mode de jeu à l'intérieur d'une Soirée.
_Éviter_ : partie, round, jeu

**Animateur** :
Personne du Lieu qui crée et pilote les Soirées. C'est le seul rôle qui a un compte. Pendant une Soirée, il peut confier une partie de ses pouvoirs par Délégation.
_Éviter_ : admin, gérant, organisateur, MC

**Joueur** :
Personne connectée à une Soirée depuis sa Manette, identifiée par un pseudo, sans compte. En Format Équipe, il appartient à une Équipe.
_Éviter_ : utilisateur, participant, client

**Format** :
Règle choisie pour toute une Soirée qui fixe qui marque les points : Solo ou Équipe.
_Éviter_ : mode, type de partie

**Solo** :
Format où chaque Joueur marque ses propres points.
_Éviter_ : individuel, mode solo

**Équipe** :
Groupe de Joueurs qui marquent des points ensemble en Format Équipe. La première réponse envoyée par un membre engage toute l'Équipe, il n'y a pas de capitaine. Le Joueur choisit son Équipe à l'arrivée et peut en changer jusqu'au lancement de la Soirée. Selon le réglage de la Soirée, les Équipes sont créées par les Joueurs ou par l'Animateur, qui peut toujours les renommer ou les supprimer (ADR 0015).
_Éviter_ : table, groupe, mode équipe

**Pilotage** :
Manière dont une Soirée avance, choisie pour toute la Soirée : Manuel, où l'Animateur fait avancer ; Automatique, où la Soirée s'enchaîne seule ; Libre-service, où les Joueurs la font avancer eux-mêmes, comme dans une box privatisée. En Libre-service, tous les Joueurs ont les mêmes gestes ; l'Exclusion, l'Avertissement, les Délégations, les réglages du Lieu et la fin de la Soirée restent à l'Animateur. Dans tous les cas, l'Animateur peut intervenir depuis la Console d'animation.
_Éviter_ : mode auto, mode animé, mode box

**Heure de fin** :
Heure à laquelle une Soirée se termine d'elle-même, fixée facultativement par l'Animateur, par exemple pour le créneau loué d'une box. Il peut la repousser. À l'heure dite, la Manche en cours s'arrête et le Podium final s'affiche.
_Éviter_ : timer, durée de location

**Concurrent** :
Ce qui marque des points dans une Soirée : le Joueur en Format Solo, l'Équipe en Format Équipe.
_Éviter_ : participant, compétiteur

**Signalement** :
Alerte envoyée par un Joueur à l'Animateur à propos du pseudo ou du comportement d'un autre Joueur.
_Éviter_ : report, plainte, dénonciation

**Avertissement** :
Demande de l'Animateur à un Joueur de changer de pseudo. Le Joueur ne peut plus jouer tant qu'il ne l'a pas fait.
_Éviter_ : warning, sanction

**Exclusion** :
Retrait définitif d'un Joueur d'une Soirée, décidé par l'Animateur. Elle vaut pour la Soirée et pour la Manette du Joueur.
_Éviter_ : ban, kick, bannissement

**Départ** :
Sortie d'un Joueur de la Soirée, par Exclusion ou à sa demande depuis sa Manette. Une Manette déconnectée, même longtemps, ne vaut pas Départ : le Joueur reste dans la Soirée et revient avec son jeton de reconnexion.
_Éviter_ : déconnexion, abandon

**Classement général** :
Cumul des points des Joueurs, ou des Équipes en Format Équipe, sur les Manches de Quiz et de Blind test d'une Soirée. Le Karaoké et le Freestyle n'y comptent pas.
_Éviter_ : score, leaderboard

**Palmarès du Karaoké** :
Classement des Passages de Karaoké d'une Soirée selon le Vote du public, séparé du Classement général.
_Éviter_ : classement karaoké, score de chant

**Palmarès du Freestyle** :
Classement du Freestyle d'une Soirée selon le Vote du public, séparé du Classement général : les Interprètes selon leurs victoires dans les Passages à plusieurs, et les Passages à un seul Interprète selon leur note.
_Éviter_ : classement freestyle, score de rap

**Délégation** :
Pouvoirs limités que l'Animateur confie à la Manette d'un Joueur présent pendant une Soirée ouverte ou en cours, et qu'il peut modifier ou retirer. Les pouvoirs forment une liste fermée : gérer la File d'attente (placer, prioriser, appeler et passer un Passage), couper ou relancer la Musique d'attente, accepter ou refuser les photos, créer, renommer et supprimer les Équipes. Un Joueur délégué modère les photos des autres Joueurs. Il peut placer ou prioriser les Passages dont tous les Interprètes sont d'autres Joueurs. Au plus une Délégation par Joueur, plusieurs Joueurs pouvant en avoir une. Elle ne crée pas de compte et disparaît à la fin de la Soirée. L'Exclusion, l'Avertissement, la commande de fin de Manche et le pilotage de la Soirée restent réservés à l'Animateur.
_Éviter_ : co-animateur, modérateur, admin

## Modes de jeu

**Mode de jeu** :
Type d'animation jouable pendant une Soirée. Il en existe quatre : Quiz, Blind test, Karaoké, Freestyle.
_Éviter_ : jeu, module, activité

**Quiz** :
Mode de jeu où les joueurs répondent à des questions de culture générale.
_Éviter_ : questionnaire, trivia

**Blind test** :
Mode de jeu où les joueurs reconnaissent un morceau à partir d'un extrait audio.
_Éviter_ : quiz musical, devinette musicale

**Karaoké** :
Mode de jeu où des volontaires chantent à tour de rôle, seuls ou à plusieurs, sur des paroles synchronisées, puis le public vote pour eux. Le chant n'est pas analysé. Même en Format Équipe, il ne fait marquer de points à personne.
_Éviter_ : chant, scène ouverte

**Freestyle** :
Mode de jeu où des volontaires improvisent des rimes en rythme sur une Instrumentale, seuls ou à plusieurs, guidés par une Grille de rimes affichée sur l'Écran de salle, puis le public vote pour eux. L'improvisation n'est pas analysée. Même en Format Équipe, il ne fait marquer de points à personne.
_Éviter_ : rap, battle, impro

**Question** :
Énoncé de Quiz accompagné de quatre propositions, dont une seule est juste.
_Éviter_ : item, carte

**Réponse** :
Proposition choisie par un Joueur sur sa Manette pour une Question, horodatée pour calculer les points selon la vitesse.
_Éviter_ : choix, vote

**Morceau** :
Titre musical dont un extrait est diffusé pendant un Blind test, à reconnaître.
_Éviter_ : chanson, piste, track

**Sélection** :
Liste ordonnée des Morceaux d'une Manche de Blind test, tirée par le serveur dans une playlist ou un genre, ou composée par l'Animateur depuis le catalogue (#295). Privée jusqu'à la Révélation de chaque Morceau : ni l'Écran de salle ni les Manettes ne la reçoivent.
_Éviter_ : playlist (réservé à la source Deezer), setlist

**Buzz** :
Signal envoyé depuis une Manette pour réclamer la parole pendant un Blind test. Le premier Buzz donne la main : le droit de faire une Proposition de titre, l'extrait en pause.
_Éviter_ : clic, main levée

**Proposition de titre** :
Titre et artistes d'un Morceau tapés par le Joueur qui a la main, dans un champ Titre et un champ par artiste encore à trouver, et jugés par le serveur. Chaque partie juste (le titre, chaque artiste) rapporte ses points ; un titre faux ou vide, ou aucun artiste trouvé, bloque le Joueur jusqu'au Morceau suivant (ADR 0009). À ne pas confondre avec les propositions d'une Question de Quiz.
_Éviter_ : réponse (réservé au Quiz), devinette

**Révélation** :
Moment où le titre, l'artiste et la pochette d'un Morceau apparaissent sur l'Écran de salle, à la fin du Morceau. Une partie déjà trouvée est montrée dès qu'elle l'est ; rien d'autre ne quitte le serveur avant.
_Éviter_ : solution, correction (réservé au Quiz)

**Chanson** :
Titre musical chanté pendant un Passage de Karaoké, avec ses paroles synchronisées.
_Éviter_ : morceau, piste

**Instrumentale** :
Morceau sans voix, au tempo connu, sur lequel les Interprètes improvisent pendant un Passage de Freestyle.
_Éviter_ : beat, prod, piste

**Grille de rimes** :
Suite de mesures affichée pendant un Passage de Freestyle, qui place sur les temps des mots qui riment entre eux, montrés ou à trouver selon la difficulté choisie.
_Éviter_ : pattern, partition

**Famille de rimes** :
Ensemble de mots qui se prononcent de la même façon à partir de leur dernière voyelle prononcée. Une Grille de rimes en AAAA garde la même Famille de rimes à chaque mesure.

**Couplet** :
Suite de mesures qu'un seul Interprète rappe avant de laisser la place au suivant, dans un Passage de Freestyle à plusieurs.
_Éviter_ : tour, round, relais

**Passage** :
Moment où un à quatre Joueurs passent au micro, au Karaoké sur une Chanson ou au Freestyle sur une Instrumentale, noté ensuite par le Vote du public.
_Éviter_ : prestation, performance, tour de chant

**Interprète** :
Joueur qui fait partie d'un Passage, qu'il l'ait inscrit ou qu'il y ait été invité et ait accepté.
_Éviter_ : chanteur, rappeur, artiste

**Invitation** :
Proposition qu'un Joueur fait à un autre, en inscrivant un Passage, de devenir Interprète de ce Passage. L'invité l'accepte ou la refuse ; sans réponse, elle expire à l'appel du Passage, à son retrait ou à la fin de la Manche.
_Éviter_ : demande d'ami, ajout

**File d'attente** :
Liste ordonnée des Passages à venir d'une Manche de Karaoké ou de Freestyle. Elle avance par Tours : le deuxième Passage d'un Interprète vient après le premier de chacun des autres.
_Éviter_ : playlist, queue

**Tour** :
Cycle de la File d'attente au cours duquel chaque Interprète a au plus un Passage. Un Passage à plusieurs compte pour chacun de ses Interprètes, et un Passage placé en priorité compte pour le Tour de ses Interprètes.
_Éviter_ : round, rotation (pour le cycle), tour de chant

**Vote du public** :
Avis donné par un Joueur sur un Passage dont il n'est pas Interprète : une note, ou, dans un Passage de Freestyle à plusieurs, le choix du meilleur Interprète.
_Éviter_ : score de chant, évaluation

**Enregistrement** :
Captation sonore d'un Passage par la Manette d'un Interprète qui l'a demandée. Elle reste sur son téléphone.
_Éviter_ : record, captation, replay

## Interfaces

**Manette** :
Page web ouverte sur le téléphone d'un joueur en scannant un QR code, sans installation. Elle sert à buzzer, répondre, s'inscrire à un Passage et voter.
_Éviter_ : extension, appli mobile, client mobile

**Écran de salle** :
Page affichée sur la télévision ou le projecteur d'une Salle, visible par tous les Joueurs : Questions, paroles, Grilles de rimes, scores. Elle est réservée aux Joueurs : aucune commande ni aucun réglage n'y apparaît. Sa mise en route se fait une fois, à son installation dans la Salle, et tout réglage passe ensuite par la Console d'animation.
_Éviter_ : écran principal, TV, affichage

**Musique d'attente** :
Musique que l'Écran de salle joue entre les Manches et entre les Passages, prise dans la Bibliothèque de base et dans les fichiers de l'ordinateur qui l'affiche. Elle se tait pendant tout son de Manche, et l'Animateur peut la couper.
_Éviter_ : playlist, fond sonore, ambiance

**Bibliothèque de base** :
Musique libre livrée avec l'application (Musique d'attente, Instrumentales, Chansons avec leurs paroles synchronisées), décrite par un catalogue et créditée pendant sa lecture. Le dossier de musique du Lieu s'y ajoute (ADR 0011).
_Éviter_ : playlist par défaut, banque de sons, catalogue (réservé au fichier qui la décrit)

**Console d'animation** :
Page web ouverte par l'Animateur sur un ordinateur ou une tablette, depuis laquelle il crée une Soirée, lance les Manches et intervient en cours de jeu.
_Éviter_ : back-office, dashboard, admin

**Assistant** :
IA conversationnelle de l'Animateur (Claude, ChatGPT ou autre) connectée à CroustyQuizz, qui prépare des Soirées et rédige des Questions à sa demande. Elle agit de l'extérieur : CroustyQuizz n'embarque aucune IA.
_Éviter_ : bot, agent, chatbot, IA

**Clé d'Assistant** :
Secret nommé, généré par un Animateur, qui autorise un Assistant à agir pour le Lieu, et non pour cet Animateur. Un Lieu peut en avoir plusieurs ; elle reste valable jusqu'à ce qu'un Animateur du Lieu la révoque.
_Éviter_ : token, clé API, jeton

**Vue synchronisée** :
Ce qu'une Console d'animation, une Manette ou l'Écran de salle affiche à un instant donné, tenu à jour par le serveur : une capture complète, puis chaque événement qui la remplace dans l'ordre des Révisions.
_Éviter_ : état, snapshot, cache

**Révision** :
Numéro d'ordre d'une Vue synchronisée sur une destination (la salle, la Console ou une Manette), contigu et croissant. Deux destinations ont des Révisions indépendantes.
_Éviter_ : version, séquence

## Relation avec la clientèle

**Contact du Lieu** :
Personne qui a donné son nom, son prénom et son numéro de téléphone à un Lieu, et accepté de recevoir ses offres par SMS. Devenir Contact n'est jamais obligatoire pour jouer.
_Éviter_ : client, prospect, abonné, lead

**Consentement** :
Accord explicite, horodaté et révocable d'un Contact du Lieu pour recevoir des Campagnes SMS. Le texte exact accepté est conservé.
_Éviter_ : opt-in, acceptation

**Campagne SMS** :
Message promotionnel envoyé par un Lieu à ses Contacts qui ont donné leur Consentement.
_Éviter_ : newsletter, pub, relance, notification
