create table salle (
	id uuid primary key,
	lieu_id uuid not null references lieu (id),
	nom varchar(120) not null,
	ordre bigint generated always as identity,
	retiree boolean not null default false,
	unique (lieu_id, id)
);

create index salle_active_par_lieu on salle (lieu_id, ordre) where not retiree;

insert into salle (id, lieu_id, nom)
select gen_random_uuid(), id, 'Salle commune' from lieu;

alter table soiree add column salle_id uuid;
update soiree
set salle_id = salle.id
from salle
where soiree.lieu_id = salle.lieu_id;

-- Les anciennes Soirées sans Lieu restent consultables dans leurs parcours historiques.
alter table soiree
	add constraint soiree_salle_du_lieu foreign key (lieu_id, salle_id) references salle (lieu_id, id) match full;

create index soiree_par_salle_et_etat on soiree (salle_id, etat);
