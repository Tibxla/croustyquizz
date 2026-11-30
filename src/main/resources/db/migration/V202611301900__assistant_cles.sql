-- Clés d'Assistant d'un Lieu (ADR 0002 et 0016) : seule l'empreinte SHA-256 du secret est conservée.
create table cle_assistant (
	id                   uuid primary key,
	lieu_id              uuid not null references lieu (id),
	nom                  varchar(60) not null,
	prefixe              varchar(6) not null,
	empreinte            bytea not null unique check (octet_length(empreinte) = 32),
	cree_par             uuid not null references animateur (id),
	creee_le             timestamptz not null,
	derniere_utilisation timestamptz
);

create index cle_assistant_lieu_id on cle_assistant (lieu_id);
