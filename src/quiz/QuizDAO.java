package quiz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Data Access Object for quiz persistence, transactional question storage,
 * and the Creator-to-Admin approval workflow.
 */
public class QuizDAO implements DatabaseOperations<Quiz> {

    /**
     * Lists quizzes visible to the given user role (Admin sees all, Creator sees own,
     * Participant sees only Approved quizzes).
     *
     * @param viewer authenticated user
     * @return list of quizzes ordered newest first
     * @throws SQLException if a database error occurs
     */
    @Override
    public List<Quiz> findAll(User viewer) throws SQLException {
        String sql = "SELECT * FROM quizzes";
        if (viewer.getRole().equals("Creator")) {
            sql += " WHERE creator_id = ?";
        }
        if (viewer.getRole().equals("Participant")) {
            sql += " WHERE status = 'Approved'";
        }
        sql += " ORDER BY id DESC";

        List<Quiz> quizzes = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (viewer.getRole().equals("Creator")) {
                statement.setInt(1, viewer.getId());
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    quizzes.add(readQuiz(resultSet));
                }
            }
        }
        return quizzes;
    }

    /**
     * Loads a single quiz together with its ordered list of questions, enforcing role visibility.
     *
     * @param viewer authenticated user
     * @param id quiz ID
     * @return loaded {@link Quiz} with all questions populated
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if no quiz exists with the given ID
     */
    public Quiz load(User viewer, int id) throws SQLException, QuizNotFoundException {
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement quizStmt = connection.prepareStatement("SELECT * FROM quizzes WHERE id = ?")) {
            quizStmt.setInt(1, id);
            Quiz quiz;
            try (ResultSet resultSet = quizStmt.executeQuery()) {
                if (!resultSet.next()) {
                    throw new QuizNotFoundException(id);
                }
                quiz = readQuiz(resultSet);
            }

            if (viewer.getRole().equals("Creator") && quiz.creatorId != viewer.getId()) {
                throw new IllegalArgumentException("You can only access your own quizzes.");
            }
            if (viewer.getRole().equals("Participant") && !quiz.status.equals("Approved")) {
                throw new IllegalArgumentException("This quiz is not available for participants.");
            }

            String questionSql = "SELECT * FROM questions WHERE quiz_id = ? ORDER BY position";
            try (PreparedStatement questionStmt = connection.prepareStatement(questionSql)) {
                questionStmt.setInt(1, id);
                try (ResultSet resultSet = questionStmt.executeQuery()) {
                    while (resultSet.next()) {
                        String[] options = new String[]{
                            resultSet.getString("option_a"),
                            resultSet.getString("option_b"),
                            resultSet.getString("option_c"),
                            resultSet.getString("option_d")
                        };
                        quiz.questions.add(new Question(
                            resultSet.getString("question_text"),
                            options,
                            resultSet.getInt("correct_answer"),
                            resultSet.getString("explanation")
                        ));
                    }
                }
            }
            return quiz;
        }
    }

    /**
     * Atomically creates or updates a quiz and all of its questions in a single JDBC transaction.
     * Any failure rolls back all changes so no partial quiz state is stored.
     *
     * @param actor acting Creator or Admin
     * @param quiz quiz model to save
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if updating a quiz that no longer exists
     */
    @Override
    public void save(User actor, Quiz quiz) throws SQLException, QuizNotFoundException {
        if (actor.getRole().equals("Participant")) {
            throw new IllegalArgumentException("Creator or Admin access required.");
        }
        if (quiz.id != 0) {
            requireOwner(actor, load(actor, quiz.id));
        }
        if (quiz.title.trim().isEmpty() || quiz.title.trim().length() > 150
                || quiz.category.trim().isEmpty() || quiz.category.trim().length() > 80) {
            throw new IllegalArgumentException(
                "Enter a title (up to 150 characters) and category (up to 80)."
            );
        }
        if (quiz.durationSeconds < 10 || quiz.durationSeconds > 7200) {
            throw new IllegalArgumentException("Duration must be 10 to 7200 seconds.");
        }

        int savedId = quiz.id;
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (savedId == 0) {
                    String insertQuizSql =
                        "INSERT INTO quizzes(creator_id, title, category, duration_seconds, status) "
                            + "VALUES(?, ?, ?, ?, 'Draft')";
                    try (PreparedStatement stmt = connection.prepareStatement(
                            insertQuizSql, Statement.RETURN_GENERATED_KEYS)) {
                        stmt.setInt(1, actor.getId());
                        stmt.setString(2, quiz.title.trim());
                        stmt.setString(3, quiz.category.trim());
                        stmt.setInt(4, quiz.durationSeconds);
                        stmt.executeUpdate();
                        try (ResultSet keys = stmt.getGeneratedKeys()) {
                            keys.next();
                            savedId = keys.getInt(1);
                        }
                    }
                } else {
                    String updateQuizSql =
                        "UPDATE quizzes SET title = ?, category = ?, duration_seconds = ?, "
                            + "status = 'Draft', review_note = '' WHERE id = ?";
                    try (PreparedStatement stmt = connection.prepareStatement(updateQuizSql)) {
                        stmt.setString(1, quiz.title.trim());
                        stmt.setString(2, quiz.category.trim());
                        stmt.setInt(3, quiz.durationSeconds);
                        stmt.setInt(4, savedId);
                        stmt.executeUpdate();
                    }
                    try (PreparedStatement deleteStmt = connection.prepareStatement(
                            "DELETE FROM questions WHERE quiz_id = ?")) {
                        deleteStmt.setInt(1, savedId);
                        deleteStmt.executeUpdate();
                    }
                }

                String insertQuestionSql =
                    "INSERT INTO questions(quiz_id, position, question_text, option_a, option_b, "
                        + "option_c, option_d, correct_answer, explanation) VALUES(?, ?, ?, ?, ?, ?, ?, ?, ?)";
                try (PreparedStatement stmt = connection.prepareStatement(insertQuestionSql)) {
                    int position = 0;
                    for (Question question : quiz.questions) {
                        stmt.setInt(1, savedId);
                        stmt.setInt(2, position++);
                        stmt.setString(3, question.text);
                        for (int i = 0; i < 4; i++) {
                            stmt.setString(4 + i, question.options[i]);
                        }
                        stmt.setInt(8, question.correctAnswer);
                        stmt.setString(9, question.explanation);
                        stmt.executeUpdate();
                    }
                }

                connection.commit();
                quiz.id = savedId;
                quiz.status = "Draft";
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /**
     * Updates an existing quiz and replaces its questions atomically.
     *
     * @param actor acting Creator or Admin
     * @param quiz existing quiz with positive ID
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if the quiz no longer exists
     */
    @Override
    public void update(User actor, Quiz quiz) throws SQLException, QuizNotFoundException {
        if (quiz.id <= 0) {
            throw new IllegalArgumentException("Save a new quiz before updating it.");
        }
        save(actor, quiz);
    }

    /**
     * Moves a Draft or Rejected quiz with at least one question into Pending review status.
     *
     * @param actor quiz owner or Admin
     * @param id quiz ID
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if the quiz no longer exists
     */
    public void submit(User actor, int id) throws SQLException, QuizNotFoundException {
        Quiz quiz = load(actor, id);
        requireOwner(actor, quiz);
        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("Add at least one question before submitting.");
        }
        if (!quiz.status.equals("Draft") && !quiz.status.equals("Rejected")) {
            throw new IllegalArgumentException("Only draft or rejected quizzes can be submitted.");
        }
        changeStatus(id, "Pending", "");
    }

    /**
     * Approves or rejects a Pending quiz with an optional review note (Administrator only).
     *
     * @param admin acting administrator
     * @param id quiz ID
     * @param approve {@code true} to approve, {@code false} to reject
     * @param note review feedback note
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if the quiz no longer exists
     */
    public void review(User admin, int id, boolean approve, String note)
            throws SQLException, QuizNotFoundException {
        UserDAO.requireAdmin(admin);
        Quiz quiz = load(admin, id);
        if (!quiz.status.equals("Pending")) {
            throw new IllegalArgumentException("Select a pending quiz to review.");
        }
        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("The quiz has no questions.");
        }
        if (note.length() > 500) {
            throw new IllegalArgumentException("Review note limit: 500 characters.");
        }
        changeStatus(id, approve ? "Approved" : "Rejected", note);
    }

    /**
     * Deletes an unused quiz owned by the acting user (or any unused quiz for an Admin).
     *
     * @param actor acting Creator or Admin
     * @param id quiz ID to delete
     * @throws SQLException if a database error or foreign-key constraint occurs
     * @throws QuizNotFoundException if the quiz no longer exists
     */
    @Override
    public void delete(User actor, int id) throws SQLException, QuizNotFoundException {
        requireOwner(actor, load(actor, id));
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM quizzes WHERE id = ?")) {
            statement.setInt(1, id);
            statement.executeUpdate();
        }
    }

    private void changeStatus(int id, String status, String note) throws SQLException {
        String sql = "UPDATE quizzes SET status = ?, review_note = ? WHERE id = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status);
            statement.setString(2, note);
            statement.setInt(3, id);
            statement.executeUpdate();
        }
    }

    private void requireOwner(User actor, Quiz quiz) {
        boolean isAdmin = actor.getRole().equals("Admin");
        boolean isOwnerCreator = actor.getRole().equals("Creator") && quiz.creatorId == actor.getId();
        if (!isAdmin && !isOwnerCreator) {
            throw new IllegalArgumentException("Only the owner or an admin can manage this quiz.");
        }
    }

    private Quiz readQuiz(ResultSet resultSet) throws SQLException {
        Quiz quiz = new Quiz(
            resultSet.getInt("id"),
            resultSet.getInt("creator_id"),
            resultSet.getString("title"),
            resultSet.getString("category"),
            resultSet.getInt("duration_seconds"),
            resultSet.getString("status")
        );
        quiz.reviewNote = resultSet.getString("review_note");
        return quiz;
    }
}
