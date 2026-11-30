-- Persistance de l'état d'une Manche de Quiz
CREATE TABLE quiz_etat_manche (
    manche_id UUID PRIMARY KEY,
    etat JSONB NOT NULL,
    modifie_le TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
