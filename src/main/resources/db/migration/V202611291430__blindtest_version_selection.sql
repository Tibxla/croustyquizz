-- Blind test (#295) : la Sélection composée porte une version, contrôlée à chaque remplacement pour qu'une édition
-- partie d'une Sélection dépassée n'écrase pas un changement plus récent.
ALTER TABLE blindtest_manche ADD COLUMN version_selection integer NOT NULL DEFAULT 0;
