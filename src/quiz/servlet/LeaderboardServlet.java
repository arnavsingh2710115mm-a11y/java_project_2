package quiz.servlet;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import quiz.AnalyticsDAO;
import quiz.AnalyticsDAO.LeaderboardEntry;
import quiz.AnalyticsDAO.QuizStat;
import quiz.Quiz;
import quiz.User;

/**
 * Review 2 Innovation feature ({@code /leaderboard}): displays a live ranked Leaderboard
 * (filterable by quiz) and per-quiz aggregate performance analytics (average score,
 * best score, and pass rate) backed by SQL queries in {@link AnalyticsDAO}.
 */
@WebServlet(name = "LeaderboardServlet", urlPatterns = {"/leaderboard"})
public class LeaderboardServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private final AnalyticsDAO analyticsDAO = new AnalyticsDAO();

    @Override
    protected String getMappedUrlPatterns() {
        return "/leaderboard";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }

        int selectedQuizId = intParam(req, "quizId", 0);
        Integer filter = selectedQuizId > 0 ? selectedQuizId : null;

        try {
            List<Quiz> quizzesWithAttempts = analyticsDAO.findQuizzesWithAttempts();
            List<LeaderboardEntry> entries = analyticsDAO.getLeaderboard(filter, 25);
            List<QuizStat> quizStats = analyticsDAO.getQuizStats();

            StringBuilder html = new StringBuilder();
            html.append("<div class=\"card\">")
                .append("<h1>Leaderboard &amp; Quiz Analytics</h1>")
                .append("<p class=\"muted\">Top participant performances ranked by percentage score and completion speed, plus per-quiz pass rates (&ge; 60%).</p>");

            html.append("<form method=\"get\" action=\"/leaderboard\" class=\"actions\" style=\"margin-top:12px\">")
                .append("<label for=\"quizId\" style=\"margin:0\">Filter by Quiz:</label>")
                .append("<select id=\"quizId\" name=\"quizId\" style=\"width:auto;min-width:220px\">")
                .append("<option value=\"0\">All Quizzes (Overall Top 25)</option>");
            for (Quiz q : quizzesWithAttempts) {
                String sel = (q.id == selectedQuizId) ? " selected" : "";
                html.append("<option value=\"").append(q.id).append("\"").append(sel).append(">")
                    .append(HtmlTemplate.escapeHtml(q.title)).append("</option>");
            }
            html.append("</select>")
                .append("<button type=\"submit\" class=\"btn btn-sm\">Apply Filter</button>")
                .append("</form></div>");

            html.append("<div class=\"card\"><h2>Top Performers</h2>");
            if (entries.isEmpty()) {
                html.append("<p class=\"muted\">No attempts recorded yet. Once participants complete a quiz, rankings appear here automatically.</p>");
            } else {
                html.append("<table><thead><tr>")
                    .append("<th>Rank</th><th>Participant</th><th>Quiz</th><th>Score</th><th>Accuracy</th><th>Time Used</th><th>Submitted</th>")
                    .append("</tr></thead><tbody>");
                for (LeaderboardEntry e : entries) {
                    String medal = switch (e.getRank()) {
                        case 1 -> "<span class=\"badge medal-1\">#1 Gold</span>";
                        case 2 -> "<span class=\"badge medal-2\">#2 Silver</span>";
                        case 3 -> "<span class=\"badge medal-3\">#3 Bronze</span>";
                        default -> "#" + e.getRank();
                    };
                    html.append("<tr>")
                        .append("<td>").append(medal).append("</td>")
                        .append("<td><strong>").append(HtmlTemplate.escapeHtml(e.getParticipantName())).append("</strong></td>")
                        .append("<td>").append(HtmlTemplate.escapeHtml(e.getQuizTitle())).append("</td>")
                        .append("<td>").append(e.getScore()).append(" / ").append(e.getTotal()).append("</td>")
                        .append("<td>").append(progressBar(e.getPercentage()))
                        .append(String.format(Locale.US, "%.1f%%", e.getPercentage())).append("</td>")
                        .append("<td>").append(e.getTimeUsedSeconds()).append("s</td>")
                        .append("<td>").append(HtmlTemplate.escapeHtml(e.getFinishedAt())).append("</td>")
                        .append("</tr>");
                }
                html.append("</tbody></table>");
            }
            html.append("</div>");

            html.append("<div class=\"card\"><h2>Per-Quiz Analytics</h2>");
            if (quizStats.isEmpty()) {
                html.append("<p class=\"muted\">Analytics will appear after the first submitted attempt.</p>");
            } else {
                html.append("<table><thead><tr>")
                    .append("<th>Quiz</th><th>Category</th><th>Attempts</th><th>Average Score</th><th>Highest Score</th><th>Pass Rate (&ge;60%)</th>")
                    .append("</tr></thead><tbody>");
                for (QuizStat stat : quizStats) {
                    html.append("<tr>")
                        .append("<td><strong>").append(HtmlTemplate.escapeHtml(stat.getQuizTitle())).append("</strong></td>")
                        .append("<td>").append(HtmlTemplate.escapeHtml(stat.getCategory())).append("</td>")
                        .append("<td>").append(stat.getTotalAttempts()).append("</td>")
                        .append("<td>").append(progressBar(stat.getAveragePercentage()))
                        .append(String.format(Locale.US, "%.1f%%", stat.getAveragePercentage())).append("</td>")
                        .append("<td>").append(String.format(Locale.US, "%.1f%%", stat.getHighestPercentage())).append("</td>")
                        .append("<td>").append(String.format(Locale.US, "%.1f%%", stat.getPassRate())).append("</td>")
                        .append("</tr>");
                }
                html.append("</tbody></table>");
            }
            html.append("</div>");

            renderAuthedPage(req, resp, user, "Leaderboard & Analytics", "leaderboard", html.toString());
        } catch (SQLException e) {
            setFlash(req, "error", "Could not compute leaderboard analytics.");
            resp.sendRedirect("/dashboard");
        }
    }

    private static String progressBar(double percent) {
        int clamped = (int) Math.round(Math.max(0.0, Math.min(100.0, percent)));
        return "<span class=\"bar-track\"><span class=\"bar-fill\" style=\"width:" + clamped + "%\"></span></span>";
    }
}
