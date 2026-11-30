package fr.croustyquizz.quiz;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

public class SourceDeQuestionsJdbc implements SourceDeQuestions {

	private static final SecureRandom ALEA = new SecureRandom();

	private record QuestionRow(UUID id, String enonce, String categorie, String difficulte, UUID propositionJusteId, String anecdote) {}

	private record PropositionRow(UUID id, UUID questionId, String texte) {}

	private final JdbcClient jdbc;

	public SourceDeQuestionsJdbc(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<Question> tirer(List<String> categories, Difficulte difficulte, int nombre) {
		if (nombre <= 0) {
			return List.of();
		}

		StringBuilder sql = new StringBuilder("SELECT id, enonce, categorie, difficulte, proposition_juste_id, anecdote FROM quiz_question WHERE 1=1");
		Map<String, Object> params = new HashMap<>();

		if (categories != null && !categories.isEmpty()) {
			List<String> categoriesLower = categories.stream().map(c -> c.toLowerCase(Locale.ROOT)).toList();
			sql.append(" AND LOWER(categorie) IN (:categories)");
			params.put("categories", categoriesLower);
		}
		if (difficulte != null) {
			sql.append(" AND difficulte = :difficulte");
			params.put("difficulte", difficulte.name());
		}
		sql.append(" ORDER BY RANDOM() LIMIT :nombre");
		params.put("nombre", nombre);

		var spec = jdbc.sql(sql.toString());
		for (var entry : params.entrySet()) {
			spec.param(entry.getKey(), entry.getValue());
		}

		List<QuestionRow> rows = spec.query(QuestionRow.class).list();

		if (rows.size() < nombre) {
			int restant = nombre - rows.size();
			List<UUID> dejaTires = rows.stream().map(QuestionRow::id).toList();
			StringBuilder repliSql = new StringBuilder("SELECT id, enonce, categorie, difficulte, proposition_juste_id, anecdote FROM quiz_question WHERE 1=1");
			Map<String, Object> repliParams = new HashMap<>();
			if (!dejaTires.isEmpty()) {
				repliSql.append(" AND id NOT IN (:dejaTires)");
				repliParams.put("dejaTires", dejaTires);
			}
			repliSql.append(" ORDER BY RANDOM() LIMIT :restant");
			repliParams.put("restant", restant);

			var repliSpec = jdbc.sql(repliSql.toString());
			for (var entry : repliParams.entrySet()) {
				repliSpec.param(entry.getKey(), entry.getValue());
			}
			rows = new ArrayList<>(rows);
			rows.addAll(repliSpec.query(QuestionRow.class).list());
		}

		return assemblerQuestions(rows, true);
	}

	public List<Question> lister(String categorie, Difficulte difficulte) {
		StringBuilder sql = new StringBuilder("SELECT id, enonce, categorie, difficulte, proposition_juste_id, anecdote FROM quiz_question WHERE 1=1");
		Map<String, Object> params = new HashMap<>();

		if (categorie != null && !categorie.isBlank()) {
			sql.append(" AND LOWER(categorie) = :categorie");
			params.put("categorie", categorie.trim().toLowerCase(Locale.ROOT));
		}
		if (difficulte != null) {
			sql.append(" AND difficulte = :difficulte");
			params.put("difficulte", difficulte.name());
		}
		sql.append(" ORDER BY categorie, enonce");

		var spec = jdbc.sql(sql.toString());
		for (var entry : params.entrySet()) {
			spec.param(entry.getKey(), entry.getValue());
		}
		return assemblerQuestions(spec.query(QuestionRow.class).list(), false);
	}

	public boolean existe(UUID questionId) {
		Integer count = jdbc.sql("SELECT COUNT(*) FROM quiz_question WHERE id = :id")
				.param("id", questionId)
				.query(Integer.class)
				.single();
		return count != null && count > 0;
	}

	private List<Question> assemblerQuestions(List<QuestionRow> rows, boolean melangerPropositions) {
		if (rows.isEmpty()) {
			return List.of();
		}

		List<UUID> questionIds = rows.stream().map(QuestionRow::id).toList();
		List<PropositionRow> propRows = jdbc.sql("SELECT id, question_id, texte FROM quiz_proposition WHERE question_id IN (:qIds)")
				.param("qIds", questionIds)
				.query(PropositionRow.class)
				.list();

		Map<UUID, List<Proposition>> propositionsParQuestion = new HashMap<>();
		for (PropositionRow pr : propRows) {
			propositionsParQuestion.computeIfAbsent(pr.questionId(), k -> new ArrayList<>())
					.add(new Proposition(pr.id(), pr.texte()));
		}

		List<Question> questionsFinales = new ArrayList<>();
		for (QuestionRow qr : rows) {
			List<Proposition> props = new ArrayList<>(propositionsParQuestion.getOrDefault(qr.id(), List.of()));
			if (melangerPropositions && props.size() > 1) {
				Collections.shuffle(props, ALEA);
			}
			Difficulte diff = Difficulte.valueOf(qr.difficulte());
			questionsFinales.add(new Question(qr.id(), qr.enonce(), qr.categorie(), diff, props, qr.propositionJusteId()));
		}

		return questionsFinales;
	}

	@Transactional
	public void enregistrer(Question question) {
		jdbc.sql("""
				INSERT INTO quiz_question (id, enonce, categorie, difficulte, proposition_juste_id)
				VALUES (:id, :enonce, :categorie, :difficulte, :propositionJusteId)
				ON CONFLICT (id) DO UPDATE SET
					enonce = EXCLUDED.enonce,
					categorie = EXCLUDED.categorie,
					difficulte = EXCLUDED.difficulte,
					proposition_juste_id = EXCLUDED.proposition_juste_id
				""")
				.param("id", question.id())
				.param("enonce", question.enonce())
				.param("categorie", question.categorie())
				.param("difficulte", question.difficulte().name())
				.param("propositionJusteId", question.propositionJusteId())
				.update();

		jdbc.sql("DELETE FROM quiz_proposition WHERE question_id = :questionId")
				.param("questionId", question.id())
				.update();

		for (Proposition prop : question.propositions()) {
			jdbc.sql("INSERT INTO quiz_proposition (id, question_id, texte) VALUES (:id, :questionId, :texte)")
					.param("id", prop.id())
					.param("questionId", question.id())
					.param("texte", prop.texte())
					.update();
		}
	}

	@Transactional
	public boolean supprimer(UUID questionId) {
		int lignes = jdbc.sql("DELETE FROM quiz_question WHERE id = :id")
				.param("id", questionId)
				.update();
		return lignes > 0;
	}
}
