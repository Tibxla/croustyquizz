-- Qui crée les Équipes en Format Équipe (#343, ADR 0015) : les Joueurs (par défaut) ou l'Animateur.
-- Les Soirées existantes gardent le comportement de #342, où les Joueurs créent leurs Équipes.
alter table soiree add column creation_equipes varchar(16) not null default 'JOUEURS'
	check (creation_equipes in ('JOUEURS', 'ANIMATEUR'));

-- Une Équipe préparée par l'Animateur ou son délégué reste quand ses membres la quittent, même si le réglage
-- change ensuite ; celle d'un Joueur disparaît avant le lancement quand son dernier membre la quitte.
alter table equipe add column preparee boolean not null default false;
