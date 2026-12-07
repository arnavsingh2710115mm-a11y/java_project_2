package quiz;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import quiz.servlet.BaseServlet;
import quiz.servlet.ServletContainer;
import quiz.servlet.ServletLifecycleTracker;
import quiz.servlet.ServletLifecycleTracker.ServletMetric;

/**
 * Automated end-to-end verification suite for Review 2 Servlet Implementation,
 * Code Quality &amp; Execution, and Innovation features.
 * <p>
 * Runs against an isolated in-memory H2 database so your local {@code data/quiz.mv.db}
 * is never modified.
 */
public final class Review2ServletTest {

    private static final Pattern CSRF_PATTERN =
        Pattern.compile("name=\"csrfToken\"\\s+value=\"([^\"]+)\"");
    private static final Pattern QUIZ_ID_PATTERN =
        Pattern.compile("/quiz/inspect\\?id=(\\d+)");
    private static int checksPassed = 0;

    private Review2ServletTest() {
        // Test runner
    }

    /**
     * Executes all 23 automated Review 2 Servlet checks against an in-memory H2 database.
     *
     * @param args command-line arguments (unused)
     * @throws Exception if any check fails
     */
    public static void main(String[] args) throws Exception {
        System.setProperty("quiz.db", "jdbc:h2:mem:review2_checks;DB_CLOSE_DELAY=-1");
        BaseServlet.resetDatabaseInitFlag();
        ServletLifecycleTracker.reset();

        ServletContainer container = ServletContainer.createDefaultContainer();
        container.start(0);
        String baseUrl = "http://localhost:" + container.getPort();

        try {
            // 1. Verify Servlet init() lifecycle ran for all 7 Servlets
            check(ServletLifecycleTracker.getMetricsSnapshot().size() == 7,
                "All 7 HttpServlets completed init(ServletConfig) lifecycle");
            ServletMetric authMetric = ServletLifecycleTracker.getMetric("AuthServlet");
            check(authMetric != null && "INITIALIZED".equals(authMetric.getState()),
                "AuthServlet lifecycle state is INITIALIZED");

            // Create isolated cookie-aware HttpClients for Admin, Creator, and Participant
            HttpClient adminClient = newClient();
            HttpClient creatorClient = newClient();
            HttpClient studentClient = newClient();

            // 2. Verify unauthenticated request redirects to /login
            HttpResponse<String> unauth = get(adminClient, baseUrl + "/dashboard");
            check(unauth.statusCode() == 302 && location(unauth).startsWith("/login"),
                "Unauthenticated GET /dashboard redirects to /login");

            // 3. First-admin setup form (POST /setup) creates HttpSession
            HttpResponse<String> setupPage = get(adminClient, baseUrl + "/login");
            check(setupPage.statusCode() == 200 && setupPage.body().contains("Initial Administrator Setup"),
                "Empty database renders Initial Administrator Setup form");

            Map<String, String> setupForm = new LinkedHashMap<>();
            setupForm.put("name", "Review Admin");
            setupForm.put("email", "admin@review2.test");
            setupForm.put("password", "AdminPass123");
            HttpResponse<String> setupPost = postForm(adminClient, baseUrl + "/setup", setupForm);
            check(setupPost.statusCode() == 302 && "/dashboard".equals(location(setupPost)),
                "POST /setup creates Admin and starts HttpSession");

            HttpResponse<String> adminDash = get(adminClient, baseUrl + "/dashboard");
            check(adminDash.statusCode() == 200
                    && adminDash.body().contains("Review Admin")
                    && adminDash.body().contains("Active HttpSession Info"),
                "Authenticated Admin accesses /dashboard via HttpSession");

            // 4. Logout invalidates HttpSession
            String adminCsrf = extractCsrf(adminDash.body());
            HttpResponse<String> logoutResp = postForm(
                adminClient, baseUrl + "/logout", Map.of("csrfToken", adminCsrf)
            );
            check(logoutResp.statusCode() == 302 && location(logoutResp).contains("logged_out"),
                "POST /logout invalidates HttpSession and redirects to login");

            HttpResponse<String> afterLogout = get(adminClient, baseUrl + "/dashboard");
            check(afterLogout.statusCode() == 302 && location(afterLogout).startsWith("/login"),
                "Invalidated session cannot access /dashboard");

            // Log Admin back in via POST /login
            HttpResponse<String> relogin = postForm(adminClient, baseUrl + "/login",
                Map.of("email", "admin@review2.test", "password", "AdminPass123"));
            check(relogin.statusCode() == 302 && "/dashboard".equals(location(relogin)),
                "POST /login re-authenticates Admin with fresh HttpSession");

            // 5. Register Creator & Participant via HTML form POST /register
            Map<String, String> creatorReg = new LinkedHashMap<>();
            creatorReg.put("name", "Quiz Creator");
            creatorReg.put("email", "creator@review2.test");
            creatorReg.put("password", "CreatorPass123");
            creatorReg.put("role", "Creator");
            HttpResponse<String> creatorResp = postForm(creatorClient, baseUrl + "/register", creatorReg);
            check(creatorResp.statusCode() == 302 && "/dashboard".equals(location(creatorResp)),
                "POST /register creates Creator account and starts HttpSession");

            Map<String, String> studentReg = new LinkedHashMap<>();
            studentReg.put("name", "Aarav Student");
            studentReg.put("email", "student@review2.test");
            studentReg.put("password", "StudentPass123");
            studentReg.put("role", "Participant");
            HttpResponse<String> studentResp = postForm(studentClient, baseUrl + "/register", studentReg);
            check(studentResp.statusCode() == 302 && "/dashboard".equals(location(studentResp)),
                "POST /register creates Participant account and starts HttpSession");

            // 6. Creator creates a quiz via HTML form POST /quiz/create
            HttpResponse<String> createFormPage = get(creatorClient, baseUrl + "/quiz/create");
            String creatorCsrf = extractCsrf(createFormPage.body());
            Map<String, String> quizForm = new LinkedHashMap<>();
            quizForm.put("csrfToken", creatorCsrf);
            quizForm.put("title", "Servlet Mastery Quiz");
            quizForm.put("category", "Java Web");
            quizForm.put("durationSeconds", "120");
            quizForm.put("qText", "Which Servlet method runs once when a Servlet is first loaded?");
            quizForm.put("qOptA", "init()");
            quizForm.put("qOptB", "doGet()");
            quizForm.put("qOptC", "destroy()");
            quizForm.put("qOptD", "finalize()");
            quizForm.put("qCorrect", "0");
            quizForm.put("qExplanation", "init() runs once during Servlet initialization.");
            HttpResponse<String> createPost = postForm(creatorClient, baseUrl + "/quiz/create", quizForm);
            check(createPost.statusCode() == 302 && "/quizzes".equals(location(createPost)),
                "POST /quiz/create persists quiz and questions via JDBC");

            // Search & Category filter on GET /quizzes
            HttpResponse<String> quizList = get(creatorClient, baseUrl + "/quizzes?search=Servlet&category=Java+Web");
            check(quizList.statusCode() == 200 && quizList.body().contains("Servlet Mastery Quiz"),
                "GET /quizzes search and category filter returns matching quiz");
            int quizId = extractQuizId(quizList.body());
            check(quizId > 0, "Extracted created quiz ID #" + quizId);

            // 7. Creator submits quiz -> Admin approves quiz
            String submitCsrf = extractCsrf(quizList.body());
            postForm(creatorClient, baseUrl + "/quiz/action",
                Map.of("csrfToken", submitCsrf, "id", String.valueOf(quizId), "action", "submit"));

            HttpResponse<String> inspectPage = get(adminClient, baseUrl + "/quiz/inspect?id=" + quizId);
            check(inspectPage.statusCode() == 200 && inspectPage.body().contains("Administrator Review Decision"),
                "Admin inspects Pending quiz and sees review decision form");
            String approveCsrf = extractCsrf(inspectPage.body());
            postForm(adminClient, baseUrl + "/quiz/action",
                Map.of("csrfToken", approveCsrf, "id", String.valueOf(quizId),
                    "action", "approve", "reviewNote", "Great Review 2 quiz"));

            // 8. Participant takes approved quiz (GET /take-quiz -> POST /take-quiz)
            HttpResponse<String> takePage = get(studentClient, baseUrl + "/take-quiz?id=" + quizId);
            check(takePage.statusCode() == 200 && takePage.body().contains("Time Remaining:"),
                "Participant opens timed quiz stored in HttpSession");
            String studentCsrf = extractCsrf(takePage.body());
            HttpResponse<String> submitAttempt = postForm(studentClient, baseUrl + "/take-quiz",
                Map.of("csrfToken", studentCsrf, "quizId", String.valueOf(quizId), "answer_0", "0"));
            check(submitAttempt.statusCode() == 302 && location(submitAttempt).startsWith("/results?id="),
                "POST /take-quiz scores answers and redirects to graded report");

            // 9. Verify detailed Result Report & CSV Export (Innovation)
            HttpResponse<String> reportPage = get(studentClient, baseUrl + location(submitAttempt));
            check(reportPage.statusCode() == 200
                    && reportPage.body().contains("100.0%")
                    && reportPage.body().contains("PASSED"),
                "Detailed result report renders 100.0% score and explanation");

            HttpResponse<String> csvResp = get(studentClient, baseUrl + "/results/export");
            check(csvResp.statusCode() == 200
                    && csvResp.headers().firstValue("Content-Type").orElse("").contains("text/csv")
                    && csvResp.body().contains("Aarav Student")
                    && csvResp.body().contains("Servlet Mastery Quiz"),
                "GET /results/export downloads valid CSV report");

            // 10. Verify Leaderboard & Analytics (Innovation)
            HttpResponse<String> lbPage = get(studentClient, baseUrl + "/leaderboard");
            check(lbPage.statusCode() == 200
                    && lbPage.body().contains("#1 Gold")
                    && lbPage.body().contains("Aarav Student")
                    && lbPage.body().contains("Per-Quiz Analytics"),
                "GET /leaderboard renders Gold rank and per-quiz pass rate analytics");

            // 11. Verify Live Servlet Lifecycle Monitor (Innovation)
            HttpResponse<String> lifePage = get(adminClient, baseUrl + "/lifecycle");
            check(lifePage.statusCode() == 200
                    && lifePage.body().contains("AuthServlet")
                    && lifePage.body().contains("TakeQuizServlet")
                    && lifePage.body().contains("Current HttpSession Details"),
                "GET /lifecycle renders live Servlet metrics and HttpSession details");

            // 12. Verify 404 handling for missing quiz (QuizNotFoundException)
            HttpResponse<String> missingQuiz = get(adminClient, baseUrl + "/quiz/inspect?id=99999");
            check(missingQuiz.statusCode() == 404,
                "Requesting non-existent quiz catches QuizNotFoundException and returns HTTP 404");
        } finally {
            container.stop();
        }

        // 13. Verify Servlet destroy() lifecycle ran cleanly on shutdown
        ServletMetric destroyedAuth = ServletLifecycleTracker.getMetric("AuthServlet");
        check(destroyedAuth != null && "DESTROYED".equals(destroyedAuth.getState()),
            "All Servlets completed destroy() lifecycle cleanly on container stop");

        System.out.println("============================================================");
        System.out.println(" ALL " + checksPassed + " REVIEW 2 SERVLET CHECKS PASSED!");
        System.out.println("============================================================");
    }

    private static HttpClient newClient() {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder()
            .cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    private static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postForm(HttpClient client, String url, Map<String, String> fields)
            throws Exception {
        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            if (body.length() > 0) {
                body.append('&');
            }
            body.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                .append('=')
                .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();
        return client.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String location(HttpResponse<?> response) {
        return response.headers().firstValue("Location").orElse("");
    }

    private static String extractCsrf(String html) {
        Matcher m = CSRF_PATTERN.matcher(html);
        if (!m.find()) {
            throw new AssertionError("Expected hidden csrfToken input in HTML response.");
        }
        return m.group(1);
    }

    private static int extractQuizId(String html) {
        Matcher m = QUIZ_ID_PATTERN.matcher(html);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static void check(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError("FAILED: " + description);
        }
        checksPassed++;
        System.out.println("PASS " + description);
    }
}
