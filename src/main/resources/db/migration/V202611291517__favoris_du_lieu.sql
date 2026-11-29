LOCK TABLE karaoke_favori_chanson IN SHARE ROW EXCLUSIVE MODE;

UPDATE karaoke_favori_chanson f
SET lieu_id = s.lieu_id
FROM soiree s
WHERE s.id = f.soiree_id;

-- Une Soirée de démonstration peut être absente de la table soiree.
CREATE TABLE karaoke_favori_chanson_sans_lieu (
    soiree_id UUID NOT NULL,
    chanson_id VARCHAR(128) NOT NULL,
    PRIMARY KEY (soiree_id, chanson_id)
);

INSERT INTO karaoke_favori_chanson_sans_lieu (soiree_id, chanson_id)
SELECT soiree_id, chanson_id FROM karaoke_favori_chanson WHERE lieu_id IS NULL;

DELETE FROM karaoke_favori_chanson WHERE lieu_id IS NULL;

-- Les favoris historiques ne sont pas datés. Retenir celui de la Soirée créée le plus tôt,
-- puis départager les Soirées créées au même instant par leur identifiant.
WITH favoris_classes AS (
    SELECT f.soiree_id, f.chanson_id,
           row_number() OVER (PARTITION BY f.lieu_id, f.chanson_id ORDER BY s.creee_le, s.id) AS rang
    FROM karaoke_favori_chanson f
    JOIN soiree s ON s.id = f.soiree_id
)
DELETE FROM karaoke_favori_chanson f
USING favoris_classes c
WHERE f.soiree_id = c.soiree_id AND f.chanson_id = c.chanson_id AND c.rang > 1;

ALTER TABLE karaoke_favori_chanson
    DROP CONSTRAINT karaoke_favori_chanson_pkey,
    ALTER COLUMN soiree_id DROP NOT NULL,
    ADD PRIMARY KEY (lieu_id, chanson_id),
    ADD FOREIGN KEY (lieu_id) REFERENCES lieu (id);

UPDATE karaoke_favori_chanson SET soiree_id = NULL;

COMMENT ON COLUMN karaoke_favori_chanson.lieu_id IS 'Lieu qui possède le favori.';
COMMENT ON COLUMN karaoke_favori_chanson.soiree_id IS
    'Ancienne clé, plus écrite ; à supprimer par une migration ultérieure.';
