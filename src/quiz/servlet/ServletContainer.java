package quiz.servlet;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.servlet.ServletContext;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import quiz.QuizMaintenanceService;

/**
 * Lightweight, zero-setup Embedded Servlet Container for running all Review 2
 * {@link HttpServlet} classes directly with JDK 17 (no external Tomcat install required).
 * <p>
 * Manages the full Servlet lifecycle:
 * <ol>
 *   <li>Initializes each {@link HttpServlet} via {@code init(ServletConfig)}.</li>
 *   <li>Dispatches incoming HTTP GET/POST requests through {@code service(ServletRequest, ServletResponse)}
 *       using {@link ServletHttpAdapter} to provide {@link HttpServletRequest},
 *       {@link HttpServletResponse}, and cookie-backed {@code HttpSession}.</li>
 *   <li>Invokes {@code destroy()} cleanly on server stop or JVM shutdown.</li>
 * </ol>
 */
public final class ServletContainer {

    private final Map<String, HttpServlet> routes = new LinkedHashMap<>();
    private final List<HttpServlet> registeredServlets = new ArrayList<>();
    private final Map<String, ServletHttpAdapter.SessionState> sessions = new ConcurrentHashMap<>();
    private final Map<String, Object> contextAttributes = new ConcurrentHashMap<>();
    private final ServletContext servletContext;

    private HttpServer server;
    private ThreadPoolExecutor requestPool;
    private ScheduledExecutorService scheduler;
    private volatile boolean started;

    /**
     * Creates an empty container and wires active session tracking to {@link ServletLifecycleTracker}.
     */
    public ServletContainer() {
        this.servletContext = ServletHttpAdapter.createServletContextProxy(contextAttributes);
        ServletLifecycleTracker.setActiveSessionSupplier(() -> {
            purgeExpiredSessions();
            return sessions.size();
        });
    }

    /**
     * Application entry point for launching the Review 2 Servlet Portal directly.
     *
     * @param args command-line arguments (unused)
     * @throws Exception if the server cannot initialize or bind to the configured port
     */
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        ServletContainer container = createDefaultContainer();
        container.start(port);
        Runtime.getRuntime().addShutdownHook(new Thread(container::stop, "servlet-shutdown-hook"));
        System.out.println("============================================================");
        System.out.println(" Java Quiz Platform - Review 2 Servlet Portal");
        System.out.println(" Open in browser: http://localhost:" + container.getPort());
        System.out.println(" Press Ctrl+C in this window to stop the Servlet container.");
        System.out.println("============================================================");
    }

    /**
     * Creates a container pre-registered with all 7 Review 2 Servlets matching {@code web.xml}.
     *
     * @return configured {@link ServletContainer}
     */
    public static ServletContainer createDefaultContainer() {
        ServletContainer container = new ServletContainer();
        container.register("AuthServlet", new AuthServlet(), "/login", "/register", "/setup", "/logout");
        container.register("DashboardServlet", new DashboardServlet(), "/dashboard", "/users");
        container.register("QuizServlet", new QuizServlet(),
            "/quizzes", "/quiz/create", "/quiz/edit", "/quiz/inspect", "/quiz/action");
        container.register("TakeQuizServlet", new TakeQuizServlet(), "/take-quiz");
        container.register("ResultServlet", new ResultServlet(), "/results", "/results/export");
        container.register("LeaderboardServlet", new LeaderboardServlet(), "/leaderboard");
        container.register("LifecycleServlet", new LifecycleServlet(), "/lifecycle");
        return container;
    }

    /**
     * Registers a Servlet instance with one or more exact URL paths.
     *
     * @param servletName logical Servlet name exposed via {@code ServletConfig}
     * @param servlet Servlet instance to manage
     * @param paths URL patterns routed to this Servlet
     */
    public void register(String servletName, HttpServlet servlet, String... paths) {
        registeredServlets.add(servlet);
        for (String path : paths) {
            routes.put(path, servlet);
        }
        contextAttributes.put("servletName:" + System.identityHashCode(servlet), servletName);
    }

    /**
     * Initializes all registered Servlets via {@code init(ServletConfig)} and starts listening on {@code port}.
     *
     * @param port TCP port (pass {@code 0} in tests to bind an ephemeral port)
     * @throws Exception if initialization or binding fails
     */
    public synchronized void start(int port) throws Exception {
        if (started) {
            return;
        }
        for (HttpServlet servlet : registeredServlets) {
            String key = "servletName:" + System.identityHashCode(servlet);
            String name = String.valueOf(contextAttributes.getOrDefault(key, servlet.getClass().getSimpleName()));
            servlet.init(ServletHttpAdapter.createServletConfigProxy(name, servletContext));
        }

        server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 64);
        server.createContext("/", this::handleExchange);
        requestPool = new ThreadPoolExecutor(
            4, 16, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(100),
            new ThreadPoolExecutor.CallerRunsPolicy()
        );
        server.setExecutor(requestPool);
        server.start();

        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(new QuizMaintenanceService(), 2, 2, TimeUnit.SECONDS);
        scheduler.scheduleWithFixedDelay(this::purgeExpiredSessions, 1, 1, TimeUnit.MINUTES);
        started = true;
    }

    /**
     * Returns the bound local TCP port after {@link #start(int)}, or {@code -1} if not started.
     *
     * @return listening TCP port
     */
    public int getPort() {
        return server != null ? server.getAddress().getPort() : -1;
    }

    /**
     * Stops the HTTP listener, shuts down background threads, clears active sessions,
     * and invokes {@link HttpServlet#destroy()} on every registered Servlet.
     */
    public synchronized void stop() {
        if (!started) {
            return;
        }
        started = false;
        if (server != null) {
            server.stop(1);
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        if (requestPool != null) {
            requestPool.shutdownNow();
        }
        for (HttpServlet servlet : registeredServlets) {
            try {
                servlet.destroy();
            } catch (Exception e) {
                System.err.println("Error destroying servlet: " + e.getMessage());
            }
        }
        sessions.clear();
    }

    private void handleExchange(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if ("/".equals(path) || path.isEmpty()) {
                exchange.getResponseHeaders().set("Location", "/dashboard");
                exchange.sendResponseHeaders(302, -1);
                return;
            }
            if ("/health".equals(path)) {
                byte[] ok = "{\"status\":\"ok\",\"mode\":\"servlet\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                exchange.sendResponseHeaders(200, ok.length);
                exchange.getResponseBody().write(ok);
                return;
            }

            HttpServlet servlet = routes.get(path);
            if (servlet == null) {
                byte[] notFound = "<h1>404 Not Found</h1><p><a href=\"/dashboard\">Go to Dashboard</a></p>"
                    .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
                exchange.sendResponseHeaders(404, notFound.length);
                exchange.getResponseBody().write(notFound);
                return;
            }

            ServletHttpAdapter.ResponseBuffer respBuffer = new ServletHttpAdapter.ResponseBuffer();
            ServletHttpAdapter.RequestState reqState =
                new ServletHttpAdapter.RequestState(exchange, respBuffer, sessions, servletContext, getPort());
            HttpServletRequest req = ServletHttpAdapter.createRequestProxy(reqState);
            HttpServletResponse resp = ServletHttpAdapter.createResponseProxy(respBuffer);

            servlet.service((ServletRequest) req, (ServletResponse) resp);
            respBuffer.flushTo(exchange);
        } catch (ServletException | RuntimeException e) {
            System.err.println("[ServletContainer] Unhandled error: "
                + e.getClass().getSimpleName() + ": " + e.getMessage());
            byte[] err = "<h1>500 Internal Server Error</h1><p>Please check server console logs.</p>"
                .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(500, err.length);
            exchange.getResponseBody().write(err);
        } finally {
            exchange.close();
        }
    }

    private void purgeExpiredSessions() {
        long now = System.currentTimeMillis();
        sessions.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
    }
}
