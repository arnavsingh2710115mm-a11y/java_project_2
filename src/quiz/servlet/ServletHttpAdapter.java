package quiz.servlet;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.servlet.ServletConfig;
import javax.servlet.ServletContext;
import javax.servlet.ServletOutputStream;
import javax.servlet.WriteListener;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Package-private HTTP adapter bridging JDK 17's {@link HttpExchange} to the standard
 * Servlet 4.0 interfaces ({@link ServletContext}, {@link ServletConfig}, {@link HttpSession},
 * {@link HttpServletRequest}, and {@link HttpServletResponse}).
 */
final class ServletHttpAdapter {

    private static final String SESSION_COOKIE = "JSESSIONID";
    private static final SecureRandom RANDOM = new SecureRandom();

    private ServletHttpAdapter() {
        // Utility class
    }

    static ServletContext createServletContextProxy(Map<String, Object> contextAttributes) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getContextPath" -> "";
            case "getServerInfo" -> "QuizPlatform Embedded Servlet Container/2.0 (Java 17)";
            case "getMajorVersion" -> 4;
            case "getMinorVersion" -> 0;
            case "getAttribute" -> contextAttributes.get(String.valueOf(args[0]));
            case "setAttribute" -> {
                if (args[1] == null) {
                    contextAttributes.remove(String.valueOf(args[0]));
                } else {
                    contextAttributes.put(String.valueOf(args[0]), args[1]);
                }
                yield null;
            }
            case "removeAttribute" -> {
                contextAttributes.remove(String.valueOf(args[0]));
                yield null;
            }
            case "getAttributeNames" -> Collections.enumeration(new ArrayList<>(contextAttributes.keySet()));
            case "getInitParameterNames" -> Collections.emptyEnumeration();
            case "log" -> {
                System.out.println("[ServletContext] " + args[0]);
                yield null;
            }
            case "toString" -> "QuizPlatformServletContext";
            default -> defaultReturnValue(method.getReturnType());
        };
        return (ServletContext) Proxy.newProxyInstance(
            ServletContext.class.getClassLoader(),
            new Class<?>[]{ServletContext.class},
            handler
        );
    }

    static ServletConfig createServletConfigProxy(String servletName, ServletContext servletContext) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getServletName" -> servletName;
            case "getServletContext" -> servletContext;
            case "getInitParameter" -> null;
            case "getInitParameterNames" -> Collections.emptyEnumeration();
            case "toString" -> "ServletConfig[" + servletName + "]";
            default -> defaultReturnValue(method.getReturnType());
        };
        return (ServletConfig) Proxy.newProxyInstance(
            ServletConfig.class.getClassLoader(),
            new Class<?>[]{ServletConfig.class},
            handler
        );
    }

    static HttpSession createSessionProxy(SessionState state, ResponseBuffer respBuffer,
                                          Map<String, SessionState> sessions,
                                          ServletContext servletContext) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getId" -> state.id;
            case "getCreationTime" -> {
                state.ensureValid();
                yield state.createdAt;
            }
            case "getLastAccessedTime" -> {
                state.ensureValid();
                yield state.lastAccessedAt;
            }
            case "getServletContext" -> servletContext;
            case "getMaxInactiveInterval" -> state.maxInactiveIntervalSeconds;
            case "setMaxInactiveInterval" -> {
                state.maxInactiveIntervalSeconds = (Integer) args[0];
                yield null;
            }
            case "getAttribute", "getValue" -> {
                state.ensureValid();
                yield state.attributes.get(String.valueOf(args[0]));
            }
            case "setAttribute", "putValue" -> {
                state.ensureValid();
                String key = String.valueOf(args[0]);
                if (args[1] == null) {
                    state.attributes.remove(key);
                } else {
                    state.attributes.put(key, args[1]);
                }
                yield null;
            }
            case "removeAttribute", "removeValue" -> {
                state.ensureValid();
                state.attributes.remove(String.valueOf(args[0]));
                yield null;
            }
            case "getAttributeNames" -> {
                state.ensureValid();
                yield Collections.enumeration(new ArrayList<>(state.attributes.keySet()));
            }
            case "getValueNames" -> {
                state.ensureValid();
                yield state.attributes.keySet().toArray(new String[0]);
            }
            case "invalidate" -> {
                state.ensureValid();
                state.invalidated = true;
                state.attributes.clear();
                sessions.remove(state.id);
                respBuffer.expireSessionCookie();
                yield null;
            }
            case "isNew" -> {
                state.ensureValid();
                yield state.isNew;
            }
            case "toString" -> "HttpSession[" + state.id + "]";
            default -> defaultReturnValue(method.getReturnType());
        };
        return (HttpSession) Proxy.newProxyInstance(
            HttpSession.class.getClassLoader(),
            new Class<?>[]{HttpSession.class},
            handler
        );
    }

    static HttpServletRequest createRequestProxy(RequestState state) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getMethod" -> state.exchange.getRequestMethod();
            case "getRequestURI", "getServletPath" -> state.exchange.getRequestURI().getPath();
            case "getContextPath" -> "";
            case "getPathInfo" -> null;
            case "getQueryString" -> state.exchange.getRequestURI().getRawQuery();
            case "getProtocol" -> "HTTP/1.1";
            case "getScheme" -> "http";
            case "getServerName" -> state.serverName();
            case "getServerPort" -> state.port;
            case "getRemoteAddr" -> state.exchange.getRemoteAddress().getAddress().getHostAddress();
            case "getCharacterEncoding" -> state.characterEncoding;
            case "setCharacterEncoding" -> {
                state.characterEncoding = String.valueOf(args[0]);
                yield null;
            }
            case "getContentType" -> state.exchange.getRequestHeaders().getFirst("Content-Type");
            case "getHeader" -> state.exchange.getRequestHeaders().getFirst(String.valueOf(args[0]));
            case "getHeaders" -> {
                List<String> values = state.exchange.getRequestHeaders().get(String.valueOf(args[0]));
                yield Collections.enumeration(values != null ? values : Collections.emptyList());
            }
            case "getHeaderNames" ->
                Collections.enumeration(new ArrayList<>(state.exchange.getRequestHeaders().keySet()));
            case "getParameter" -> {
                List<String> list = state.params.get(String.valueOf(args[0]));
                yield (list == null || list.isEmpty()) ? null : list.get(0);
            }
            case "getParameterValues" -> {
                List<String> list = state.params.get(String.valueOf(args[0]));
                yield (list == null || list.isEmpty()) ? null : list.toArray(new String[0]);
            }
            case "getParameterNames" -> Collections.enumeration(new ArrayList<>(state.params.keySet()));
            case "getParameterMap" -> {
                Map<String, String[]> copy = new LinkedHashMap<>();
                for (Map.Entry<String, List<String>> e : state.params.entrySet()) {
                    copy.put(e.getKey(), e.getValue().toArray(new String[0]));
                }
                yield Collections.unmodifiableMap(copy);
            }
            case "getCookies" -> state.cookies;
            case "getSession" -> {
                boolean create = (args == null || args.length == 0) || Boolean.TRUE.equals(args[0]);
                yield state.resolveSession(create);
            }
            case "getRequestedSessionId" -> state.findSessionCookieId();
            case "getAttribute" -> state.attributes.get(String.valueOf(args[0]));
            case "setAttribute" -> {
                if (args[1] == null) {
                    state.attributes.remove(String.valueOf(args[0]));
                } else {
                    state.attributes.put(String.valueOf(args[0]), args[1]);
                }
                yield null;
            }
            case "removeAttribute" -> {
                state.attributes.remove(String.valueOf(args[0]));
                yield null;
            }
            case "getAttributeNames" -> Collections.enumeration(new ArrayList<>(state.attributes.keySet()));
            case "getServletContext" -> state.servletContext;
            case "toString" -> "HttpServletRequest[" + state.exchange.getRequestMethod()
                + " " + state.exchange.getRequestURI() + "]";
            default -> defaultReturnValue(method.getReturnType());
        };
        return (HttpServletRequest) Proxy.newProxyInstance(
            HttpServletRequest.class.getClassLoader(),
            new Class<?>[]{HttpServletRequest.class},
            handler
        );
    }

    static HttpServletResponse createResponseProxy(ResponseBuffer buffer) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "setStatus" -> {
                buffer.status = (Integer) args[0];
                yield null;
            }
            case "getStatus" -> buffer.status;
            case "sendError" -> {
                buffer.status = (Integer) args[0];
                String msg = (args.length > 1 && args[1] != null)
                    ? String.valueOf(args[1]) : ("HTTP " + buffer.status);
                buffer.setContentType("text/plain; charset=UTF-8");
                buffer.getWriter().write(msg);
                yield null;
            }
            case "sendRedirect" -> {
                buffer.status = HttpServletResponse.SC_FOUND;
                buffer.setHeader("Location", String.valueOf(args[0]));
                yield null;
            }
            case "setContentType" -> {
                buffer.setContentType(String.valueOf(args[0]));
                yield null;
            }
            case "getContentType" -> buffer.contentType;
            case "setCharacterEncoding" -> {
                buffer.characterEncoding = String.valueOf(args[0]);
                yield null;
            }
            case "getCharacterEncoding" -> buffer.characterEncoding;
            case "setHeader", "setIntHeader" -> {
                buffer.setHeader(String.valueOf(args[0]), String.valueOf(args[1]));
                yield null;
            }
            case "addHeader" -> {
                buffer.addHeader(String.valueOf(args[0]), String.valueOf(args[1]));
                yield null;
            }
            case "getHeader" -> buffer.getHeader(String.valueOf(args[0]));
            case "containsHeader" -> buffer.getHeader(String.valueOf(args[0])) != null;
            case "addCookie" -> {
                buffer.addCookie((Cookie) args[0]);
                yield null;
            }
            case "getWriter" -> buffer.getWriter();
            case "getOutputStream" -> buffer.getOutputStream();
            case "isCommitted" -> buffer.committed;
            case "encodeRedirectURL", "encodeURL" -> String.valueOf(args[0]);
            case "toString" -> "HttpServletResponse[status=" + buffer.status + "]";
            default -> defaultReturnValue(method.getReturnType());
        };
        return (HttpServletResponse) Proxy.newProxyInstance(
            HttpServletResponse.class.getClassLoader(),
            new Class<?>[]{HttpServletResponse.class},
            handler
        );
    }

    private static String newSessionId() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static Map<String, List<String>> parseParameters(HttpExchange exchange) throws IOException {
        Map<String, List<String>> params = new LinkedHashMap<>();
        String query = exchange.getRequestURI().getRawQuery();
        if (query != null && !query.isEmpty()) {
            parseUrlEncoded(query, params);
        }
        String method = exchange.getRequestMethod();
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method))
                && (contentType == null
                    || contentType.toLowerCase(Locale.ROOT).startsWith("application/x-www-form-urlencoded"))) {
            byte[] raw = exchange.getRequestBody().readNBytes(2_097_152);
            if (raw.length > 0) {
                parseUrlEncoded(new String(raw, StandardCharsets.UTF_8), params);
            }
        }
        return params;
    }

    private static void parseUrlEncoded(String encoded, Map<String, List<String>> target) {
        for (String pair : encoded.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = URLDecoder.decode(eq >= 0 ? pair.substring(0, eq) : pair, StandardCharsets.UTF_8);
            String val = eq >= 0 ? URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8) : "";
            target.computeIfAbsent(key, k -> new ArrayList<>()).add(val);
        }
    }

    private static Cookie[] parseCookies(HttpExchange exchange) {
        List<String> headers = exchange.getRequestHeaders().get("Cookie");
        if (headers == null || headers.isEmpty()) {
            return new Cookie[0];
        }
        List<Cookie> cookies = new ArrayList<>();
        for (String header : headers) {
            for (String token : header.split(";")) {
                String[] kv = token.trim().split("=", 2);
                if (kv.length == 2 && !kv[0].isEmpty()) {
                    cookies.add(new Cookie(kv[0], kv[1]));
                }
            }
        }
        return cookies.toArray(new Cookie[0]);
    }

    private static Object defaultReturnValue(Class<?> returnType) {
        if (!returnType.isPrimitive() || returnType == void.class) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == double.class) {
            return 0.0d;
        }
        if (returnType == float.class) {
            return 0.0f;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        return '\0';
    }

    /** In-memory state for a single cookie-backed {@link HttpSession}. */
    static final class SessionState {

        final String id;
        final long createdAt;
        volatile long lastAccessedAt;
        volatile int maxInactiveIntervalSeconds = BaseServlet.SESSION_TIMEOUT_SECONDS;
        volatile boolean invalidated;
        volatile boolean isNew = true;
        final Map<String, Object> attributes = new ConcurrentHashMap<>();

        SessionState(String id) {
            this.id = id;
            this.createdAt = System.currentTimeMillis();
            this.lastAccessedAt = this.createdAt;
        }

        boolean isExpired(long now) {
            return invalidated
                || (maxInactiveIntervalSeconds > 0
                    && (now - lastAccessedAt) > maxInactiveIntervalSeconds * 1000L);
        }

        void ensureValid() {
            if (invalidated) {
                throw new IllegalStateException("HttpSession has already been invalidated.");
            }
        }
    }

    /** Per-request parsed parameters, cookies, attributes, and resolved session. */
    static final class RequestState {

        final HttpExchange exchange;
        final ResponseBuffer respBuffer;
        final Map<String, SessionState> sessions;
        final ServletContext servletContext;
        final int port;
        final Map<String, List<String>> params;
        final Cookie[] cookies;
        final Map<String, Object> attributes = new LinkedHashMap<>();
        String characterEncoding = "UTF-8";
        SessionState activeSession;

        RequestState(HttpExchange exchange, ResponseBuffer respBuffer,
                     Map<String, SessionState> sessions, ServletContext servletContext, int port)
                throws IOException {
            this.exchange = exchange;
            this.respBuffer = respBuffer;
            this.sessions = sessions;
            this.servletContext = servletContext;
            this.port = port;
            this.params = parseParameters(exchange);
            this.cookies = parseCookies(exchange);
        }

        String serverName() {
            String host = exchange.getRequestHeaders().getFirst("Host");
            if (host == null || host.isBlank()) {
                return "localhost";
            }
            int colon = host.indexOf(':');
            return colon >= 0 ? host.substring(0, colon) : host;
        }

        String findSessionCookieId() {
            for (Cookie cookie : cookies) {
                if (SESSION_COOKIE.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
            return null;
        }

        HttpSession resolveSession(boolean create) {
            long now = System.currentTimeMillis();
            if (activeSession != null && !activeSession.isExpired(now)) {
                return createSessionProxy(activeSession, respBuffer, sessions, servletContext);
            }
            String cookieId = findSessionCookieId();
            if (cookieId != null) {
                SessionState existing = sessions.get(cookieId);
                if (existing != null && !existing.isExpired(now)) {
                    existing.lastAccessedAt = now;
                    existing.isNew = false;
                    activeSession = existing;
                    return createSessionProxy(existing, respBuffer, sessions, servletContext);
                }
                if (existing != null) {
                    sessions.remove(cookieId);
                }
            }
            if (!create) {
                return null;
            }
            String id = newSessionId();
            SessionState created = new SessionState(id);
            sessions.put(id, created);
            activeSession = created;
            respBuffer.setSessionCookie(id);
            return createSessionProxy(created, respBuffer, sessions, servletContext);
        }
    }

    /** Buffered HTTP response headers and body flushed once {@code service()} returns. */
    static final class ResponseBuffer {

        int status = HttpServletResponse.SC_OK;
        String contentType = "text/html; charset=UTF-8";
        String characterEncoding = "UTF-8";
        boolean committed;
        final Map<String, List<String>> headers = new LinkedHashMap<>();
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintWriter writer;
        ServletOutputStream outputStream;

        void setContentType(String type) {
            this.contentType = type;
            setHeader("Content-Type", type);
        }

        void setHeader(String name, String value) {
            List<String> list = new ArrayList<>();
            list.add(value);
            headers.put(name, list);
        }

        void addHeader(String name, String value) {
            headers.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
        }

        String getHeader(String name) {
            List<String> list = headers.get(name);
            return (list == null || list.isEmpty()) ? null : list.get(0);
        }

        void setSessionCookie(String sessionId) {
            replaceSessionCookie(SESSION_COOKIE + "=" + sessionId + "; Path=/; HttpOnly; SameSite=Lax");
        }

        void expireSessionCookie() {
            replaceSessionCookie(SESSION_COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
        }

        private void replaceSessionCookie(String cookieHeader) {
            List<String> list = headers.computeIfAbsent("Set-Cookie", k -> new ArrayList<>());
            list.removeIf(v -> v.startsWith(SESSION_COOKIE + "="));
            list.add(cookieHeader);
        }

        void addCookie(Cookie cookie) {
            StringBuilder sb = new StringBuilder();
            sb.append(cookie.getName()).append('=').append(cookie.getValue());
            sb.append("; Path=").append(cookie.getPath() != null ? cookie.getPath() : "/");
            if (cookie.getMaxAge() >= 0) {
                sb.append("; Max-Age=").append(cookie.getMaxAge());
            }
            if (cookie.isHttpOnly()) {
                sb.append("; HttpOnly");
            }
            if (cookie.getSecure()) {
                sb.append("; Secure");
            }
            addHeader("Set-Cookie", sb.toString());
        }

        PrintWriter getWriter() {
            if (writer == null) {
                writer = new PrintWriter(new OutputStreamWriter(bytes, StandardCharsets.UTF_8), true);
            }
            return writer;
        }

        ServletOutputStream getOutputStream() {
            if (outputStream == null) {
                outputStream = new ServletOutputStream() {
                    @Override
                    public boolean isReady() {
                        return true;
                    }

                    @Override
                    public void setWriteListener(WriteListener writeListener) {
                        // Synchronous buffer
                    }

                    @Override
                    public void write(int b) {
                        bytes.write(b);
                    }
                };
            }
            return outputStream;
        }

        void flushTo(HttpExchange exchange) throws IOException {
            if (writer != null) {
                writer.flush();
            }
            if (outputStream != null) {
                outputStream.flush();
            }
            Headers outHeaders = exchange.getResponseHeaders();
            if (!headers.containsKey("Content-Type") && status != HttpServletResponse.SC_FOUND) {
                setHeader("Content-Type", contentType);
            }
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                for (String val : entry.getValue()) {
                    outHeaders.add(entry.getKey(), val);
                }
            }
            byte[] payload = bytes.toByteArray();
            committed = true;
            if (status == HttpServletResponse.SC_FOUND && payload.length == 0) {
                exchange.sendResponseHeaders(status, -1);
            } else {
                exchange.sendResponseHeaders(status, payload.length);
                exchange.getResponseBody().write(payload);
            }
        }
    }
}
