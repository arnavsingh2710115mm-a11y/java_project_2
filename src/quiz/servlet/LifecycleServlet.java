package quiz.servlet;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import quiz.User;
import quiz.servlet.ServletLifecycleTracker.LifecycleEvent;
import quiz.servlet.ServletLifecycleTracker.ServletMetric;

/**
 * Live Servlet Lifecycle &amp; Session Inspector ({@code /lifecycle}).
 * <p>
 * Provides a real-time visual demonstration of Review 2 requirements during viva:
 * <ul>
 *   <li>Every registered {@code HttpServlet}'s {@code init()} timestamp, state, and GET/POST request counts.</li>
 *   <li>Current {@link HttpSession} ID, creation time, last accessed time, timeout, and attribute keys.</li>
 *   <li>Live chronological log of {@code init()}, {@code service()}, session, and {@code destroy()} events.</li>
 * </ul>
 */
@WebServlet(name = "LifecycleServlet", urlPatterns = {"/lifecycle"})
public class LifecycleServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    @Override
    protected String getMappedUrlPatterns() {
        return "/lifecycle";
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        User user = requireLogin(req, resp);
        if (user == null) {
            return;
        }

        List<ServletMetric> metrics = ServletLifecycleTracker.getMetricsSnapshot();
        List<LifecycleEvent> events = ServletLifecycleTracker.getRecentEvents();
        HttpSession session = req.getSession(false);

        StringBuilder html = new StringBuilder();
        html.append("<div class=\"card\">")
            .append("<h1>Servlet Lifecycle &amp; Session Monitor</h1>")
            .append("<p class=\"muted\">Live runtime proof of Java Servlet API lifecycle methods (<code>init()</code>, <code>service()</code> / <code>doGet()</code> / <code>doPost()</code>, <code>destroy()</code>) and <code>HttpSession</code> state.</p>")
            .append("<div class=\"grid\" style=\"margin-top:14px\">")
            .append("<div class=\"kpi\"><div class=\"label\">Registered Servlets</div><div class=\"value\">").append(metrics.size()).append("</div></div>")
            .append("<div class=\"kpi\"><div class=\"label\">Active HttpSessions</div><div class=\"value\">").append(ServletLifecycleTracker.getActiveSessionCount()).append("</div></div>")
            .append("<div class=\"kpi\"><div class=\"label\">Container Info</div><div class=\"value\" style=\"font-size:1rem;margin-top:8px\">")
            .append(HtmlTemplate.escapeHtml(getServletContext().getServerInfo())).append("</div></div>")
            .append("</div></div>");

        html.append("<div class=\"card\"><h2>Registered HttpServlets (init / service / destroy)</h2>")
            .append("<table><thead><tr>")
            .append("<th>Servlet Name</th><th>URL Patterns</th><th>Lifecycle State</th><th>init() Timestamp</th><th>GET</th><th>POST</th><th>Total service()</th>")
            .append("</tr></thead><tbody>");
        for (ServletMetric m : metrics) {
            String badge = "INITIALIZED".equals(m.getState()) ? "badge-approved" : "badge-rejected";
            html.append("<tr>")
                .append("<td><strong>").append(HtmlTemplate.escapeHtml(m.getServletName())).append("</strong></td>")
                .append("<td><span class=\"code-pill\">").append(HtmlTemplate.escapeHtml(m.getUrlPatterns())).append("</span></td>")
                .append("<td><span class=\"badge ").append(badge).append("\">").append(HtmlTemplate.escapeHtml(m.getState())).append("</span></td>")
                .append("<td>").append(HtmlTemplate.escapeHtml(m.getInitializedAt())).append("</td>")
                .append("<td>").append(m.getGetRequests()).append("</td>")
                .append("<td>").append(m.getPostRequests()).append("</td>")
                .append("<td><strong>").append(m.getTotalRequests()).append("</strong></td>")
                .append("</tr>");
        }
        html.append("</tbody></table></div>");

        if (session != null) {
            List<String> attrNames = new ArrayList<>();
            Enumeration<String> names = session.getAttributeNames();
            while (names != null && names.hasMoreElements()) {
                attrNames.add(names.nextElement());
            }
            String maskedId = session.getId().length() > 16
                ? session.getId().substring(0, 16) + "..."
                : session.getId();

            html.append("<div class=\"card\"><h2>Current HttpSession Details</h2>")
                .append("<table><tbody>")
                .append("<tr><th>Session ID (JSESSIONID)</th><td><span class=\"code-pill\">").append(HtmlTemplate.escapeHtml(maskedId)).append("</span></td></tr>")
                .append("<tr><th>Created At</th><td>").append(formatMillis(session.getCreationTime())).append("</td></tr>")
                .append("<tr><th>Last Accessed</th><td>").append(formatMillis(session.getLastAccessedTime())).append("</td></tr>")
                .append("<tr><th>Max Inactive Interval</th><td>").append(session.getMaxInactiveInterval()).append(" seconds (")
                .append(session.getMaxInactiveInterval() / 60).append(" minutes)</td></tr>")
                .append("<tr><th>Stored Attribute Keys</th><td>").append(HtmlTemplate.escapeHtml(String.join(", ", attrNames))).append("</td></tr>")
                .append("</tbody></table></div>");
        }

        html.append("<div class=\"card\"><h2>Recent Lifecycle Event Log</h2>")
            .append("<table><thead><tr><th>Timestamp</th><th>Stage</th><th>Details</th></tr></thead><tbody>");
        for (LifecycleEvent ev : events) {
            String badge = switch (ev.getStage()) {
                case "INIT", "SESSION_CREATE" -> "badge-approved";
                case "DESTROY", "SESSION_INVALIDATE" -> "badge-rejected";
                default -> "badge-draft";
            };
            html.append("<tr>")
                .append("<td>").append(HtmlTemplate.escapeHtml(ev.getTimestamp())).append("</td>")
                .append("<td><span class=\"badge ").append(badge).append("\">").append(HtmlTemplate.escapeHtml(ev.getStage())).append("</span></td>")
                .append("<td>").append(HtmlTemplate.escapeHtml(ev.getDetail())).append("</td>")
                .append("</tr>");
        }
        html.append("</tbody></table></div>");

        renderAuthedPage(req, resp, user, "Servlet Lifecycle Monitor", "lifecycle", html.toString());
    }

    private static String formatMillis(long millis) {
        return millis > 0 ? TIME_FORMAT.format(Instant.ofEpochMilli(millis)) : "-";
    }
}
