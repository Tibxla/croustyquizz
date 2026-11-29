-- Blind test (#295) : une Sélection composée par l'Animateur commence vide et compte au plus 50 Morceaux.
ALTER TABLE blindtest_manche DROP CONSTRAINT blindtest_manche_selection_check;
ALTER TABLE blindtest_manche ADD CONSTRAINT blindtest_manche_selection_check
    CHECK (jsonb_typeof(selection) = 'array' AND jsonb_array_length(selection) BETWEEN 0 AND 50);
