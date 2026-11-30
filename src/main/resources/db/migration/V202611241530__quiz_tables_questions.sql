-- Tables de la banque de questions pour le mode Quiz
CREATE TABLE quiz_question (
    id UUID PRIMARY KEY,
    enonce TEXT NOT NULL,
    categorie VARCHAR(100) NOT NULL,
    difficulte VARCHAR(32) NOT NULL CHECK (difficulte IN ('FACILE', 'MOYENNE', 'DIFFICILE')),
    proposition_juste_id UUID NOT NULL,
    anecdote TEXT
);

CREATE INDEX idx_quiz_question_categorie ON quiz_question (categorie);
CREATE INDEX idx_quiz_question_difficulte ON quiz_question (difficulte);

CREATE TABLE quiz_proposition (
    id UUID PRIMARY KEY,
    question_id UUID NOT NULL REFERENCES quiz_question(id) ON DELETE CASCADE,
    texte TEXT NOT NULL
);

CREATE INDEX idx_quiz_proposition_question_id ON quiz_proposition (question_id);
