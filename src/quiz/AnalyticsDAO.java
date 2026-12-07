package quiz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JDBC analytics and leaderboard Data Access Object (Review 2 Innovation feature).
 * Computes ranked participant leaderboards, per-quiz pass rates, dashboard KPIs,
 * and quiz category distributions using parameterized PreparedStatements.
 */
public class AnalyticsDAO {

    /** Minimum score percentage required to count an attempt as passed. */
    public static final double PASS_THRESHOLD_PERCENT = 60.0;

    /** Immutable row representing one ranked entry on the leaderboard. */
    public static final class LeaderboardEntry {

        private final int rank;
        private final String participantName;
        private final String quizTitle;
        private final int score;
        private final int total;
        private final double percentage;
        private final int timeUsedSeconds;
        private final String finishedAt;

        /**
         * Creates a ranked leaderboard row.
         */
        public LeaderboardEntry(int rank, String participantName, String quizTitle,
                                int score, int total, double percentage,
                                int timeUsedSeconds, String finishedAt) {
            this.rank = rank;
            this.participantName = participantName;
            this.quizTitle = quizTitle;
            this.score = score;
            this.total = total;
            this.percentage = percentage;
            this.timeUsedSeconds = timeUsedSeconds;
            this.finishedAt = finishedAt;
        }

        /** Returns the 1-based leaderboard rank. */
        public int getRank() {
            return rank;
        }

        /** Returns the participant's display name. */
        public String getParticipantName() {
            return participantName;
        }

        /** Returns the title of the attempted quiz. */
        public String getQuizTitle() {
            return quizTitle;
        }

        /** Returns the number of correct answers. */
        public int getScore() {
            return score;
        }

        /** Returns the total number of questions. */
        public int getTotal() {
            return total;
        }

        /** Returns the percentage score (0.0 to 100.0). */
        public double getPercentage() {
            return percentage;
        }

        /** Returns the elapsed attempt duration in seconds. */
        public int getTimeUsedSeconds() {
            return timeUsedSeconds;
        }

        /** Returns the formatted completion timestamp. */
        public String getFinishedAt() {
            return finishedAt;
        }
    }

    /** Immutable row representing aggregate analytics for a single quiz. */
    public static final class QuizStat {

        private final int quizId;
        private final String quizTitle;
        private final String category;
        private final int totalAttempts;
        private final double averagePercentage;
        private final double highestPercentage;
        private final double passRate;

        /**
         * Creates an aggregate statistics row for a quiz.
         */
        public QuizStat(int quizId, String quizTitle, String category, int totalAttempts,
                        double averagePercentage, double highestPercentage, double passRate) {
            this.quizId = quizId;
            this.quizTitle = quizTitle;
            this.category = category;
            this.totalAttempts = totalAttempts;
            this.averagePercentage = averagePercentage;
            this.highestPercentage = highestPercentage;
            this.passRate = passRate;
        }

        /** Returns the quiz ID. */
        public int getQuizId() {
            return quizId;
        }

        /** Returns the quiz title. */
        public String getQuizTitle() {
            return quizTitle;
        }

        /** Returns the quiz category. */
        public String getCategory() {
            return category;
        }

        /** Returns total recorded attempts for this quiz. */
        public int getTotalAttempts() {
            return totalAttempts;
        }

        /** Returns the average score percentage across all attempts. */
        public double getAveragePercentage() {
            return averagePercentage;
        }

        /** Returns the highest score percentage recorded for this quiz. */
        public double getHighestPercentage() {
            return highestPercentage;
        }

        /** Returns the percentage of attempts scoring at least 60%. */
        public double getPassRate() {
            return passRate;
        }
    }

    /** Immutable platform-wide summary metrics shown on the dashboard. */
    public static final class PlatformSummary {

        private final int totalUsers;
        private final int totalQuizzes;
        private final int approvedQuizzes;
        private final int pendingQuizzes;
        private final int totalAttempts;
        private final double averagePercentage;

        /**
         * Creates a platform-wide KPI snapshot.
         */
        public PlatformSummary(int totalUsers, int totalQuizzes, int approvedQuizzes,
                               int pendingQuizzes, int totalAttempts, double averagePercentage) {
            this.totalUsers = totalUsers;
            this.totalQuizzes = totalQuizzes;
            this.approvedQuizzes = approvedQuizzes;
            this.pendingQuizzes = pendingQuizzes;
            this.totalAttempts = totalAttempts;
            this.averagePercentage = averagePercentage;
        }

        /** Returns total registered users. */
        public int getTotalUsers() {
            return totalUsers;
        }

        /** Returns total quizzes in all statuses. */
        public int getTotalQuizzes() {
            return totalQuizzes;
        }

        /** Returns total approved quizzes. */
        public int getApprovedQuizzes() {
            return approvedQuizzes;
        }

        /** Returns total quizzes waiting for admin review. */
        public int getPendingQuizzes() {
            return pendingQuizzes;
        }

        /** Returns total completed attempts. */
        public int getTotalAttempts() {
            return totalAttempts;
        }

        /** Returns overall average percentage score across all attempts. */
        public double getAveragePercentage() {
            return averagePercentage;
        }
    }

    /**
     * Fetches the top-ranked quiz attempts, optionally filtered to a single quiz.
     * Ties in percentage are broken by fastest completion time and then earliest finish.
     *
     * @param quizIdFilter optional quiz ID filter, or {@code null} for all quizzes
     * @param limit maximum number of leaderboard entries to return
     * @return ordered list of ranked leaderboard entries
     * @throws SQLException if a database error occurs
     */
    public List<LeaderboardEntry> getLeaderboard(Integer quizIdFilter, int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        StringBuilder sql = new StringBuilder(
            "SELECT u.name AS participant_name, a.quiz_title, a.score, a.total, "
                + "(100.0 * a.score / a.total) AS pct, a.time_used, a.finished_at "
                + "FROM attempts a "
                + "JOIN users u ON a.participant_id = u.id "
        );
        if (quizIdFilter != null && quizIdFilter > 0) {
            sql.append("WHERE a.quiz_id = ? ");
        }
        sql.append("ORDER BY pct DESC, a.time_used ASC, a.id ASC LIMIT ?");

        List<LeaderboardEntry> entries = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            int paramIndex = 1;
            if (quizIdFilter != null && quizIdFilter > 0) {
                statement.setInt(paramIndex++, quizIdFilter);
            }
            statement.setInt(paramIndex, safeLimit);

            try (ResultSet rs = statement.executeQuery()) {
                int rank = 1;
                while (rs.next()) {
                    entries.add(new LeaderboardEntry(
                        rank++,
                        rs.getString("participant_name"),
                        rs.getString("quiz_title"),
                        rs.getInt("score"),
                        rs.getInt("total"),
                        rs.getDouble("pct"),
                        rs.getInt("time_used"),
                        rs.getString("finished_at")
                    ));
                }
            }
        }
        return entries;
    }

    /**
     * Computes attempt count, average percentage, highest percentage, and pass rate
     * (percentage >= 60%) for every quiz that has at least one submitted attempt.
     *
     * @return list of per-quiz analytics ordered by attempt count descending
     * @throws SQLException if a database error occurs
     */
    public List<QuizStat> getQuizStats() throws SQLException {
        String sql = "SELECT q.id, q.title, q.category, "
            + "COUNT(a.id) AS total_attempts, "
            + "AVG(100.0 * a.score / a.total) AS avg_pct, "
            + "MAX(100.0 * a.score / a.total) AS max_pct, "
            + "AVG(CASE WHEN (100.0 * a.score / a.total) >= ? THEN 100.0 ELSE 0.0 END) AS pass_rate "
            + "FROM quizzes q "
            + "JOIN attempts a ON a.quiz_id = q.id "
            + "GROUP BY q.id, q.title, q.category "
            + "ORDER BY total_attempts DESC, avg_pct DESC";

        List<QuizStat> stats = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDouble(1, PASS_THRESHOLD_PERCENT);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    stats.add(new QuizStat(
                        rs.getInt("id"),
                        rs.getString("title"),
                        rs.getString("category"),
                        rs.getInt("total_attempts"),
                        rs.getDouble("avg_pct"),
                        rs.getDouble("max_pct"),
                        rs.getDouble("pass_rate")
                    ));
                }
            }
        }
        return stats;
    }

    /**
     * Loads summary KPI counts for the dashboard overview cards.
     *
     * @return aggregate platform summary metrics
     * @throws SQLException if a database error occurs
     */
    public PlatformSummary getPlatformSummary() throws SQLException {
        int totalUsers = 0;
        int totalQuizzes = 0;
        int approvedQuizzes = 0;
        int pendingQuizzes = 0;
        int totalAttempts = 0;
        double averagePercentage = 0.0;

        try (Connection connection = DatabaseConnection.getConnection()) {
            totalUsers = querySingleInt(connection, "SELECT COUNT(*) FROM users");
            totalQuizzes = querySingleInt(connection, "SELECT COUNT(*) FROM quizzes");
            approvedQuizzes = querySingleInt(connection, "SELECT COUNT(*) FROM quizzes WHERE status = 'Approved'");
            pendingQuizzes = querySingleInt(connection, "SELECT COUNT(*) FROM quizzes WHERE status = 'Pending'");
            totalAttempts = querySingleInt(connection, "SELECT COUNT(*) FROM attempts");

            String avgSql = "SELECT COALESCE(AVG(100.0 * score / total), 0.0) FROM attempts";
            try (PreparedStatement statement = connection.prepareStatement(avgSql);
                 ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    averagePercentage = rs.getDouble(1);
                }
            }
        }
        return new PlatformSummary(
            totalUsers, totalQuizzes, approvedQuizzes, pendingQuizzes, totalAttempts, averagePercentage
        );
    }

    /**
     * Lists all quizzes that have at least one attempt, for populating the leaderboard filter dropdown.
     *
     * @return list of quizzes with recorded attempts
     * @throws SQLException if a database error occurs
     */
    public List<Quiz> findQuizzesWithAttempts() throws SQLException {
        String sql = "SELECT DISTINCT q.id, q.creator_id, q.title, q.category, q.duration_seconds, q.status "
            + "FROM quizzes q "
            + "JOIN attempts a ON a.quiz_id = q.id "
            + "ORDER BY q.title ASC";
        List<Quiz> list = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                list.add(new Quiz(
                    rs.getInt("id"),
                    rs.getInt("creator_id"),
                    rs.getString("title"),
                    rs.getString("category"),
                    rs.getInt("duration_seconds"),
                    rs.getString("status")
                ));
            }
        }
        return list;
    }

    /**
     * Counts quizzes grouped by category for the Dashboard category breakdown chart.
     *
     * @return ordered map of category name to quiz count (highest count first)
     * @throws SQLException if a database error occurs
     */
    public Map<String, Integer> getQuizCountByCategory() throws SQLException {
        String sql = "SELECT category, COUNT(*) AS quiz_count FROM quizzes "
            + "GROUP BY category ORDER BY quiz_count DESC, category ASC";
        Map<String, Integer> counts = new LinkedHashMap<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                counts.put(rs.getString("category"), rs.getInt("quiz_count"));
            }
        }
        return counts;
    }

    private int querySingleInt(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
