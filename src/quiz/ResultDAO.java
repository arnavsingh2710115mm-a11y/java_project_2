package quiz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Data Access Object for scoring quiz attempts, storing immutable answer snapshots
 * inside JDBC transactions, and generating detailed performance reports.
 */
public class ResultDAO implements Repository<Attempt> {

    /**
     * Scores and saves a participant's attempt and per-question answer snapshots in a single
     * JDBC transaction, rolling back completely if any insert fails.
     *
     * @param participant authenticated Participant user
     * @param quiz quiz being submitted
     * @param answers map of zero-based question index to selected option index
     * @param timeUsed elapsed time in seconds
     * @return generated database attempt ID
     * @throws SQLException if a database error occurs
     */
    public int save(User participant, Quiz quiz, Map<Integer, Integer> answers, int timeUsed)
            throws SQLException {
        if (!participant.getRole().equals("Participant")) {
            throw new IllegalArgumentException("Participant access required.");
        }
        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("An empty quiz cannot be submitted.");
        }

        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int attemptId = saveInTransaction(connection, participant, quiz, answers, timeUsed);
                connection.commit();
                return attemptId;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /**
     * Saves an attempt and its answer snapshots using a caller-managed JDBC transaction
     * so web attempts and results commit atomically without duplicates.
     *
     * @param connection active JDBC connection with auto-commit disabled
     * @param participant authenticated Participant user
     * @param quiz quiz being submitted
     * @param answers map of zero-based question index to selected option index
     * @param timeUsed elapsed time in seconds
     * @return generated database attempt ID
     * @throws SQLException if a database error occurs
     */
    public int saveInTransaction(Connection connection, User participant, Quiz quiz,
                                 Map<Integer, Integer> answers, int timeUsed) throws SQLException {
        if (!participant.getRole().equals("Participant")) {
            throw new IllegalArgumentException("Participant access required.");
        }
        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("An empty quiz cannot be submitted.");
        }

        int score = 0;
        for (int i = 0; i < quiz.questions.size(); i++) {
            if (answers.getOrDefault(i, -1) == quiz.questions.get(i).correctAnswer) {
                score++;
            }
        }

        int attemptId;
        String insertAttemptSql =
            "INSERT INTO attempts(participant_id, quiz_id, quiz_title, score, total, time_used) "
                + "VALUES(?, ?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(
                insertAttemptSql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, participant.getId());
            stmt.setInt(2, quiz.id);
            stmt.setString(3, quiz.title);
            stmt.setInt(4, score);
            stmt.setInt(5, quiz.questions.size());
            stmt.setInt(6, timeUsed);
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                keys.next();
                attemptId = keys.getInt(1);
            }
        }

        String insertAnswerSql =
            "INSERT INTO answers(attempt_id, position, question_text, options_text, "
                + "selected_answer, correct_answer, explanation) VALUES(?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(insertAnswerSql)) {
            for (int i = 0; i < quiz.questions.size(); i++) {
                Question question = quiz.questions.get(i);
                StringBuilder optionsBuilder = new StringBuilder();
                for (int j = 0; j < 4; j++) {
                    optionsBuilder.append((char) ('A' + j))
                        .append(". ")
                        .append(question.options[j])
                        .append("\n");
                }
                stmt.setInt(1, attemptId);
                stmt.setInt(2, i);
                stmt.setString(3, question.text);
                stmt.setString(4, optionsBuilder.toString());
                stmt.setInt(5, answers.getOrDefault(i, -1));
                stmt.setInt(6, question.correctAnswer);
                stmt.setString(7, question.explanation);
                stmt.executeUpdate();
            }
        }
        return attemptId;
    }

    /**
     * Lists attempts visible to the given user (Participant sees own, Creator sees attempts
     * on own quizzes, Admin sees all attempts).
     *
     * @param viewer authenticated user
     * @return list of attempts ordered newest first
     * @throws SQLException if a database error occurs
     */
    @Override
    public List<Attempt> findAll(User viewer) throws SQLException {
        String sql = "SELECT a.*, u.name FROM attempts a "
            + "JOIN users u ON a.participant_id = u.id "
            + "JOIN quizzes q ON a.quiz_id = q.id";
        if (viewer.getRole().equals("Participant")) {
            sql += " WHERE a.participant_id = ?";
        }
        if (viewer.getRole().equals("Creator")) {
            sql += " WHERE q.creator_id = ?";
        }
        sql += " ORDER BY a.id DESC";

        List<Attempt> attempts = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (!viewer.getRole().equals("Admin")) {
                statement.setInt(1, viewer.getId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    attempts.add(new Attempt(
                        resultSet.getInt("id"),
                        resultSet.getString("name"),
                        resultSet.getString("quiz_title"),
                        resultSet.getInt("score"),
                        resultSet.getInt("total"),
                        resultSet.getInt("time_used"),
                        resultSet.getString("finished_at")
                    ));
                }
            }
        }
        return attempts;
    }

    /**
     * Formats a plain-text question-by-question performance report for the desktop GUI.
     *
     * @param viewer authenticated user requesting the report
     * @param id attempt ID
     * @return formatted report text
     * @throws SQLException if a database error occurs
     */
    public String report(User viewer, int id) throws SQLException {
        Attempt attempt = null;
        for (Attempt item : findAll(viewer)) {
            if (item.id == id) {
                attempt = item;
            }
        }
        if (attempt == null) {
            throw new IllegalArgumentException("You cannot view this result.");
        }

        StringBuilder report = new StringBuilder();
        report.append(attempt.quizTitle)
            .append("\nParticipant: ").append(attempt.participant)
            .append("\nScore: ").append(attempt.score).append(" / ").append(attempt.total)
            .append(String.format(" (%.1f%%)", attempt.percentage()))
            .append("\nTime used: ").append(attempt.seconds).append(" seconds")
            .append("\nSubmitted: ").append(attempt.finishedAt)
            .append("\n\n");

        String answerSql = "SELECT * FROM answers WHERE attempt_id = ? ORDER BY position";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(answerSql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    int selected = resultSet.getInt("selected_answer");
                    int correct = resultSet.getInt("correct_answer");
                    String selectedLabel = (selected == -1)
                        ? "Unanswered"
                        : String.valueOf((char) ('A' + selected));
                    String outcome = (selected == correct) ? "Correct" : "Incorrect / unanswered";

                    report.append(resultSet.getInt("position") + 1)
                        .append(". ").append(resultSet.getString("question_text"))
                        .append("\n").append(resultSet.getString("options_text"))
                        .append("Your answer: ").append(selectedLabel)
                        .append(" | Correct: ").append((char) ('A' + correct))
                        .append(" | ").append(outcome)
                        .append("\nExplanation: ").append(resultSet.getString("explanation"))
                        .append("\n\n");
                }
            }
        }
        return report.toString();
    }
}
