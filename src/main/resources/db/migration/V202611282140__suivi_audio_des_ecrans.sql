alter table ecran_de_salle
    add column etat_dossier varchar(30),
    add column incident_manche varchar(40),
    add column instrumentales_declarees integer check (instrumentales_declarees >= 0);

alter table acces_ecran
    add column dernier_signal timestamptz,
    add column son_autorise boolean,
    add column source_musique varchar(30),
    add column etat_dossier varchar(30),
    add column incident_manche varchar(40),
    add column instrumentales_declarees integer check (instrumentales_declarees >= 0);
