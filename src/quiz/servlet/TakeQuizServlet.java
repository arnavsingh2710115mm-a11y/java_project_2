package quiz.servlet;

import java.io.IOException;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import quiz.Question;
import quiz.Quiz;
import quiz.QuizDAO;
import quiz.QuizNotFoundException;
import quiz.QuizSession;
import quiz.ResultDAO;
import quiz.User;

/**
 * Timed quiz-taking Servlet for Participants ({@code /take-quiz}).
 * <p>
 * Demonstrates:
 * <ul>
 *   <li>Server-side session state via {@link HttpSession} holding a synchronized {@link QuizSession}.</li>
 *   <li>HTML radio-button form submission via {@code doPost} and {@code req.getParameter(...)}.</li>
 *   <li>Atomic JDBC result persistence through {@link ResultDAO#save}.</li>
 * </ul>
 */
@WebServlet(name = "TakeQuizServlet", urlPatterns = {"/take-quiz"})
public class TakeQuizServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private static final String SESSION_QUIZ_PREFIX = "activeQuizSession_";

    private final QuizDAO quizDAO = new QuizDAO();
    private final ResultDAO resultDAO = new ResultDAO();

    @Override
    protected String getMappedUrlPatterns() {
        return "/take-quiz";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }
        if (!"Participant".equals(user.getRole())) {
            setFlash(req, "error", "Only Participant accounts can attempt quizzes.");
            resp.sendRedirect("/quizzes");
            return;
        }

        int quizId = intParam(req, "id", 0);
        try {
            Quiz quiz = quizDAO.load(user, quizId);
            if (quiz.questions.isEmpty()) {
                setFlash(req, "error", "This quiz has no questions yet.");
                resp.sendRedirect("/quizzes");
                return;
            }

            HttpSession session = req.getSession(true);
            String key = SESSION_QUIZ_PREFIX + quizId;
            QuizSession quizSession = (QuizSession) session.getAttribute(key);
            if (quizSession == null || quizSession.isFinished()) {
                quizSession = new QuizSession(quiz.durationSeconds);
                session.setAttribute(key, quizSession);
            }

            int remaining = quizSession.remainingSeconds();
            String csrf = getCsrfToken(req);

            StringBuilder html = new StringBuilder();
            html.append("<div class=\"timer-bar\">")
                .append("<div><strong>").append(HtmlTemplate.escapeHtml(quiz.title)).append("</strong> &bull; ")
                .append(HtmlTemplate.escapeHtml(quiz.category)).append("</div>")
                .append("<div>Time Remaining: <strong id=\"countdown\">").append(remaining).append("s</strong></div>")
                .append("</div>");

            html.append("<form method=\"post\" action=\"/take-quiz\" id=\"attemptForm\">")
                .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(HtmlTemplate.escapeHtml(csrf)).append("\">")
                .append("<input type=\"hidden\" name=\"quizId\" value=\"").append(quiz.id).append("\">");

            for (int i = 0; i < quiz.questions.size(); i++) {
                Question q = quiz.questions.get(i);
                html.append("<div class=\"question-box\">")
                    .append("<h3>Q").append(i + 1).append(". ").append(HtmlTemplate.escapeHtml(q.text)).append("</h3>");
                for (int opt = 0; opt < 4; opt++) {
                    String letter = String.valueOf((char) ('A' + opt));
                    html.append("<label class=\"option-row\">")
                        .append("<input type=\"radio\" name=\"answer_").append(i).append("\" value=\"").append(opt).append("\">")
                        .append("<span><strong>").append(letter).append(".</strong> ")
                        .append(HtmlTemplate.escapeHtml(q.options[opt])).append("</span>")
                        .append("</label>");
                }
                html.append("</div>");
            }

            html.append("<div class=\"actions\">")
                .append("<button type=\"submit\" class=\"btn btn-ok\">Submit Quiz Answers</button>")
                .append("<a class=\"btn btn-secondary\" href=\"/quizzes\">Cancel</a>")
                .append("</div></form>");

            html.append("<script>")
                .append("var left=").append(remaining).append(";")
                .append("var el=document.getElementById('countdown');")
                .append("var timer=setInterval(function(){left--;if(left<=0){clearInterval(timer);el.textContent='0s';")
                .append("document.getElementById('attemptForm').submit();}else{el.textContent=left+'s';}},1000);")
                .append("</script>");

            renderAuthedPage(req, resp, user, "Take Quiz: " + quiz.title, "quizzes", html.toString());
        } catch (QuizNotFoundException e) {
            sendHtml(resp, HttpServletResponse.SC_NOT_FOUND,
                HtmlTemplate.renderPage("Quiz Not Found", user, "quizzes", getCsrfToken(req),
                    "error", e.getMessage(),
                    "<div class=\"card\"><h1>Quiz Not Found</h1><p><a class=\"btn\" href=\"/quizzes\">Back to Quizzes</a></p></div>"));
        } catch (IllegalArgumentException e) {
            setFlash(req, "error", e.getMessage());
            resp.sendRedirect("/quizzes");
        } catch (SQLException e) {
            setFlash(req, "error", "Could not load quiz questions.");
            resp.sendRedirect("/quizzes");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }
        if (!"Participant".equals(user.getRole())) {
            setFlash(req, "error", "Only Participant accounts can submit quiz attempts.");
            resp.sendRedirect("/quizzes");
            return;
        }
        if (!isCsrfValid(req)) {
            setFlash(req, "error", "Session token expired. Please try again.");
            resp.sendRedirect("/quizzes");
            return;
        }

        int quizId = intParam(req, "quizId", 0);
        try {
            Quiz quiz = quizDAO.load(user, quizId);
            HttpSession session = req.getSession(true);
            String key = SESSION_QUIZ_PREFIX + quizId;
            QuizSession quizSession = (QuizSession) session.getAttribute(key);

            int timeUsed;
            if (quizSession != null) {
                if (!quizSession.finish()) {
                    setFlash(req, "info", "This quiz attempt was already submitted.");
                    resp.sendRedirect("/results");
                    return;
                }
                timeUsed = Math.max(1, Math.min(quiz.durationSeconds, quizSession.getTimeUsed()));
                session.removeAttribute(key);
            } else {
                timeUsed = 1;
            }

            Map<Integer, Integer> answers = new HashMap<>();
            for (int i = 0; i < quiz.questions.size(); i++) {
                String raw = param(req, "answer_" + i);
                if (!raw.isEmpty()) {
                    try {
                        int chosen = Integer.parseInt(raw);
                        if (chosen >= 0 && chosen <= 3) {
                            answers.put(i, chosen);
                        }
                    } catch (NumberFormatException ignored) {
                        // Treat invalid choice as unanswered
                    }
                }
            }

            int attemptId = resultDAO.save(user, quiz, answers, timeUsed);
            setFlash(req, "ok", "Quiz submitted! Your graded report is ready below.");
            resp.sendRedirect("/results?id=" + attemptId);
        } catch (QuizNotFoundException | IllegalArgumentException e) {
            setFlash(req, "error", e.getMessage());
            resp.sendRedirect("/quizzes");
        } catch (SQLException e) {
            setFlash(req, "error", "Database error while saving your quiz attempt.");
            resp.sendRedirect("/quizzes");
        }
    }
}
