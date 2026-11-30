-- Signalements d'un Joueur et Avertissement de l'Animateur (#31).
-- L'Avertissement bloque la Manette du Joueur visé jusqu'à ce qu'il change de pseudo.
alter table joueur add column averti boolean not null default false;

create table signalement_joueur (
	id             uuid         primary key,
	soiree_id      uuid         not null references soiree (id) on delete cascade,
	auteur_id      uuid         not null references joueur (id) on delete cascade,
	cible_id       uuid         not null references joueur (id) on delete cascade,
	motif          varchar(120),
	cree_le        timestamptz  not null,
	traite_le       timestamptz,
	constraint signalement_autre_joueur check (auteur_id <> cible_id)
);

-- Un Joueur ne signale pas deux fois le même Joueur dans une Soirée.
create unique index signalement_par_couple on signalement_joueur (soiree_id, auteur_id, cible_id);
create index signalement_soiree_cible on signalement_joueur (soiree_id, cible_id, cree_le);
