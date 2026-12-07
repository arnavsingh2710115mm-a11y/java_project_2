package quiz.servlet;

import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import quiz.Attempt;
import quiz.DataRepository;
import quiz.ResultDAO;
import quiz.User;
import quiz.WebStore;

/**
 * Displays role-scoped quiz attempt results ({@code /results}), detailed question-by-question
 * answer reports ({@code /results?id=...}), and a Review 2 Innovation feature:
 * one-click CSV spreadsheet export ({@code /results/export}).
 */
@WebServlet(name = "ResultServlet", urlPatterns = {"/results", "/results/export"})
public class ResultServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private final ResultDAO resultDAO = new ResultDAO();

    @Override
    protected String getMappedUrlPatterns() {
        return "/results, /results/export";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }

        String path = req.getRequestURI();
        try {
            if ("/results/export".equals(path)) {
                exportResultsCsv(resp, user);
                return;
            }

            int attemptId = intParam(req, "id", 0);
            if (attemptId > 0) {
                renderSingleReport(req, resp, user, attemptId);
            } else {
                renderResultsList(req, resp, user);
            }
        } catch (IllegalArgumentException e) {
            setFlash(req, "error", e.getMessage());
            resp.sendRedirect("/results");
        } catch (SQLException e) {
            setFlash(req, "error", "Could not load quiz results from the database.");
            resp.sendRedirect("/dashboard");
        }
    }

    private void renderResultsList(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, IOException {
        List<Attempt> attempts = resultDAO.findAll(user);

        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\">")
            .append("<div style=\"display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:12px\">")
            .append("<div><h1>Quiz Results</h1><p class=\"muted\">Showing all attempts permitted for your ")
            .append(HtmlTemplate.escapeHtml(user.getRole())).append(" role.</p></div>");
        if (!attempts.isEmpty()) {
            html.append("<a class=\"btn btn-ok\" href=\"/results/export\">Download CSV Report</a>");
        }
        html.append("</div>");

        if (attempts.isEmpty()) {
            html.append("<p class=\"muted\" style=\"margin-top:14px\">No quiz attempts have been recorded yet.</p>");
        } else {
            html.append("<table style=\"margin-top:14px\"><thead><tr>")
                .append("<th>Attempt</th><th>Participant</th><th>Quiz</th><th>Score</th><th>Percentage</th><th>Time</th><th>Submitted</th><th>Report</th>")
                .append("</tr></thead><tbody>");
            for (Attempt a : attempts) {
                double pct = a.percentage();
                String badgeCss = pct >= 60.0 ? "badge-approved" : "badge-rejected";
                html.append("<tr>")
                    .append("<td>#").append(a.id).append("</td>")
                    .append("<td>").append(HtmlTemplate.escapeHtml(a.participant)).append("</td>")
                    .append("<td><strong>").append(HtmlTemplate.escapeHtml(a.quizTitle)).append("</strong></td>")
                    .append("<td>").append(a.score).append(" / ").append(a.total).append("</td>")
                    .append("<td><span class=\"badge ").append(badgeCss).append("\">")
                    .append(String.format(Locale.US, "%.1f%%", pct)).append("</span></td>")
                    .append("<td>").append(a.seconds).append("s</td>")
                    .append("<td>").append(HtmlTemplate.escapeHtml(a.finishedAt)).append("</td>")
                    .append("<td><a class=\"btn btn-secondary btn-sm\" href=\"/results?id=").append(a.id).append("\">View Report</a></td>")
                    .append("</tr>");
            }
            html.append("</tbody></table>");
        }
        html.append("</div>");

        renderAuthedPage(req, resp, user, "Quiz Results", "results", html.toString());
    }

    @SuppressWarnings("unchecked")
    private void renderSingleReport(HttpServletRequest req, HttpServletResponse resp, User user, int attemptId)
            throws SQLException, IOException {
        DataRepository<Attempt> visibleIndex = new DataRepository<>();
        for (Attempt item : resultDAO.findAll(user)) {
            visibleIndex.put(item.id, item);
        }
        Attempt attempt = visibleIndex.findById(attemptId);
        if (attempt == null) {
            throw new IllegalArgumentException("You do not have permission to view result #" + attemptId + ".");
        }

        Map<String, Object> report = WebStore.report(user, attemptId);
        List<Map<String, Object>> answers = (List<Map<String, Object>>) report.get("answers");

        double pct = attempt.percentage();
        String passLabel = pct >= 60.0 ? "PASSED" : "NEEDS PRACTICE";
        String passCss = pct >= 60.0 ? "badge-approved" : "badge-rejected";

        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\">")
            .append("<h1>Result Report: ").append(HtmlTemplate.escapeHtml(attempt.quizTitle)).append("</h1>")
            .append("<p class=\"muted\">Participant: <strong>").append(HtmlTemplate.escapeHtml(attempt.participant))
            .append("</strong> &bull; Submitted: ").append(HtmlTemplate.escapeHtml(attempt.finishedAt)).append("</p>")
            .append("<div class=\"grid\" style=\"margin-top:14px\">")
            .append("<div class=\"kpi\"><div class=\"label\">Score</div><div class=\"value\">")
            .append(attempt.score).append(" / ").append(attempt.total).append("</div></div>")
            .append("<div class=\"kpi\"><div class=\"label\">Percentage</div><div class=\"value\">")
            .append(String.format(Locale.US, "%.1f%%", pct)).append("</div></div>")
            .append("<div class=\"kpi\"><div class=\"label\">Time Used</div><div class=\"value\">")
            .append(attempt.seconds).append("s</div></div>")
            .append("<div class=\"kpi\"><div class=\"label\">Outcome</div><div class=\"value\" style=\"font-size:1.15rem;margin-top:10px\">")
            .append("<span class=\"badge ").append(passCss).append("\">").append(passLabel).append("</span></div></div>")
            .append("</div>")
            .append("<h2>Question-by-Question Review</h2>");

        for (int i = 0; i < answers.size(); i++) {
            Map<String, Object> row = answers.get(i);
            String text = String.valueOf(row.get("text"));
            String optionsText = String.valueOf(row.get("optionsText"));
            int selected = ((Number) row.get("selectedAnswer")).intValue();
            int correct = ((Number) row.get("correctAnswer")).intValue();
            String explanation = String.valueOf(row.get("explanation"));
            boolean isCorrect = (selected == correct);

            html.append("<div class=\"question-box\">")
                .append("<div style=\"display:flex;justify-content:space-between;align-items:center;gap:8px\">")
                .append("<h3>Q").append(i + 1).append(". ").append(HtmlTemplate.escapeHtml(text)).append("</h3>")
                .append("<span class=\"badge ").append(isCorrect ? "badge-approved" : "badge-rejected").append("\">")
                .append(isCorrect ? "Correct" : (selected == -1 ? "Unanswered" : "Incorrect")).append("</span></div>")
                .append("<pre style=\"margin:8px 0;font-family:inherit;white-space:pre-wrap\">")
                .append(HtmlTemplate.escapeHtml(optionsText)).append("</pre>")
                .append("<p><strong>Your Answer:</strong> ")
                .append(selected == -1 ? "Unanswered" : String.valueOf((char) ('A' + selected)))
                .append(" &nbsp;|&nbsp; <strong>Correct Answer:</strong> ")
                .append((char) ('A' + correct)).append("</p>");
            if (!explanation.isBlank()) {
                html.append("<p class=\"muted\"><strong>Explanation:</strong> ")
                    .append(HtmlTemplate.escapeHtml(explanation)).append("</p>");
            }
            html.append("</div>");
        }

        html.append("<div class=\"actions\">")
            .append("<a class=\"btn btn-secondary\" href=\"/results\">Back to All Results</a>")
            .append("<a class=\"btn\" href=\"/leaderboard\">View Leaderboard</a>")
            .append("</div></div>");

        renderAuthedPage(req, resp, user, "Result Report #" + attemptId, "results", html.toString());
    }

    /**
     * Review 2 Innovation feature: exports all role-visible results as a downloadable CSV file.
     */
    private void exportResultsCsv(HttpServletResponse resp, User user) throws SQLException, IOException {
        List<Attempt> attempts = resultDAO.findAll(user);
        resp.setStatus(HttpServletResponse.SC_OK);
        resp.setContentType("text/csv; charset=UTF-8");
        resp.setHeader("Content-Disposition", "attachment; filename=\"quiz-results.csv\"");

        PrintWriter writer = resp.getWriter();
        writer.println("Attempt ID,Participant,Quiz Title,Score,Total,Percentage,Time Used (sec),Submitted At");
        for (Attempt a : attempts) {
            writer.print(a.id);
            writer.print(',');
            writer.print(escapeCsv(a.participant));
            writer.print(',');
            writer.print(escapeCsv(a.quizTitle));
            writer.print(',');
            writer.print(a.score);
            writer.print(',');
            writer.print(a.total);
            writer.print(',');
            writer.print(String.format(Locale.US, "%.1f%%", a.percentage()));
            writer.print(',');
            writer.print(a.seconds);
            writer.print(',');
            writer.println(escapeCsv(a.finishedAt));
        }
        writer.flush();
    }

    private static String escapeCsv(String value) {
        String safe = value == null ? "" : value;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
