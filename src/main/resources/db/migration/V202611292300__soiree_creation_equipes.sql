-- Qui crée les Équipes en Format Équipe (#343, ADR 0015) : les Joueurs (par défaut) ou l'Animateur.
-- Les Soirées existantes gardent le comportement de #342, où les Joueurs créent leurs Équipes.
alter table soiree add column creation_equipes varchar(16) not null default 'JOUEURS'
	check (creation_equipes in ('JOUEURS', 'ANIMATEUR'));
