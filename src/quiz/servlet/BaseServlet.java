package quiz.servlet;

import java.io.IOException;
import java.io.PrintWriter;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import javax.servlet.ServletConfig;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import quiz.Database;
import quiz.User;
import quiz.WebStore;

/**
 * Shared base class for all Review 2 {@link HttpServlet} implementations.
 * <p>
 * Demonstrates the complete Java Servlet Lifecycle:
 * <ol>
 *   <li>{@link #init(ServletConfig)} — initializes database schema once and logs startup.</li>
 *   <li>{@link #service(HttpServletRequest, HttpServletResponse)} — counts requests, applies
 *       security headers, and dispatches to {@code doGet()} / {@code doPost()}.</li>
 *   <li>{@link #destroy()} — logs clean shutdown when the Servlet container stops.</li>
 * </ol>
 * Also centralizes {@link HttpSession} management, flash messages, and CSRF token validation.
 */
public abstract class BaseServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    /** Session attribute storing the authenticated {@link User} object. */
    public static final String SESSION_USER = "loggedInUser";

    /** Session attribute storing the user's login timestamp string. */
    public static final String SESSION_LOGIN_TIME = "loginTime";

    /** Session attribute storing the per-session CSRF protection token. */
    public static final String SESSION_CSRF = "csrfToken";

    /** Session attribute storing one-time flash banner type and message. */
    private static final String SESSION_FLASH_TYPE = "flashType";
    private static final String SESSION_FLASH_MESSAGE = "flashMessage";

    /** Default session timeout: 30 minutes (1800 seconds). */
    public static final int SESSION_TIMEOUT_SECONDS = 30 * 60;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Object DB_INIT_LOCK = new Object();
    private static volatile boolean databaseInitialized = false;
    private static final DateTimeFormatter TIME_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    /**
     * Subclasses return their URL pattern summary for lifecycle display.
     *
     * @return human-readable URL pattern list
     */
    protected abstract String getMappedUrlPatterns();

    /**
     * Servlet Lifecycle Stage 1: {@code init(ServletConfig)}.
     * Invoked once by the Servlet container before any requests are handled.
     */
    @Override
    public void init(ServletConfig config) throws ServletException {
        super.init(config);
        ensureDatabaseReady();
        String name = resolveServletName();
        ServletLifecycleTracker.recordInit(name, getMappedUrlPatterns());
        System.out.println("[Servlet Lifecycle] init() completed for " + name
            + " -> " + getMappedUrlPatterns());
    }

    /**
     * Servlet Lifecycle Stage 2: {@code service(HttpServletRequest, HttpServletResponse)}.
     * Applies UTF-8 encoding and security headers, records request metrics, then delegates
     * to {@code HttpServlet.service()} which invokes {@code doGet()} or {@code doPost()}.
     */
    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("X-Frame-Options", "DENY");
        resp.setHeader("Cache-Control", "no-store");

        ServletLifecycleTracker.recordRequest(resolveServletName(), req.getMethod(), req.getRequestURI());
        super.service(req, resp);
    }

    /**
     * Servlet Lifecycle Stage 3: {@code destroy()}.
     * Invoked once by the Servlet container when shutting down.
     */
    @Override
    public void destroy() {
        String name = resolveServletName();
        ServletLifecycleTracker.recordDestroy(name);
        System.out.println("[Servlet Lifecycle] destroy() completed for " + name);
        super.destroy();
    }

    /**
     * Resets the one-time database initialization flag (used by automated tests switching DB URLs).
     */
    public static void resetDatabaseInitFlag() {
        synchronized (DB_INIT_LOCK) {
            databaseInitialized = false;
        }
    }

    private void ensureDatabaseReady() throws ServletException {
        if (databaseInitialized) {
            return;
        }
        synchronized (DB_INIT_LOCK) {
            if (!databaseInitialized) {
                try {
                    Database.initialize();
                    WebStore.initialize();
                    databaseInitialized = true;
                } catch (Exception e) {
                    throw new ServletException("Failed to initialize database during Servlet init().", e);
                }
            }
        }
    }

    protected String resolveServletName() {
        String configured = getServletConfig() != null ? getServletConfig().getServletName() : null;
        return (configured != null && !configured.isBlank()) ? configured : getClass().getSimpleName();
    }

    /**
     * Reads the authenticated {@link User} from the existing {@link HttpSession}, or returns {@code null}.
     */
    protected User getLoggedInUser(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(SESSION_USER);
        return (value instanceof User user) ? user : null;
    }

    /**
     * Creates a fresh {@link HttpSession} for the signed-in user, configures the 30-minute timeout,
     * and stores user identity, login timestamp, and a CSRF token in session attributes.
     */
    protected HttpSession startUserSession(HttpServletRequest req, User user) {
        HttpSession existing = req.getSession(false);
        if (existing != null) {
            existing.invalidate();
        }
        HttpSession session = req.getSession(true);
        session.setMaxInactiveInterval(SESSION_TIMEOUT_SECONDS);
        session.setAttribute(SESSION_USER, user);
        session.setAttribute(SESSION_LOGIN_TIME, TIME_FORMAT.format(Instant.now()));
        session.setAttribute(SESSION_CSRF, generateToken());
        ServletLifecycleTracker.recordEvent(
            "SESSION_CREATE",
            "Created HttpSession for " + user.getEmail() + " (" + user.getRole() + ")"
        );
        return session;
    }

    /**
     * Ensures a user is logged in; otherwise saves an informational flash message and redirects to {@code /login}.
     *
     * @return the authenticated {@link User}, or {@code null} if a redirect was sent
     */
    protected User requireLogin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = getLoggedInUser(req);
        if (user == null) {
            resp.sendRedirect("/login?notice=login_required");
            return null;
        }
        return user;
    }

    /**
     * Stores a one-time notification banner inside the user's {@link HttpSession}.
     */
    protected void setFlash(HttpServletRequest req, String type, String message) {
        HttpSession session = req.getSession(true);
        session.setAttribute(SESSION_FLASH_TYPE, type);
        session.setAttribute(SESSION_FLASH_MESSAGE, message);
    }

    /**
     * Retrieves and removes any pending flash notification from the {@link HttpSession}.
     *
     * @return 2-element array {@code [type, message]}, or {@code null} if none
     */
    protected String[] consumeFlash(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object message = session.getAttribute(SESSION_FLASH_MESSAGE);
        if (!(message instanceof String text) || text.isBlank()) {
            return null;
        }
        Object typeObj = session.getAttribute(SESSION_FLASH_TYPE);
        session.removeAttribute(SESSION_FLASH_TYPE);
        session.removeAttribute(SESSION_FLASH_MESSAGE);
        return new String[]{typeObj instanceof String s ? s : "info", text};
    }

    /**
     * Returns the current session's CSRF token, creating one if absent.
     */
    protected String getCsrfToken(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return "";
        }
        Object existing = session.getAttribute(SESSION_CSRF);
        if (existing instanceof String token && !token.isBlank()) {
            return token;
        }
        String fresh = generateToken();
        session.setAttribute(SESSION_CSRF, fresh);
        return fresh;
    }

    /**
     * Validates the submitted {@code csrfToken} form parameter against the token stored in {@link HttpSession}.
     */
    protected boolean isCsrfValid(HttpServletRequest req) {
        String expected = getCsrfToken(req);
        String submitted = param(req, "csrfToken");
        if (expected.isEmpty() || submitted.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            submitted.getBytes(StandardCharsets.UTF_8)
        );
    }

    /**
     * Sends a complete HTML response with HTTP status and UTF-8 content type.
     */
    protected void sendHtml(HttpServletResponse resp, int statusCode, String html) throws IOException {
        resp.setStatus(statusCode);
        resp.setContentType("text/html; charset=UTF-8");
        PrintWriter writer = resp.getWriter();
        writer.write(html);
        writer.flush();
    }

    /**
     * Renders a full authenticated page including any pending session flash message.
     */
    protected void renderAuthedPage(HttpServletRequest req, HttpServletResponse resp, User user,
                                    String title, String activeNav, String bodyHtml) throws IOException {
        String[] flash = consumeFlash(req);
        String flashType = flash != null ? flash[0] : null;
        String flashMsg = flash != null ? flash[1] : null;
        sendHtml(resp, HttpServletResponse.SC_OK,
            HtmlTemplate.renderPage(title, user, activeNav, getCsrfToken(req), flashType, flashMsg, bodyHtml));
    }

    /**
     * Returns a trimmed, non-null request parameter value.
     */
    protected String param(HttpServletRequest req, String name) {
        String value = req.getParameter(name);
        return value == null ? "" : value.trim();
    }

    /**
     * Parses an integer request parameter safely with a fallback value.
     */
    protected int intParam(HttpServletRequest req, String name, int fallback) {
        String value = param(req, name);
        if (value.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String generateToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
