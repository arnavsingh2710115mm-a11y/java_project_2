package quiz.servlet;

import java.io.IOException;
import java.sql.SQLException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import quiz.User;
import quiz.UserDAO;

/**
 * Handles HTML form authentication workflows:
 * <ul>
 *   <li>{@code /setup} — First-time Administrator setup when the database has no users.</li>
 *   <li>{@code /login} — Email/password authentication and {@link HttpSession} creation.</li>
 *   <li>{@code /register} — Self-registration for Participant and Creator accounts.</li>
 *   <li>{@code /logout} — Session termination using {@link HttpSession#invalidate()}.</li>
 * </ul>
 */
@WebServlet(name = "AuthServlet", urlPatterns = {"/login", "/register", "/setup", "/logout"})
public class AuthServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected String getMappedUrlPatterns() {
        return "/login, /register, /setup, /logout";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String path = req.getRequestURI();

        if ("/logout".equals(path)) {
            performLogout(req, resp);
            return;
        }

        if (getLoggedInUser(req) != null) {
            resp.sendRedirect("/dashboard");
            return;
        }

        try {
            boolean needsSetup = userDAO.needsSetup();
            if (needsSetup) {
                renderSetupForm(resp, null, "", "");
                return;
            }
            if ("/setup".equals(path)) {
                resp.sendRedirect("/login");
                return;
            }
            if ("/register".equals(path)) {
                renderRegisterForm(resp, null, "", "", "Participant");
                return;
            }

            String notice = param(req, "notice");
            String flashType = null;
            String flashMessage = null;
            if ("login_required".equals(notice)) {
                flashType = "info";
                flashMessage = "Please sign in to access your dashboard.";
            } else if ("logged_out".equals(notice)) {
                flashType = "ok";
                flashMessage = "You have been logged out and your HttpSession was invalidated.";
            }
            renderLoginForm(resp, flashType, flashMessage, "");
        } catch (SQLException e) {
            sendHtml(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                HtmlTemplate.renderAuthPage("Database Error", "error",
                    "Could not reach the database. Please try again.", ""));
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String path = req.getRequestURI();

        if ("/logout".equals(path)) {
            performLogout(req, resp);
            return;
        }

        try {
            if ("/setup".equals(path)) {
                handleSetupPost(req, resp);
            } else if ("/register".equals(path)) {
                handleRegisterPost(req, resp);
            } else {
                handleLoginPost(req, resp);
            }
        } catch (SQLException e) {
            String state = e.getSQLState() != null ? e.getSQLState() : "";
            String message = "23505".equals(state)
                ? "An account with that email address already exists."
                : "Database error while processing your form. Please try again.";
            if ("/register".equals(path)) {
                renderRegisterForm(resp, message, param(req, "name"), param(req, "email"), param(req, "role"));
            } else if ("/setup".equals(path)) {
                renderSetupForm(resp, message, param(req, "name"), param(req, "email"));
            } else {
                renderLoginForm(resp, "error", message, param(req, "email"));
            }
        }
    }

    private void handleSetupPost(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, IOException {
        String name = param(req, "name");
        String email = param(req, "email");
        String password = req.getParameter("password") != null ? req.getParameter("password") : "";

        try {
            User admin = userDAO.setupAdmin(name, email, password);
            startUserSession(req, admin);
            setFlash(req, "ok", "Administrator account created. Welcome, " + admin.getName() + "!");
            resp.sendRedirect("/dashboard");
        } catch (IllegalArgumentException e) {
            renderSetupForm(resp, e.getMessage(), name, email);
        }
    }

    private void handleLoginPost(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, IOException {
        String email = param(req, "email");
        String password = req.getParameter("password") != null ? req.getParameter("password") : "";

        try {
            User user = userDAO.login(email, password);
            startUserSession(req, user);
            setFlash(req, "ok", "Signed in as " + user.getName() + " (" + user.getRole() + ").");
            resp.sendRedirect("/dashboard");
        } catch (IllegalArgumentException e) {
            renderLoginForm(resp, "error", e.getMessage(), email);
        }
    }

    private void handleRegisterPost(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, IOException {
        String name = param(req, "name");
        String email = param(req, "email");
        String password = req.getParameter("password") != null ? req.getParameter("password") : "";
        String role = param(req, "role");

        try {
            if (userDAO.needsSetup()) {
                renderSetupForm(resp, "Create the first administrator account before registering users.", name, email);
                return;
            }
            User user = userDAO.register(name, email, password, role);
            startUserSession(req, user);
            setFlash(req, "ok", "Account registered! Welcome to the Quiz Platform, " + user.getName() + ".");
            resp.sendRedirect("/dashboard");
        } catch (IllegalArgumentException e) {
            renderRegisterForm(resp, e.getMessage(), name, email, role.isEmpty() ? "Participant" : role);
        }
    }

    private void performLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            User user = getLoggedInUser(req);
            String who = user != null ? user.getEmail() : "anonymous";
            session.invalidate();
            ServletLifecycleTracker.recordEvent(
                "SESSION_INVALIDATE",
                "Invalidated HttpSession on logout for " + who
            );
        }
        resp.sendRedirect("/login?notice=logged_out");
    }

    private void renderLoginForm(HttpServletResponse resp, String flashType, String flashMessage,
                                 String email) throws IOException {
        String body = "<div class=\"card\">"
            + "<h1>Sign In</h1>"
            + "<p class=\"muted\">Enter your registered email and password to start a Servlet HttpSession.</p>"
            + "<form method=\"post\" action=\"/login\">"
            + "<label for=\"email\">Email Address</label>"
            + "<input id=\"email\" type=\"email\" name=\"email\" required value=\"" + HtmlTemplate.escapeHtml(email) + "\">"
            + "<label for=\"password\">Password</label>"
            + "<input id=\"password\" type=\"password\" name=\"password\" required minlength=\"8\">"
            + "<div style=\"margin-top:16px\" class=\"actions\">"
            + "<button type=\"submit\" class=\"btn\">Sign In</button>"
            + "<a class=\"btn btn-secondary\" href=\"/register\">Create Account</a>"
            + "</div></form></div>";
        sendHtml(resp, HttpServletResponse.SC_OK,
            HtmlTemplate.renderAuthPage("Sign In", flashType, flashMessage, body));
    }

    private void renderRegisterForm(HttpServletResponse resp, String error,
                                    String name, String email, String role) throws IOException {
        String pSel = "Participant".equals(role) ? " selected" : "";
        String cSel = "Creator".equals(role) ? " selected" : "";
        String body = "<div class=\"card\">"
            + "<h1>Create Account</h1>"
            + "<p class=\"muted\">Register as a Participant (take quizzes) or Creator (author quizzes).</p>"
            + "<form method=\"post\" action=\"/register\">"
            + "<label for=\"name\">Full Name</label>"
            + "<input id=\"name\" type=\"text\" name=\"name\" required maxlength=\"100\" value=\"" + HtmlTemplate.escapeHtml(name) + "\">"
            + "<label for=\"email\">Email Address</label>"
            + "<input id=\"email\" type=\"email\" name=\"email\" required maxlength=\"200\" value=\"" + HtmlTemplate.escapeHtml(email) + "\">"
            + "<label for=\"password\">Password (min 8 characters)</label>"
            + "<input id=\"password\" type=\"password\" name=\"password\" required minlength=\"8\">"
            + "<label for=\"role\">Role</label>"
            + "<select id=\"role\" name=\"role\">"
            + "<option value=\"Participant\"" + pSel + ">Participant</option>"
            + "<option value=\"Creator\"" + cSel + ">Creator</option>"
            + "</select>"
            + "<div style=\"margin-top:16px\" class=\"actions\">"
            + "<button type=\"submit\" class=\"btn\">Register</button>"
            + "<a class=\"btn btn-secondary\" href=\"/login\">Back to Login</a>"
            + "</div></form></div>";
        sendHtml(resp, HttpServletResponse.SC_OK,
            HtmlTemplate.renderAuthPage("Register", error != null ? "error" : null, error, body));
    }

    private void renderSetupForm(HttpServletResponse resp, String error,
                                 String name, String email) throws IOException {
        String body = "<div class=\"card\">"
            + "<h1>Initial Administrator Setup</h1>"
            + "<p class=\"muted\">No users exist yet. Create the first Administrator account to initialize the platform.</p>"
            + "<form method=\"post\" action=\"/setup\">"
            + "<label for=\"name\">Administrator Name</label>"
            + "<input id=\"name\" type=\"text\" name=\"name\" required maxlength=\"100\" value=\"" + HtmlTemplate.escapeHtml(name) + "\">"
            + "<label for=\"email\">Administrator Email</label>"
            + "<input id=\"email\" type=\"email\" name=\"email\" required maxlength=\"200\" value=\"" + HtmlTemplate.escapeHtml(email) + "\">"
            + "<label for=\"password\">Password (min 8 characters)</label>"
            + "<input id=\"password\" type=\"password\" name=\"password\" required minlength=\"8\">"
            + "<div style=\"margin-top:16px\">"
            + "<button type=\"submit\" class=\"btn\">Create Administrator</button>"
            + "</div></form></div>";
        sendHtml(resp, HttpServletResponse.SC_OK,
            HtmlTemplate.renderAuthPage("Initial Setup", error != null ? "error" : null, error, body));
    }
}
