create table ecran_de_salle (
    salle_id uuid primary key references salle (id),
    empreinte_appairage bytea unique,
    expiration_appairage timestamptz,
    installation_id uuid unique,
    empreinte_jeton bytea unique,
    dernier_signal timestamptz,
    son_autorise boolean,
    source_musique varchar(30)
);
