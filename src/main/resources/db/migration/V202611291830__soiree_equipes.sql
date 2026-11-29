-- Équipes d'une Soirée en Format Équipe (#342, ADR 0015). Le Joueur choisit la sienne à l'arrivée ; elle est
-- figée une fois la Soirée lancée. Une Équipe disparaît avec sa Soirée ; une Équipe supprimée (#343) laisse
-- ses membres sans Équipe.
create table equipe (
	id            uuid        primary key,
	soiree_id     uuid        not null references soiree (id) on delete cascade,
	-- La longueur (1 à 30 caractères) est vérifiée par l'application, comme pour le pseudo.
	nom           varchar(30) not null,
	-- Clé de Joueur.cleDePseudo : accents, casse et espaces ignorés. En text : la décomposition Unicode d'un nom
	-- de 30 caractères peut dépasser 40 points de code.
	nom_normalise text        not null,
	creee_le      timestamptz not null
);

-- Un nom ne désigne qu'une Équipe dans une Soirée.
create unique index equipe_nom_par_soiree on equipe (soiree_id, nom_normalise);
create index equipe_soiree_creation on equipe (soiree_id, creee_le);

alter table joueur add column equipe_id uuid references equipe (id) on delete set null;
create index joueur_equipe on joueur (equipe_id);
