package quiz.servlet;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import quiz.AnalyticsDAO;
import quiz.AnalyticsDAO.PlatformSummary;
import quiz.User;
import quiz.UserDAO;
import quiz.WebStore;

/**
 * Renders the authenticated role-based Dashboard ({@code /dashboard}) including a visual
 * Quiz Category Breakdown chart, and Administrator User Management CRUD forms ({@code /users}).
 * <p>
 * Demonstrates {@link HttpSession} inspection, OOP role polymorphism ({@link User#getPermissions()}),
 * and HTML POST form handling with CSRF validation.
 */
@WebServlet(name = "DashboardServlet", urlPatterns = {"/dashboard", "/users"})
public class DashboardServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private final UserDAO userDAO = new UserDAO();
    private final AnalyticsDAO analyticsDAO = new AnalyticsDAO();

    @Override
    protected String getMappedUrlPatterns() {
        return "/dashboard, /users";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }

        if ("/users".equals(req.getRequestURI())) {
            renderUsersPage(req, resp, user);
        } else {
            renderDashboardPage(req, resp, user);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }
        if (!"/users".equals(req.getRequestURI())) {
            resp.sendRedirect("/dashboard");
            return;
        }
        if (!isCsrfValid(req)) {
            setFlash(req, "error", "Session token expired. Please submit the form again.");
            resp.sendRedirect("/users");
            return;
        }
        if (!"Admin".equals(user.getRole())) {
            setFlash(req, "error", "Administrator access is required to manage users.");
            resp.sendRedirect("/dashboard");
            return;
        }

        String action = param(req, "action");
        try {
            switch (action) {
                case "create" -> {
                    String password = req.getParameter("password") != null ? req.getParameter("password") : "";
                    User created = userDAO.create(
                        user, param(req, "name"), param(req, "email"), password, param(req, "role")
                    );
                    setFlash(req, "ok", "Created user " + created.getName() + " (" + created.getRole() + ").");
                }
                case "update" -> {
                    int targetId = intParam(req, "userId", 0);
                    WebStore.requireNoActiveUser(targetId);
                    userDAO.update(user, targetId, param(req, "name"), param(req, "email"), param(req, "role"));
                    setFlash(req, "ok", "Updated user #" + targetId + " successfully.");
                }
                case "delete" -> {
                    int targetId = intParam(req, "userId", 0);
                    WebStore.requireNoActiveUser(targetId);
                    userDAO.delete(user, targetId);
                    setFlash(req, "ok", "Deleted user #" + targetId + ".");
                }
                default -> setFlash(req, "error", "Unsupported user action.");
            }
        } catch (IllegalArgumentException e) {
            setFlash(req, "error", e.getMessage());
        } catch (SQLException e) {
            String state = e.getSQLState() != null ? e.getSQLState() : "";
            String msg = "23505".equals(state)
                ? "That email address is already registered."
                : state.startsWith("23")
                    ? "This user has linked quizzes or attempts and cannot be deleted."
                    : "Database error while saving user changes.";
            setFlash(req, "error", msg);
        }
        resp.sendRedirect("/users");
    }

    private void renderDashboardPage(HttpServletRequest req, HttpServletResponse resp, User user)
            throws IOException {
        try {
            PlatformSummary summary = analyticsDAO.getPlatformSummary();
            Map<String, Integer> categoryCounts = analyticsDAO.getQuizCountByCategory();
            HttpSession session = req.getSession(false);
            String sessionId = session != null ? session.getId() : "-";
            String shortSessionId = sessionId.length() > 14 ? sessionId.substring(0, 14) + "..." : sessionId;
            String loginTime = session != null && session.getAttribute(SESSION_LOGIN_TIME) != null
                ? String.valueOf(session.getAttribute(SESSION_LOGIN_TIME)) : "-";
            int timeoutMin = session != null ? session.getMaxInactiveInterval() / 60 : 30;

            StringBuilder html = new StringBuilder();
            html.append("<div class=\"card\">")
                .append("<h1>Welcome, ").append(HtmlTemplate.escapeHtml(user.getName())).append("</h1>")
                .append("<p class=\"muted\">Signed in as <strong>")
                .append(HtmlTemplate.escapeHtml(user.getRole()))
                .append("</strong> (").append(HtmlTemplate.escapeHtml(user.getEmail())).append(")</p>")
                .append("<div class=\"actions\" style=\"margin-top:14px\">")
                .append("<a class=\"btn\" href=\"/quizzes\">Browse Quizzes</a>");

            if (!"Participant".equals(user.getRole())) {
                html.append("<a class=\"btn btn-ok\" href=\"/quiz/create\">+ Create New Quiz</a>");
            }
            html.append("<a class=\"btn btn-secondary\" href=\"/results\">View Results</a>")
                .append("<a class=\"btn btn-secondary\" href=\"/leaderboard\">Leaderboard &amp; Analytics</a>")
                .append("<a class=\"btn btn-secondary\" href=\"/lifecycle\">Servlet Lifecycle Monitor</a>")
                .append("</div></div>");

            html.append("<div class=\"grid\">")
                .append(kpiCard("Total Quizzes", String.valueOf(summary.getTotalQuizzes())))
                .append(kpiCard("Approved Quizzes", String.valueOf(summary.getApprovedQuizzes())))
                .append(kpiCard("Pending Review", String.valueOf(summary.getPendingQuizzes())))
                .append(kpiCard("Completed Attempts", String.valueOf(summary.getTotalAttempts())))
                .append(kpiCard("Avg Score", String.format(Locale.US, "%.1f%%", summary.getAveragePercentage())))
                .append("</div>");

            // Small Innovation: visual CSS bar chart showing quiz distribution by category
            html.append(renderCategoryChartCard(categoryCounts));

            html.append("<div class=\"row-2\">");
            html.append("<div class=\"card\"><h2>Your Role Permissions (OOP Polymorphism)</h2><ul>");
            for (String perm : user.getPermissions()) {
                html.append("<li>").append(HtmlTemplate.escapeHtml(perm)).append("</li>");
            }
            html.append("</ul></div>");

            html.append("<div class=\"card\"><h2>Active HttpSession Info</h2>")
                .append("<p><strong>Session ID:</strong> <span class=\"code-pill\">")
                .append(HtmlTemplate.escapeHtml(shortSessionId)).append("</span></p>")
                .append("<p><strong>Signed In At:</strong> ").append(HtmlTemplate.escapeHtml(loginTime)).append("</p>")
                .append("<p><strong>Session Timeout:</strong> ").append(timeoutMin).append(" minutes</p>")
                .append("<p><a href=\"/lifecycle\">Inspect full Servlet Lifecycle &amp; Session details &rarr;</a></p>")
                .append("</div></div>");

            renderAuthedPage(req, resp, user, "Dashboard", "dashboard", html.toString());
        } catch (SQLException e) {
            setFlash(req, "error", "Could not load dashboard metrics.");
            renderAuthedPage(req, resp, user, "Dashboard", "dashboard",
                "<div class=\"card\"><h1>Dashboard</h1><p>Database metrics are temporarily unavailable.</p></div>");
        }
    }

    private String renderCategoryChartCard(Map<String, Integer> categoryCounts) {
        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\"><h2>Quizzes by Category</h2>");
        if (categoryCounts.isEmpty()) {
            html.append("<p class=\"muted\">No quizzes have been created yet. Create a quiz to see category counts here.</p>");
        } else {
            int maxCount = 1;
            for (int count : categoryCounts.values()) {
                if (count > maxCount) {
                    maxCount = count;
                }
            }
            html.append("<table><thead><tr><th>Category</th><th>Distribution</th><th>Quizzes</th></tr></thead><tbody>");
            for (Map.Entry<String, Integer> entry : categoryCounts.entrySet()) {
                int count = entry.getValue();
                int widthPercent = (int) Math.round(100.0 * count / maxCount);
                html.append("<tr>")
                    .append("<td><strong>").append(HtmlTemplate.escapeHtml(entry.getKey())).append("</strong></td>")
                    .append("<td><span class=\"bar-track\" style=\"width:220px\">")
                    .append("<span class=\"bar-fill\" style=\"width:").append(widthPercent).append("%\"></span></span></td>")
                    .append("<td>").append(count).append("</td>")
                    .append("</tr>");
            }
            html.append("</tbody></table>");
        }
        html.append("</div>");
        return html.toString();
    }

    private void renderUsersPage(HttpServletRequest req, HttpServletResponse resp, User user)
            throws IOException {
        if (!"Admin".equals(user.getRole())) {
            setFlash(req, "error", "Only administrators can manage users.");
            resp.sendRedirect("/dashboard");
            return;
        }

        try {
            List<User> allUsers = userDAO.findAll(user);
            String csrf = getCsrfToken(req);
            StringBuilder html = new StringBuilder();

            html.append("<div class=\"card\"><h1>Manage Users</h1>")
                .append("<p class=\"muted\">Create, update roles, or delete unused user accounts via HTML forms.</p>")
                .append("<h2>Add New User</h2>")
                .append("<form method=\"post\" action=\"/users\">")
                .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(HtmlTemplate.escapeHtml(csrf)).append("\">")
                .append("<input type=\"hidden\" name=\"action\" value=\"create\">")
                .append("<div class=\"row-2\">")
                .append("<div><label>Name</label><input type=\"text\" name=\"name\" required maxlength=\"100\"></div>")
                .append("<div><label>Email</label><input type=\"email\" name=\"email\" required maxlength=\"200\"></div>")
                .append("<div><label>Password (8+ chars)</label><input type=\"password\" name=\"password\" required minlength=\"8\"></div>")
                .append("<div><label>Role</label><select name=\"role\">")
                .append("<option value=\"Participant\">Participant</option>")
                .append("<option value=\"Creator\">Creator</option>")
                .append("<option value=\"Admin\">Admin</option>")
                .append("</select></div>")
                .append("</div><div style=\"margin-top:12px\"><button type=\"submit\" class=\"btn\">Add User</button></div>")
                .append("</form></div>");

            html.append("<div class=\"card\"><h2>Registered Accounts (").append(allUsers.size()).append(")</h2>")
                .append("<table><thead><tr><th>ID</th><th>Name</th><th>Email</th><th>Role</th><th>Actions</th></tr></thead><tbody>");
            for (User u : allUsers) {
                html.append("<tr>")
                    .append("<td>#").append(u.getId()).append("</td>")
                    .append("<td>").append(HtmlTemplate.escapeHtml(u.getName())).append("</td>")
                    .append("<td>").append(HtmlTemplate.escapeHtml(u.getEmail())).append("</td>")
                    .append("<td><span class=\"badge badge-approved\">").append(HtmlTemplate.escapeHtml(u.getRole())).append("</span></td>")
                    .append("<td>");

                html.append("<form class=\"inline-form\" method=\"post\" action=\"/users\" style=\"margin-right:6px\">")
                    .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(HtmlTemplate.escapeHtml(csrf)).append("\">")
                    .append("<input type=\"hidden\" name=\"action\" value=\"update\">")
                    .append("<input type=\"hidden\" name=\"userId\" value=\"").append(u.getId()).append("\">")
                    .append("<input type=\"hidden\" name=\"name\" value=\"").append(HtmlTemplate.escapeHtml(u.getName())).append("\">")
                    .append("<input type=\"hidden\" name=\"email\" value=\"").append(HtmlTemplate.escapeHtml(u.getEmail())).append("\">")
                    .append("<select name=\"role\" style=\"width:auto;padding:4px 6px\">")
                    .append(roleOption("Participant", u.getRole()))
                    .append(roleOption("Creator", u.getRole()))
                    .append(roleOption("Admin", u.getRole()))
                    .append("</select> ")
                    .append("<button type=\"submit\" class=\"btn btn-secondary btn-sm\">Save Role</button>")
                    .append("</form>");

                if (u.getId() != user.getId()) {
                    html.append("<form class=\"inline-form\" method=\"post\" action=\"/users\">")
                        .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(HtmlTemplate.escapeHtml(csrf)).append("\">")
                        .append("<input type=\"hidden\" name=\"action\" value=\"delete\">")
                        .append("<input type=\"hidden\" name=\"userId\" value=\"").append(u.getId()).append("\">")
                        .append("<button type=\"submit\" class=\"btn btn-danger btn-sm\">Delete</button>")
                        .append("</form>");
                }
                html.append("</td></tr>");
            }
            html.append("</tbody></table></div>");

            renderAuthedPage(req, resp, user, "Manage Users", "users", html.toString());
        } catch (SQLException e) {
            setFlash(req, "error", "Could not load user directory.");
            resp.sendRedirect("/dashboard");
        }
    }

    private static String kpiCard(String label, String value) {
        return "<div class=\"kpi\"><div class=\"label\">" + HtmlTemplate.escapeHtml(label)
            + "</div><div class=\"value\">" + HtmlTemplate.escapeHtml(value) + "</div></div>";
    }

    private static String roleOption(String role, String current) {
        return "<option value=\"" + role + "\"" + (role.equals(current) ? " selected" : "") + ">" + role + "</option>";
    }
}
