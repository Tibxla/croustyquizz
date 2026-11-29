-- Pouvoir de Délégation EQUIPES (#343, ADR 0015) : créer, renommer et supprimer les Équipes à la place de
-- l'Animateur, notamment en Libre-service. Les Délégations existantes ne l'ont pas.
alter table tempsreel_delegation add column equipes boolean not null default false;

alter table tempsreel_delegation drop constraint tempsreel_delegation_un_pouvoir;
alter table tempsreel_delegation add constraint tempsreel_delegation_un_pouvoir
	check (file_attente or musique_attente or photos or equipes);
