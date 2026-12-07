package quiz.servlet;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntSupplier;

/**
 * Thread-safe registry that records live Servlet lifecycle transitions
 * ({@code init()}, {@code service()}/{@code doGet()}/{@code doPost()}, and {@code destroy()})
 * as well as HttpSession events.
 * <p>
 * Used both for clear server console logging and for the interactive {@code /lifecycle}
 * monitor page during Review 2 demonstrations.
 */
public final class ServletLifecycleTracker {

    private static final int MAX_EVENTS = 40;
    private static final DateTimeFormatter TIME_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private static final Map<String, ServletMetric> METRICS = new ConcurrentHashMap<>();
    private static final Deque<LifecycleEvent> EVENTS = new ConcurrentLinkedDeque<>();
    private static volatile IntSupplier activeSessionSupplier = () -> 0;

    private ServletLifecycleTracker() {
        // Utility class
    }

    /** Per-servlet live lifecycle counters and timestamps. */
    public static final class ServletMetric {

        private final String servletName;
        private final String urlPatterns;
        private final String initializedAt;
        private volatile String state = "INITIALIZED";
        private volatile String destroyedAt = "-";
        private final AtomicLong totalRequests = new AtomicLong();
        private final AtomicLong getRequests = new AtomicLong();
        private final AtomicLong postRequests = new AtomicLong();

        ServletMetric(String servletName, String urlPatterns, String initializedAt) {
            this.servletName = servletName;
            this.urlPatterns = urlPatterns;
            this.initializedAt = initializedAt;
        }

        /** Returns the registered Servlet name. */
        public String getServletName() {
            return servletName;
        }

        /** Returns the URL patterns handled by this Servlet. */
        public String getUrlPatterns() {
            return urlPatterns;
        }

        /** Returns the timestamp when {@code init()} completed. */
        public String getInitializedAt() {
            return initializedAt;
        }

        /** Returns the current lifecycle state ({@code INITIALIZED} or {@code DESTROYED}). */
        public String getState() {
            return state;
        }

        /** Returns the timestamp when {@code destroy()} ran, or {@code "-"} if still active. */
        public String getDestroyedAt() {
            return destroyedAt;
        }

        /** Returns total requests dispatched through {@code service()}. */
        public long getTotalRequests() {
            return totalRequests.get();
        }

        /** Returns total HTTP GET requests handled. */
        public long getGetRequests() {
            return getRequests.get();
        }

        /** Returns total HTTP POST requests handled. */
        public long getPostRequests() {
            return postRequests.get();
        }
    }

    /** Single timestamped entry in the Servlet lifecycle event log. */
    public static final class LifecycleEvent {

        private final String timestamp;
        private final String stage;
        private final String detail;

        LifecycleEvent(String timestamp, String stage, String detail) {
            this.timestamp = timestamp;
            this.stage = stage;
            this.detail = detail;
        }

        /** Returns the formatted event timestamp. */
        public String getTimestamp() {
            return timestamp;
        }

        /** Returns the lifecycle stage label (e.g., {@code INIT}, {@code SERVICE}, {@code DESTROY}). */
        public String getStage() {
            return stage;
        }

        /** Returns the human-readable event detail. */
        public String getDetail() {
            return detail;
        }
    }

    /**
     * Registers a supplier for active {@code HttpSession} counts from the running container.
     *
     * @param supplier function returning current active session count
     */
    public static void setActiveSessionSupplier(IntSupplier supplier) {
        activeSessionSupplier = (supplier != null) ? supplier : () -> 0;
    }

    /**
     * Returns the current number of active HTTP sessions tracked by the container.
     *
     * @return active session count
     */
    public static int getActiveSessionCount() {
        return activeSessionSupplier.getAsInt();
    }

    /**
     * Records that a Servlet's {@code init(ServletConfig)} lifecycle method has completed.
     *
     * @param servletName registered Servlet name
     * @param urlPatterns mapped URL patterns for display
     */
    public static void recordInit(String servletName, String urlPatterns) {
        String now = formatNow();
        METRICS.put(servletName, new ServletMetric(servletName, urlPatterns, now));
        addEvent("INIT", servletName + " initialized (mapped to " + urlPatterns + ")");
    }

    /**
     * Records a request entering {@code service(HttpServletRequest, HttpServletResponse)}.
     *
     * @param servletName registered Servlet name
     * @param method HTTP method (GET, POST, etc.)
     * @param requestUri requested path
     */
    public static void recordRequest(String servletName, String method, String requestUri) {
        ServletMetric metric = METRICS.computeIfAbsent(
            servletName, key -> new ServletMetric(key, "-", formatNow())
        );
        metric.totalRequests.incrementAndGet();
        if ("GET".equalsIgnoreCase(method)) {
            metric.getRequests.incrementAndGet();
        } else if ("POST".equalsIgnoreCase(method)) {
            metric.postRequests.incrementAndGet();
        }
        addEvent("SERVICE", servletName + " handled " + method + " " + requestUri);
    }

    /**
     * Records that a Servlet's {@code destroy()} lifecycle method was invoked on shutdown.
     *
     * @param servletName registered Servlet name
     */
    public static void recordDestroy(String servletName) {
        ServletMetric metric = METRICS.get(servletName);
        if (metric != null) {
            metric.state = "DESTROYED";
            metric.destroyedAt = formatNow();
        }
        addEvent("DESTROY", servletName + " destroyed cleanly");
    }

    /**
     * Records a custom session or application lifecycle event.
     *
     * @param stage short label such as {@code SESSION_CREATE} or {@code SESSION_INVALIDATE}
     * @param detail human-readable description
     */
    public static void recordEvent(String stage, String detail) {
        addEvent(stage, detail);
    }

    /**
     * Returns a sorted snapshot of all tracked Servlets.
     *
     * @return unmodifiable list of Servlet lifecycle metrics
     */
    public static List<ServletMetric> getMetricsSnapshot() {
        List<ServletMetric> list = new ArrayList<>(METRICS.values());
        list.sort(Comparator.comparing(ServletMetric::getServletName));
        return Collections.unmodifiableList(list);
    }

    /**
     * Returns the most recent lifecycle events (newest first).
     *
     * @return unmodifiable list of recent events
     */
    public static List<LifecycleEvent> getRecentEvents() {
        return Collections.unmodifiableList(new ArrayList<>(EVENTS));
    }

    /**
     * Looks up a single Servlet's lifecycle metric by name (used in automated tests).
     *
     * @param servletName registered Servlet name
     * @return metric or {@code null} if not registered
     */
    public static ServletMetric getMetric(String servletName) {
        return METRICS.get(servletName);
    }

    /**
     * Clears recorded metrics and events (for isolated automated tests).
     */
    public static void reset() {
        METRICS.clear();
        EVENTS.clear();
    }

    private static void addEvent(String stage, String detail) {
        EVENTS.addFirst(new LifecycleEvent(formatNow(), stage, detail));
        while (EVENTS.size() > MAX_EVENTS) {
            EVENTS.pollLast();
        }
    }

    private static String formatNow() {
        return TIME_FORMAT.format(Instant.now());
    }
}
