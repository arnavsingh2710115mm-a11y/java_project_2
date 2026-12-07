package quiz.servlet;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import quiz.DatabaseOperations;
import quiz.Question;
import quiz.Quiz;
import quiz.QuizDAO;
import quiz.QuizNotFoundException;
import quiz.User;
import quiz.WebStore;

/**
 * Handles all quiz management HTML forms and workflows through {@link DatabaseOperations}:
 * <ul>
 *   <li>{@code GET /quizzes} — Role-scoped quiz catalog with search and category filtering.</li>
 *   <li>{@code GET/POST /quiz/create} — HTML form to create a quiz and its questions.</li>
 *   <li>{@code GET/POST /quiz/edit} — HTML form to edit an existing quiz and questions.</li>
 *   <li>{@code GET /quiz/inspect} — Full quiz question inspection and Admin approval/rejection form.</li>
 *   <li>{@code POST /quiz/action} — Submit for approval, approve, reject, or delete a quiz.</li>
 * </ul>
 */
@WebServlet(
    name = "QuizServlet",
    urlPatterns = {"/quizzes", "/quiz/create", "/quiz/edit", "/quiz/inspect", "/quiz/action"}
)
public class QuizServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private final QuizDAO quizDAO = new QuizDAO();
    private final DatabaseOperations<Quiz> quizOperations = quizDAO;

    @Override
    protected String getMappedUrlPatterns() {
        return "/quizzes, /quiz/create, /quiz/edit, /quiz/inspect, /quiz/action";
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
            switch (path) {
                case "/quiz/create" -> renderQuizForm(req, resp, user, null);
                case "/quiz/edit" -> {
                    int id = intParam(req, "id", 0);
                    Quiz existing = quizDAO.load(user, id);
                    renderQuizForm(req, resp, user, existing);
                }
                case "/quiz/inspect" -> {
                    int id = intParam(req, "id", 0);
                    Quiz existing = quizDAO.load(user, id);
                    renderInspectPage(req, resp, user, existing);
                }
                default -> renderQuizList(req, resp, user);
            }
        } catch (QuizNotFoundException e) {
            sendHtml(resp, HttpServletResponse.SC_NOT_FOUND,
                HtmlTemplate.renderPage("Quiz Not Found", user, "quizzes", getCsrfToken(req),
                    "error", e.getMessage(),
                    "<div class=\"card\"><h1>Quiz Not Found</h1><p><a class=\"btn\" href=\"/quizzes\">Back to Quizzes</a></p></div>"));
        } catch (IllegalArgumentException e) {
            setFlash(req, "error", e.getMessage());
            resp.sendRedirect("/quizzes");
        } catch (SQLException e) {
            setFlash(req, "error", "Database error while loading quizzes.");
            resp.sendRedirect("/dashboard");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }
        if (!isCsrfValid(req)) {
            setFlash(req, "error", "Session token expired. Please submit the form again.");
            resp.sendRedirect("/quizzes");
            return;
        }

        String path = req.getRequestURI();
        try {
            if ("/quiz/create".equals(path)) {
                handleSaveQuiz(req, resp, user, 0);
            } else if ("/quiz/edit".equals(path)) {
                int id = intParam(req, "id", 0);
                WebStore.requireNoActiveQuiz(id);
                handleSaveQuiz(req, resp, user, id);
            } else if ("/quiz/action".equals(path)) {
                handleQuizAction(req, resp, user);
            } else {
                resp.sendRedirect("/quizzes");
            }
        } catch (QuizNotFoundException e) {
            setFlash(req, "error", e.getMessage());
            resp.sendRedirect("/quizzes");
        } catch (IllegalArgumentException e) {
            setFlash(req, "error", e.getMessage());
            resp.sendRedirect("/quiz/create".equals(path) ? "/quiz/create" : "/quizzes");
        } catch (SQLException e) {
            String state = e.getSQLState() != null ? e.getSQLState() : "";
            String msg = state.startsWith("23")
                ? "This quiz already has recorded participant attempts and cannot be deleted."
                : "Database error while updating the quiz.";
            setFlash(req, "error", msg);
            resp.sendRedirect("/quizzes");
        }
    }

    private void renderQuizList(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, IOException {
        List<Quiz> allQuizzes = quizOperations.findAll(user);
        Set<String> categories = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Quiz q : allQuizzes) {
            categories.add(q.category);
        }

        String search = param(req, "search");
        String categoryFilter = param(req, "category");
        String searchLower = search.toLowerCase(Locale.ROOT);

        List<Quiz> filtered = new ArrayList<>();
        for (Quiz q : allQuizzes) {
            boolean matchesCategory = categoryFilter.isEmpty() || q.category.equalsIgnoreCase(categoryFilter);
            boolean matchesSearch = searchLower.isEmpty()
                || q.title.toLowerCase(Locale.ROOT).contains(searchLower)
                || q.category.toLowerCase(Locale.ROOT).contains(searchLower);
            if (matchesCategory && matchesSearch) {
                filtered.add(q);
            }
        }

        String csrf = getCsrfToken(req);
        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\">")
            .append("<div style=\"display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:12px\">")
            .append("<div><h1>Quizzes</h1><p class=\"muted\">Search, filter, manage, or take quizzes based on your role.</p></div>");
        if (!"Participant".equals(user.getRole())) {
            html.append("<a class=\"btn btn-ok\" href=\"/quiz/create\">+ Create New Quiz</a>");
        }
        html.append("</div>");

        html.append("<form method=\"get\" action=\"/quizzes\" style=\"margin-top:14px\">")
            .append("<div class=\"row-2\">")
            .append("<div><label for=\"search\">Search by Title or Category</label>")
            .append("<input id=\"search\" type=\"text\" name=\"search\" placeholder=\"e.g. Java, OOP...\" value=\"")
            .append(HtmlTemplate.escapeHtml(search)).append("\"></div>")
            .append("<div><label for=\"category\">Filter by Category</label>")
            .append("<select id=\"category\" name=\"category\"><option value=\"\">All Categories</option>");
        for (String cat : categories) {
            String sel = cat.equalsIgnoreCase(categoryFilter) ? " selected" : "";
            html.append("<option value=\"").append(HtmlTemplate.escapeHtml(cat)).append("\"").append(sel).append(">")
                .append(HtmlTemplate.escapeHtml(cat)).append("</option>");
        }
        html.append("</select></div></div>")
            .append("<div class=\"actions\" style=\"margin-top:10px\">")
            .append("<button type=\"submit\" class=\"btn btn-sm\">Apply Filter</button>")
            .append("<a class=\"btn btn-secondary btn-sm\" href=\"/quizzes\">Reset</a>")
            .append("</div></form></div>");

        html.append("<div class=\"card\"><h2>Available Quizzes (").append(filtered.size()).append(")</h2>");
        if (filtered.isEmpty()) {
            html.append("<p class=\"muted\">No quizzes match your current filter.</p>");
        } else {
            html.append("<table><thead><tr><th>ID</th><th>Title</th><th>Category</th><th>Duration</th><th>Status</th><th>Actions</th></tr></thead><tbody>");
            for (Quiz q : filtered) {
                html.append("<tr>")
                    .append("<td>#").append(q.id).append("</td>")
                    .append("<td><strong>").append(HtmlTemplate.escapeHtml(q.title)).append("</strong>");
                if (q.reviewNote != null && !q.reviewNote.isBlank()) {
                    html.append("<div class=\"muted\" style=\"font-size:.82rem\">Note: ")
                        .append(HtmlTemplate.escapeHtml(q.reviewNote)).append("</div>");
                }
                html.append("</td>")
                    .append("<td>").append(HtmlTemplate.escapeHtml(q.category)).append("</td>")
                    .append("<td>").append(q.durationSeconds).append(" sec</td>")
                    .append("<td>").append(HtmlTemplate.statusBadge(q.status)).append("</td>")
                    .append("<td><div class=\"actions\">");

                if ("Participant".equals(user.getRole())) {
                    html.append("<a class=\"btn btn-ok btn-sm\" href=\"/take-quiz?id=").append(q.id).append("\">Start Quiz</a>");
                } else {
                    html.append("<a class=\"btn btn-secondary btn-sm\" href=\"/quiz/inspect?id=").append(q.id).append("\">Inspect</a>")
                        .append("<a class=\"btn btn-secondary btn-sm\" href=\"/quiz/edit?id=").append(q.id).append("\">Edit</a>");
                    if ("Draft".equals(q.status) || "Rejected".equals(q.status)) {
                        html.append(actionButton(csrf, q.id, "submit", "Submit for Review", "btn btn-sm"));
                    }
                    html.append(actionButton(csrf, q.id, "delete", "Delete", "btn btn-danger btn-sm"));
                }
                html.append("</div></td></tr>");
            }
            html.append("</tbody></table>");
        }
        html.append("</div>");

        renderAuthedPage(req, resp, user, "Quizzes", "quizzes", html.toString());
    }

    private void renderQuizForm(HttpServletRequest req, HttpServletResponse resp, User user, Quiz existing)
            throws IOException {
        if ("Participant".equals(user.getRole())) {
            setFlash(req, "error", "Only Creators and Administrators can create or edit quizzes.");
            resp.sendRedirect("/quizzes");
            return;
        }

        boolean isEdit = existing != null;
        String actionUrl = isEdit ? "/quiz/edit" : "/quiz/create";
        String title = isEdit ? existing.title : "";
        String category = isEdit ? existing.category : "";
        int duration = isEdit ? existing.durationSeconds : 60;
        String csrf = getCsrfToken(req);

        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\"><h1>").append(isEdit ? "Edit Quiz #" + existing.id : "Create New Quiz").append("</h1>")
            .append("<p class=\"muted\">Fill in the quiz details and at least one multiple-choice question (4 unique options).</p>")
            .append("<form method=\"post\" action=\"").append(actionUrl).append("\" id=\"quizForm\">")
            .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(HtmlTemplate.escapeHtml(csrf)).append("\">");
        if (isEdit) {
            html.append("<input type=\"hidden\" name=\"id\" value=\"").append(existing.id).append("\">");
        }

        html.append("<div class=\"row-2\">")
            .append("<div><label for=\"title\">Quiz Title</label><input id=\"title\" type=\"text\" name=\"title\" required maxlength=\"150\" value=\"")
            .append(HtmlTemplate.escapeHtml(title)).append("\"></div>")
            .append("<div><label for=\"category\">Category</label><input id=\"category\" type=\"text\" name=\"category\" required maxlength=\"80\" value=\"")
            .append(HtmlTemplate.escapeHtml(category)).append("\"></div>")
            .append("<div><label for=\"duration\">Duration (seconds, 10-7200)</label><input id=\"duration\" type=\"number\" name=\"durationSeconds\" required min=\"10\" max=\"7200\" value=\"")
            .append(duration).append("\"></div>")
            .append("</div>")
            .append("<h2 style=\"margin-top:20px\">Questions</h2>")
            .append("<div id=\"questionList\">");

        if (isEdit && !existing.questions.isEmpty()) {
            for (int i = 0; i < existing.questions.size(); i++) {
                html.append(questionBlock(i + 1, existing.questions.get(i)));
            }
        } else {
            html.append(questionBlock(1, null));
        }

        html.append("</div>")
            .append("<div class=\"actions\" style=\"margin-top:14px\">")
            .append("<button type=\"button\" class=\"btn btn-secondary\" onclick=\"addQuestion()\">+ Add Another Question</button>")
            .append("<button type=\"submit\" class=\"btn btn-ok\">Save Quiz Draft</button>")
            .append("<a class=\"btn btn-secondary\" href=\"/quizzes\">Cancel</a>")
            .append("</div></form></div>");

        html.append("<script>")
            .append("function addQuestion(){var c=document.getElementById('questionList');var n=c.children.length+1;")
            .append("var d=document.createElement('div');d.className='question-box';")
            .append("d.innerHTML='<h3>Question '+n+'</h3>'")
            .append("+'<label>Question Text</label><input type=\"text\" name=\"qText\" required maxlength=\"2000\">'")
            .append("+'<div class=\"row-2\">'")
            .append("+'<div><label>Option A</label><input type=\"text\" name=\"qOptA\" required maxlength=\"500\"></div>'")
            .append("+'<div><label>Option B</label><input type=\"text\" name=\"qOptB\" required maxlength=\"500\"></div>'")
            .append("+'<div><label>Option C</label><input type=\"text\" name=\"qOptC\" required maxlength=\"500\"></div>'")
            .append("+'<div><label>Option D</label><input type=\"text\" name=\"qOptD\" required maxlength=\"500\"></div>'")
            .append("+'</div><div class=\"row-2\">'")
            .append("+'<div><label>Correct Answer</label><select name=\"qCorrect\"><option value=\"0\">Option A</option><option value=\"1\">Option B</option><option value=\"2\">Option C</option><option value=\"3\">Option D</option></select></div>'")
            .append("+'<div><label>Explanation</label><input type=\"text\" name=\"qExplanation\" maxlength=\"2000\"></div>'")
            .append("+'</div>';c.appendChild(d);}")
            .append("</script>");

        renderAuthedPage(req, resp, user, isEdit ? "Edit Quiz" : "Create Quiz", "quizzes", html.toString());
    }

    private void renderInspectPage(HttpServletRequest req, HttpServletResponse resp, User user, Quiz quiz)
            throws IOException {
        if ("Participant".equals(user.getRole())) {
            resp.sendRedirect("/take-quiz?id=" + quiz.id);
            return;
        }
        String csrf = getCsrfToken(req);
        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\">")
            .append("<h1>Inspect Quiz: ").append(HtmlTemplate.escapeHtml(quiz.title)).append("</h1>")
            .append("<p class=\"muted\">Category: ").append(HtmlTemplate.escapeHtml(quiz.category))
            .append(" &bull; Duration: ").append(quiz.durationSeconds).append("s &bull; Status: ")
            .append(HtmlTemplate.statusBadge(quiz.status)).append("</p>");

        if ("Admin".equals(user.getRole()) && "Pending".equals(quiz.status)) {
            html.append("<div class=\"question-box\" style=\"background:#fffbeb;border-color:#fde68a\">")
                .append("<h3>Administrator Review Decision</h3>")
                .append("<form method=\"post\" action=\"/quiz/action\">")
                .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(HtmlTemplate.escapeHtml(csrf)).append("\">")
                .append("<input type=\"hidden\" name=\"id\" value=\"").append(quiz.id).append("\">")
                .append("<label for=\"reviewNote\">Review Note (required if rejecting)</label>")
                .append("<input id=\"reviewNote\" type=\"text\" name=\"reviewNote\" maxlength=\"500\" placeholder=\"Looks great / Needs clearer options...\">")
                .append("<div class=\"actions\" style=\"margin-top:10px\">")
                .append("<button type=\"submit\" name=\"action\" value=\"approve\" class=\"btn btn-ok\">Approve Quiz</button>")
                .append("<button type=\"submit\" name=\"action\" value=\"reject\" class=\"btn btn-danger\">Reject Quiz</button>")
                .append("</div></form></div>");
        }

        html.append("<h2>Questions (").append(quiz.questions.size()).append(")</h2>");
        for (int i = 0; i < quiz.questions.size(); i++) {
            Question q = quiz.questions.get(i);
            html.append("<div class=\"question-box\"><h3>Q").append(i + 1).append(". ")
                .append(HtmlTemplate.escapeHtml(q.text)).append("</h3><ul>");
            for (int opt = 0; opt < 4; opt++) {
                String label = String.valueOf((char) ('A' + opt));
                String mark = (opt == q.correctAnswer) ? " <span class=\"badge badge-approved\">Correct</span>" : "";
                html.append("<li><strong>").append(label).append(".</strong> ")
                    .append(HtmlTemplate.escapeHtml(q.options[opt])).append(mark).append("</li>");
            }
            html.append("</ul><p class=\"muted\"><strong>Explanation:</strong> ")
                .append(HtmlTemplate.escapeHtml(q.explanation.isEmpty() ? "None provided." : q.explanation))
                .append("</p></div>");
        }
        html.append("<div class=\"actions\"><a class=\"btn btn-secondary\" href=\"/quizzes\">Back to Quizzes</a></div></div>");
        renderAuthedPage(req, resp, user, "Inspect Quiz", "quizzes", html.toString());
    }

    private void handleSaveQuiz(HttpServletRequest req, HttpServletResponse resp, User user, int quizId)
            throws SQLException, QuizNotFoundException, IOException {
        String title = param(req, "title");
        String category = param(req, "category");
        int durationSeconds = intParam(req, "durationSeconds", 60);

        String[] texts = req.getParameterValues("qText");
        String[] optA = req.getParameterValues("qOptA");
        String[] optB = req.getParameterValues("qOptB");
        String[] optC = req.getParameterValues("qOptC");
        String[] optD = req.getParameterValues("qOptD");
        String[] corrects = req.getParameterValues("qCorrect");
        String[] explanations = req.getParameterValues("qExplanation");

        if (texts == null || texts.length == 0) {
            throw new IllegalArgumentException("Add at least one question before saving.");
        }

        Quiz quiz = new Quiz(quizId, user.getId(), title, category, durationSeconds, "Draft");
        for (int i = 0; i < texts.length; i++) {
            String qText = valueAt(texts, i);
            if (qText.isEmpty()) {
                continue;
            }
            String[] options = new String[]{
                valueAt(optA, i), valueAt(optB, i), valueAt(optC, i), valueAt(optD, i)
            };
            int correct = 0;
            try {
                correct = Integer.parseInt(valueAt(corrects, i));
            } catch (NumberFormatException ignored) {
                correct = 0;
            }
            quiz.questions.add(new Question(qText, options, correct, valueAt(explanations, i)));
        }

        if (quiz.questions.isEmpty()) {
            throw new IllegalArgumentException("Enter at least one complete question.");
        }

        if (quizId == 0) {
            quizOperations.save(user, quiz);
            setFlash(req, "ok", "Saved new quiz draft: \"" + quiz.title + "\".");
        } else {
            quizOperations.update(user, quiz);
            setFlash(req, "ok", "Updated quiz #" + quiz.id + " (returned to Draft status).");
        }
        resp.sendRedirect("/quizzes");
    }

    private void handleQuizAction(HttpServletRequest req, HttpServletResponse resp, User user)
            throws SQLException, QuizNotFoundException, IOException {
        int id = intParam(req, "id", 0);
        String action = param(req, "action");
        switch (action) {
            case "submit" -> {
                quizDAO.submit(user, id);
                setFlash(req, "ok", "Quiz #" + id + " submitted for administrator approval.");
            }
            case "approve" -> {
                quizDAO.review(user, id, true, param(req, "reviewNote"));
                setFlash(req, "ok", "Quiz #" + id + " approved and published to participants.");
            }
            case "reject" -> {
                String note = param(req, "reviewNote");
                if (note.isEmpty()) {
                    throw new IllegalArgumentException("Please enter a review note explaining the rejection.");
                }
                quizDAO.review(user, id, false, note);
                setFlash(req, "info", "Quiz #" + id + " rejected with feedback.");
            }
            case "delete" -> {
                WebStore.requireNoActiveQuiz(id);
                quizOperations.delete(user, id);
                setFlash(req, "ok", "Quiz #" + id + " deleted.");
            }
            default -> setFlash(req, "error", "Unknown quiz action.");
        }
        resp.sendRedirect("/quizzes");
    }

    private static String questionBlock(int number, Question q) {
        String text = q != null ? q.text : "";
        String a = q != null ? q.options[0] : "";
        String b = q != null ? q.options[1] : "";
        String c = q != null ? q.options[2] : "";
        String d = q != null ? q.options[3] : "";
        int correct = q != null ? q.correctAnswer : 0;
        String exp = q != null ? q.explanation : "";

        return "<div class=\"question-box\"><h3>Question " + number + "</h3>"
            + "<label>Question Text</label><input type=\"text\" name=\"qText\" required maxlength=\"2000\" value=\"" + HtmlTemplate.escapeHtml(text) + "\">"
            + "<div class=\"row-2\">"
            + "<div><label>Option A</label><input type=\"text\" name=\"qOptA\" required maxlength=\"500\" value=\"" + HtmlTemplate.escapeHtml(a) + "\"></div>"
            + "<div><label>Option B</label><input type=\"text\" name=\"qOptB\" required maxlength=\"500\" value=\"" + HtmlTemplate.escapeHtml(b) + "\"></div>"
            + "<div><label>Option C</label><input type=\"text\" name=\"qOptC\" required maxlength=\"500\" value=\"" + HtmlTemplate.escapeHtml(c) + "\"></div>"
            + "<div><label>Option D</label><input type=\"text\" name=\"qOptD\" required maxlength=\"500\" value=\"" + HtmlTemplate.escapeHtml(d) + "\"></div>"
            + "</div><div class=\"row-2\">"
            + "<div><label>Correct Answer</label><select name=\"qCorrect\">"
            + optSel(0, "Option A", correct) + optSel(1, "Option B", correct)
            + optSel(2, "Option C", correct) + optSel(3, "Option D", correct)
            + "</select></div>"
            + "<div><label>Explanation</label><input type=\"text\" name=\"qExplanation\" maxlength=\"2000\" value=\"" + HtmlTemplate.escapeHtml(exp) + "\"></div>"
            + "</div></div>";
    }

    private static String optSel(int idx, String label, int selected) {
        return "<option value=\"" + idx + "\"" + (idx == selected ? " selected" : "") + ">" + label + "</option>";
    }

    private static String actionButton(String csrf, int quizId, String action, String label, String css) {
        return "<form class=\"inline-form\" method=\"post\" action=\"/quiz/action\">"
            + "<input type=\"hidden\" name=\"csrfToken\" value=\"" + HtmlTemplate.escapeHtml(csrf) + "\">"
            + "<input type=\"hidden\" name=\"id\" value=\"" + quizId + "\">"
            + "<input type=\"hidden\" name=\"action\" value=\"" + action + "\">"
            + "<button type=\"submit\" class=\"" + css + "\">" + HtmlTemplate.escapeHtml(label) + "</button></form>";
    }

    private static String valueAt(String[] values, int index) {
        if (values == null || index >= values.length || values[index] == null) {
            return "";
        }
        return values[index].trim();
    }
}
