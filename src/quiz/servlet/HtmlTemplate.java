package quiz.servlet;

import quiz.User;

/**
 * Shared HTML5/CSS page renderer and XSS-safe escaping utility for all Review 2 Servlets.
 * Generates clean, responsive server-rendered HTML pages without external CDN dependencies.
 */
public final class HtmlTemplate {

    private static final String STYLES =
        ":root{--brand:#143b32;--brand-2:#1d5c4e;--accent:#d97706;--bg:#f3f6f5;--card:#ffffff;"
        + "--text:#172320;--muted:#52635e;--border:#d7e0dd;--danger:#b91c1c;--ok:#15803d;}"
        + "*{box-sizing:border-box}"
        + "body{margin:0;font-family:'Segoe UI',system-ui,-apple-system,sans-serif;background:var(--bg);color:var(--text);line-height:1.5}"
        + "a{color:var(--brand-2);text-decoration:none}a:hover{text-decoration:underline}"
        + ".topbar{background:var(--brand);color:#fff;padding:12px 24px;display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:12px;box-shadow:0 2px 8px rgba(0,0,0,.12)}"
        + ".brand{display:flex;align-items:center;gap:10px;font-weight:700;font-size:1.1rem;color:#fff;text-decoration:none}"
        + ".brand-badge{width:32px;height:32px;border-radius:8px;background:#fff;color:var(--brand);display:inline-flex;align-items:center;justify-content:center;font-weight:800}"
        + ".nav{display:flex;flex-wrap:wrap;gap:6px;align-items:center}"
        + ".nav a{color:#d8ebe6;padding:6px 12px;border-radius:6px;font-size:.93rem;font-weight:500}"
        + ".nav a:hover,.nav a.active{background:rgba(255,255,255,.16);color:#fff;text-decoration:none}"
        + ".user-pill{display:flex;align-items:center;gap:10px;font-size:.9rem}"
        + ".role-tag{background:rgba(255,255,255,.2);padding:2px 9px;border-radius:999px;font-size:.78rem;font-weight:600}"
        + ".container{max-width:1100px;margin:24px auto;padding:0 20px 48px}"
        + ".auth-wrap{max-width:460px;margin:52px auto;padding:0 16px}"
        + ".card{background:var(--card);border:1px solid var(--border);border-radius:12px;padding:22px;margin-bottom:20px;box-shadow:0 1px 4px rgba(16,40,34,.05)}"
        + "h1{margin:0 0 8px;font-size:1.65rem;color:var(--brand)}h2{margin:0 0 12px;font-size:1.25rem;color:var(--brand)}h3{margin:0 0 8px;font-size:1.05rem}"
        + ".muted{color:var(--muted);font-size:.92rem}"
        + ".grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:14px;margin-bottom:20px}"
        + ".kpi{background:var(--card);border:1px solid var(--border);border-radius:12px;padding:18px}"
        + ".kpi .label{font-size:.82rem;text-transform:uppercase;letter-spacing:.04em;color:var(--muted)}"
        + ".kpi .value{font-size:1.85rem;font-weight:700;color:var(--brand);margin-top:4px}"
        + ".alert{padding:12px 16px;border-radius:8px;margin-bottom:16px;font-weight:500}"
        + ".alert-ok{background:#e7f6ec;border:1px solid #a7dfc0;color:#14532d}"
        + ".alert-error{background:#fdecec;border:1px solid #f5b8b8;color:#991b1b}"
        + ".alert-info{background:#e8f2fc;border:1px solid #b6d4f5;color:#1e3a8a}"
        + "label{display:block;font-weight:600;font-size:.9rem;margin:10px 0 4px}"
        + "input[type=text],input[type=email],input[type=password],input[type=number],select,textarea{width:100%;padding:9px 11px;border:1px solid #c3d1cd;border-radius:8px;font:inherit;background:#fff}"
        + "textarea{min-height:76px;resize:vertical}"
        + ".btn{display:inline-block;padding:8px 15px;border-radius:8px;border:1px solid transparent;font:inherit;font-weight:600;font-size:.9rem;cursor:pointer;text-decoration:none;background:var(--brand);color:#fff}"
        + ".btn:hover{background:var(--brand-2);text-decoration:none}"
        + ".btn-secondary{background:#fff;color:var(--brand);border-color:#b8cbc5}.btn-secondary:hover{background:#eef4f2}"
        + ".btn-danger{background:var(--danger);color:#fff}.btn-danger:hover{background:#991b1b}"
        + ".btn-ok{background:var(--ok);color:#fff}.btn-ok:hover{background:#166534}"
        + ".btn-sm{padding:5px 10px;font-size:.82rem}"
        + ".inline-form{display:inline}"
        + ".actions{display:flex;flex-wrap:wrap;gap:8px;align-items:center}"
        + ".row-2{display:grid;grid-template-columns:repeat(auto-fit,minmax(220px,1fr));gap:12px}"
        + "table{width:100%;border-collapse:collapse;font-size:.92rem}"
        + "th,td{padding:10px 12px;text-align:left;border-bottom:1px solid var(--border);vertical-align:top}"
        + "th{background:#f0f5f3;color:var(--brand);font-weight:700}"
        + ".badge{display:inline-block;padding:2px 9px;border-radius:999px;font-size:.78rem;font-weight:700}"
        + ".badge-approved,.badge-ok{background:#dcfce7;color:#166534}"
        + ".badge-pending{background:#fef3c7;color:#92400e}"
        + ".badge-draft{background:#e5e7eb;color:#374151}"
        + ".badge-rejected,.badge-error{background:#fee2e2;color:#991b1b}"
        + ".medal-1{background:#fef08a;color:#854d0e}.medal-2{background:#e5e7eb;color:#374151}.medal-3{background:#fed7aa;color:#9a3412}"
        + ".bar-track{background:#e5ecea;border-radius:999px;height:10px;width:120px;overflow:hidden;display:inline-block;vertical-align:middle;margin-right:6px}"
        + ".bar-fill{display:block;background:var(--brand-2);height:100%;border-radius:999px}"
        + ".question-box{border:1px solid var(--border);border-radius:10px;padding:16px;margin-bottom:14px;background:#fafcfb}"
        + ".option-row{display:flex;align-items:center;gap:8px;padding:7px 10px;border:1px solid var(--border);border-radius:8px;margin-top:8px;background:#fff;cursor:pointer}"
        + ".option-row input{width:auto;margin:0}"
        + ".timer-bar{position:sticky;top:12px;z-index:10;background:var(--brand);color:#fff;padding:12px 18px;border-radius:10px;display:flex;justify-content:space-between;align-items:center;margin-bottom:18px;box-shadow:0 4px 12px rgba(0,0,0,.15)}"
        + ".code-pill{font-family:Consolas,monospace;font-size:.84rem;background:#eef3f1;padding:2px 6px;border-radius:4px}"
        + ".footer{text-align:center;color:var(--muted);font-size:.84rem;padding:16px 0 32px}";

    private HtmlTemplate() {
        // Utility class
    }

    /**
     * Escapes special HTML characters to prevent XSS injection.
     *
     * @param input raw user or database text
     * @return HTML-safe string (never {@code null})
     */
    public static String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            switch (ch) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(ch);
            }
        }
        return out.toString();
    }

    /**
     * Renders an authenticated page with top navigation bar, role badge, and logout form.
     *
     * @param title page title
     * @param user currently signed-in user
     * @param activeNav active navigation tab key
     * @param csrfToken session CSRF token for the logout form
     * @param flashType optional alert type ({@code ok}, {@code error}, {@code info})
     * @param flashMessage optional alert message
     * @param bodyHtml main page HTML content
     * @return complete HTML5 document
     */
    public static String renderPage(String title, User user, String activeNav, String csrfToken,
                                    String flashType, String flashMessage, String bodyHtml) {
        StringBuilder html = new StringBuilder(2048);
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">")
            .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
            .append("<title>").append(escapeHtml(title)).append(" | Java Quiz Platform</title>")
            .append("<style>").append(STYLES).append("</style></head><body>");

        html.append("<header class=\"topbar\">")
            .append("<a class=\"brand\" href=\"/dashboard\"><span class=\"brand-badge\">Q</span>Java Quiz Platform</a>")
            .append("<nav class=\"nav\">")
            .append(navLink("/dashboard", "Dashboard", "dashboard".equals(activeNav)))
            .append(navLink("/quizzes", "Quizzes", "quizzes".equals(activeNav)))
            .append(navLink("/results", "Results", "results".equals(activeNav)))
            .append(navLink("/leaderboard", "Leaderboard", "leaderboard".equals(activeNav)));

        if (user != null && "Admin".equals(user.getRole())) {
            html.append(navLink("/users", "Users", "users".equals(activeNav)));
        }
        html.append(navLink("/lifecycle", "Servlet Monitor", "lifecycle".equals(activeNav)))
            .append("</nav>");

        if (user != null) {
            html.append("<div class=\"user-pill\">")
                .append("<span>").append(escapeHtml(user.getName())).append("</span>")
                .append("<span class=\"role-tag\">").append(escapeHtml(user.getRole())).append("</span>")
                .append("<form class=\"inline-form\" method=\"post\" action=\"/logout\">")
                .append("<input type=\"hidden\" name=\"csrfToken\" value=\"").append(escapeHtml(csrfToken)).append("\">")
                .append("<button type=\"submit\" class=\"btn btn-secondary btn-sm\">Logout</button>")
                .append("</form></div>");
        }
        html.append("</header>");

        html.append("<main class=\"container\">");
        appendFlash(html, flashType, flashMessage);
        html.append(bodyHtml)
            .append("</main>")
            .append("<footer class=\"footer\">Java Quiz Platform &mdash; Review 2 Servlet Edition (HttpServlet + HttpSession + JDBC)</footer>")
            .append("</body></html>");
        return html.toString();
    }

    /**
     * Renders a centered authentication page (Login, Register, or First-Admin Setup).
     *
     * @param title page title
     * @param flashType optional alert type
     * @param flashMessage optional alert message
     * @param bodyHtml form card HTML
     * @return complete HTML5 document
     */
    public static String renderAuthPage(String title, String flashType, String flashMessage, String bodyHtml) {
        StringBuilder html = new StringBuilder(1024);
        html.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">")
            .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
            .append("<title>").append(escapeHtml(title)).append(" | Java Quiz Platform</title>")
            .append("<style>").append(STYLES).append("</style></head><body>")
            .append("<header class=\"topbar\">")
            .append("<a class=\"brand\" href=\"/login\"><span class=\"brand-badge\">Q</span>Java Quiz Platform</a>")
            .append("<span class=\"role-tag\">Review 2 &bull; Servlet Portal</span>")
            .append("</header>")
            .append("<main class=\"auth-wrap\">");
        appendFlash(html, flashType, flashMessage);
        html.append(bodyHtml)
            .append("</main>")
            .append("<footer class=\"footer\">Powered by Java HttpServlet, HttpSession, and JDBC</footer>")
            .append("</body></html>");
        return html.toString();
    }

    /**
     * Renders a status pill badge for quiz workflow statuses.
     *
     * @param status Draft, Pending, Approved, or Rejected
     * @return HTML badge markup
     */
    public static String statusBadge(String status) {
        String safe = escapeHtml(status);
        String css = switch (status == null ? "" : status) {
            case "Approved" -> "badge-approved";
            case "Pending" -> "badge-pending";
            case "Rejected" -> "badge-rejected";
            default -> "badge-draft";
        };
        return "<span class=\"badge " + css + "\">" + safe + "</span>";
    }

    private static String navLink(String href, String label, boolean active) {
        return "<a href=\"" + href + "\"" + (active ? " class=\"active\"" : "") + ">"
            + escapeHtml(label) + "</a>";
    }

    private static void appendFlash(StringBuilder html, String flashType, String flashMessage) {
        if (flashMessage == null || flashMessage.isBlank()) {
            return;
        }
        String css = switch (flashType == null ? "info" : flashType) {
            case "ok" -> "alert-ok";
            case "error" -> "alert-error";
            default -> "alert-info";
        };
        html.append("<div class=\"alert ").append(css).append("\">")
            .append(escapeHtml(flashMessage)).append("</div>");
    }
}
