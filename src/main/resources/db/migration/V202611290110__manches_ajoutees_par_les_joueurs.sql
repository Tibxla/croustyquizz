ALTER TABLE manche_deroulement ADD COLUMN ajoutee_par_un_joueur BOOLEAN NOT NULL DEFAULT FALSE;

-- Chaque ajout accepté d'un Joueur avait déjà un reçu obligatoire.
UPDATE manche_deroulement AS manche
SET ajoutee_par_un_joueur = TRUE
FROM manche_envoi AS envoi
WHERE envoi.statut = 201
  AND envoi.acteur LIKE 'JOUEUR:%'
  AND envoi.route = '/api/soirees/' || manche.soiree_id || '/manches'
  AND envoi.corps ->> 'id' = manche.manche_id::text;
