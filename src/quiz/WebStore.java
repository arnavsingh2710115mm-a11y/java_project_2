/*
 * Kept for Review 2: required by QuizMaintenanceService, BaseServlet,
 * DashboardServlet, QuizServlet, ResultServlet, and ProjectTest.
 */
package quiz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side, durable storage helper for web quiz attempts, safe view projections,
 * and report generation. Ensures answer keys are never exposed to participants during active quizzes.
 * <p>
 * Kept for Review 2 because {@link QuizMaintenanceService}, {@link quiz.servlet.BaseServlet},
 * {@link quiz.servlet.DashboardServlet}, {@link quiz.servlet.QuizServlet},
 * {@link quiz.servlet.ResultServlet}, and {@code ProjectTest} depend on it.
 */
public final class WebStore {

    private WebStore() {
        // Utility class
    }

    /**
     * Initializes the web session and active-attempt tables from {@code database/web-schema.sql}.
     *
     * @throws Exception if the SQL script cannot be read or executed
     */
    public static void initialize() throws Exception {
        String schema = Database.loadSqlScript("database/web-schema.sql");
        try (Connection connection = DatabaseConnection.getConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : schema.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
    }

    /**
     * Converts a polymorphic {@link User} into a safe map including role permissions.
     */
    public static Map<String, Object> user(User user) {
        return Map.of(
            "id", user.getId(),
            "name", user.getName(),
            "email", user.getEmail(),
            "role", user.getRole(),
            "permissions", user.getPermissions()
        );
    }

    /**
     * Looks up a user by ID using an existing JDBC connection.
     */
    public static User findUser(Connection connection, int id) throws SQLException {
        try (PreparedStatement stmt = connection.prepareStatement("SELECT * FROM users WHERE id = ?")) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Account no longer exists.");
                }
                return User.fromRole(id, rs.getString("name"), rs.getString("email"), rs.getString("role"));
            }
        }
    }

    /**
     * Serializes a {@link Quiz} into a map, optionally excluding answer keys for participants.
     */
    public static Map<String, Object> quiz(Quiz quiz, boolean includeAnswers) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", quiz.id);
        data.put("creatorId", quiz.creatorId);
        data.put("title", quiz.title);
        data.put("category", quiz.category);
        data.put("durationSeconds", quiz.durationSeconds);
        data.put("status", quiz.status);
        data.put("reviewNote", quiz.reviewNote);

        List<Object> questions = new ArrayList<>();
        for (Question question : quiz.questions) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("text", question.text);
            item.put("options", question.options);
            if (includeAnswers) {
                item.put("correctAnswer", question.correctAnswer);
                item.put("explanation", question.explanation);
            }
            questions.add(item);
        }
        data.put("questions", questions);
        return data;
    }

    /**
     * Reconstructs a validated {@link Quiz} model from a decoded JSON map.
     */
    public static Quiz decodeQuiz(Map<String, Object> data) {
        Quiz quiz = new Quiz(
            Json.number(data, "id"),
            Json.number(data, "creatorId"),
            Json.string(data, "title"),
            Json.string(data, "category"),
            Json.number(data, "durationSeconds"),
            Json.string(data, "status")
        );
        if (!(data.get("questions") instanceof List<?> questions) || questions.size() > 100) {
            throw new IllegalArgumentException("Use at most 100 questions.");
        }
        for (Object value : questions) {
            Map<String, Object> item = Json.object(value);
            if (!(item.get("options") instanceof List<?> options) || options.size() != 4) {
                throw new IllegalArgumentException("Each question needs four options.");
            }
            String[] optionTexts = new String[4];
            for (int i = 0; i < 4; i++) {
                if (!(options.get(i) instanceof String optionText)) {
                    throw new IllegalArgumentException("Invalid option.");
                }
                optionTexts[i] = optionText;
            }
            quiz.questions.add(new Question(
                Json.string(item, "text"),
                optionTexts,
                Json.number(item, "correctAnswer"),
                Json.string(item, "explanation")
            ));
        }
        return quiz;
    }

    /**
     * Starts or resumes a durable timed attempt for a participant in a single SQL transaction.
     */
    public static synchronized Map<String, Object> start(User user, int quizId)
            throws SQLException, QuizNotFoundException {
        if (!user.getRole().equals("Participant")) {
            throw new IllegalArgumentException("Log in as a participant to attempt a quiz.");
        }
        Quiz quiz = new QuizDAO().load(user, quizId);
        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("This quiz has no questions.");
        }

        String attemptUuid = null;
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement lock = connection.prepareStatement(
                        "SELECT id FROM users WHERE id = ? FOR UPDATE")) {
                    lock.setInt(1, user.getId());
                    lock.executeQuery().close();
                }
                try (PreparedStatement lookup = connection.prepareStatement(
                        "SELECT id FROM web_attempts WHERE participant_id = ? AND quiz_id = ? "
                            + "AND result_id IS NULL ORDER BY started DESC")) {
                    lookup.setInt(1, user.getId());
                    lookup.setInt(2, quizId);
                    try (ResultSet rs = lookup.executeQuery()) {
                        if (rs.next()) {
                            attemptUuid = rs.getString(1);
                        }
                    }
                }
                if (attemptUuid == null) {
                    attemptUuid = UUID.randomUUID().toString();
                    long started = System.currentTimeMillis();
                    try (PreparedStatement insert = connection.prepareStatement(
                            "INSERT INTO web_attempts(id, participant_id, quiz_id, snapshot, answers, started, deadline) "
                                + "VALUES(?, ?, ?, ?, ?, ?, ?)")) {
                        insert.setString(1, attemptUuid);
                        insert.setInt(2, user.getId());
                        insert.setInt(3, quiz.id);
                        insert.setString(4, Json.write(quiz(quiz, true)));
                        insert.setString(5, "{}");
                        insert.setLong(6, started);
                        insert.setLong(7, started + quiz.durationSeconds * 1000L);
                        insert.executeUpdate();
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
        return access(user, attemptUuid, null, false);
    }

    /**
     * Reads, saves an answer to, or submits an active timed attempt using row-level locking
     * so concurrent expiry and manual submission always produce exactly one result.
     */
    public static synchronized Map<String, Object> access(
            User user, String id, Map<String, Object> selection, boolean submit) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement stmt = connection.prepareStatement(
                    "SELECT * FROM web_attempts WHERE id = ? FOR UPDATE")) {
                stmt.setString(1, id);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()
                            || rs.getInt("participant_id") != user.getId()
                            || !user.getRole().equals("Participant")) {
                        throw new IllegalArgumentException("You cannot access this attempt.");
                    }

                    Quiz quiz = decodeQuiz(Json.object(Json.parse(rs.getString("snapshot"))));
                    Map<String, Object> saved = Json.object(Json.parse(rs.getString("answers")));
                    Map<Integer, Integer> answers = new LinkedHashMap<>();
                    for (Map.Entry<String, Object> entry : saved.entrySet()) {
                        answers.put(Integer.parseInt(entry.getKey()), ((Number) entry.getValue()).intValue());
                    }

                    long deadline = rs.getLong("deadline");
                    long started = rs.getLong("started");
                    long now = System.currentTimeMillis();
                    Integer resultId = (Integer) rs.getObject("result_id");

                    if (resultId == null) {
                        if (selection != null && now < deadline) {
                            int index = Json.number(selection, "question");
                            int option = Json.number(selection, "option");
                            if (index < 0 || index >= quiz.questions.size() || option < 0 || option > 3) {
                                throw new IllegalArgumentException("Invalid answer.");
                            }
                            answers.put(index, option);
                        }
                        if (submit || now >= deadline) {
                            int elapsed = (int) Math.min(quiz.durationSeconds, (now - started) / 1000);
                            resultId = new ResultDAO().saveInTransaction(connection, user, quiz, answers, elapsed);
                        }
                        try (PreparedStatement update = connection.prepareStatement(
                                "UPDATE web_attempts SET answers = ?, result_id = ? WHERE id = ?")) {
                            update.setString(1, Json.write(answers));
                            if (resultId == null) {
                                update.setNull(2, Types.INTEGER);
                            } else {
                                update.setInt(2, resultId);
                            }
                            update.setString(3, id);
                            update.executeUpdate();
                        }
                    }

                    connection.commit();
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("id", id);
                    out.put("quiz", quiz(quiz, false));
                    out.put("answers", answers);
                    out.put("deadline", deadline);
                    out.put("serverNow", now);
                    out.put("resultId", resultId);
                    return out;
                }
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /**
     * Automatically submits any overdue active web attempts whose deadline has passed.
     */
    public static void expire() throws SQLException {
        List<String> ids = new ArrayList<>();
        List<Integer> participantIds = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement stmt = connection.prepareStatement(
                 "SELECT id, participant_id FROM web_attempts WHERE result_id IS NULL AND deadline <= ?")) {
            stmt.setLong(1, System.currentTimeMillis());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString(1));
                    participantIds.add(rs.getInt(2));
                }
            }
        }
        for (int i = 0; i < ids.size(); i++) {
            try (Connection connection = DatabaseConnection.getConnection()) {
                User participant = findUser(connection, participantIds.get(i));
                if (participant.getRole().equals("Participant")) {
                    access(participant, ids.get(i), null, true);
                }
            }
        }
    }

    /**
     * Ensures no participant currently has an in-progress web attempt on the given quiz.
     */
    public static void requireNoActiveQuiz(int quizId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement stmt = connection.prepareStatement(
                 "SELECT COUNT(*) FROM web_attempts WHERE quiz_id = ? AND result_id IS NULL")) {
            stmt.setInt(1, quizId);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    throw new IllegalArgumentException(
                        "A participant is attempting this quiz. Wait until their attempt finishes."
                    );
                }
            }
        }
    }

    /**
     * Ensures the given user does not currently have an active web attempt in progress.
     */
    public static void requireNoActiveUser(int userId) throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement stmt = connection.prepareStatement(
                 "SELECT COUNT(*) FROM web_attempts WHERE participant_id = ? AND result_id IS NULL")) {
            stmt.setInt(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    throw new IllegalArgumentException(
                        "This participant has an active attempt. Wait until it finishes."
                    );
                }
            }
        }
    }

    /**
     * Converts an {@link Attempt} summary into a structured map.
     */
    public static Map<String, Object> result(Attempt attempt) {
        return Map.of(
            "id", attempt.id,
            "participant", attempt.participant,
            "quizTitle", attempt.quizTitle,
            "score", attempt.score,
            "total", attempt.total,
            "seconds", attempt.seconds,
            "finishedAt", attempt.finishedAt,
            "percentage", attempt.percentage()
        );
    }

    /**
     * Builds a question-by-question attempt report using a generic {@link DataRepository} index
     * to verify role-based visibility before fetching stored answer snapshots.
     */
    public static Map<String, Object> report(User user, int id) throws SQLException {
        DataRepository<Attempt> visibleResults = new DataRepository<>();
        for (Attempt item : new ResultDAO().findAll(user)) {
            visibleResults.put(item.id, item);
        }
        Attempt attempt = visibleResults.findById(id);
        if (attempt == null) {
            throw new IllegalArgumentException("You cannot view this result.");
        }

        Map<String, Object> out = new LinkedHashMap<>(result(attempt));
        List<Object> answers = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement stmt = connection.prepareStatement(
                 "SELECT * FROM answers WHERE attempt_id = ? ORDER BY position")) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    answers.add(Map.of(
                        "text", rs.getString("question_text"),
                        "optionsText", rs.getString("options_text"),
                        "selectedAnswer", rs.getInt("selected_answer"),
                        "correctAnswer", rs.getInt("correct_answer"),
                        "explanation", rs.getString("explanation")
                    ));
                }
            }
        }
        out.put("answers", answers);
        return out;
    }
}
