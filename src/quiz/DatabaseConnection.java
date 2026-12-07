package quiz;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Shared JDBC connection factory supporting PostgreSQL (via {@code DATABASE_URL})
 * and local/in-memory H2 databases (for desktop runs, local Servlet runs, and tests).
 */
public final class DatabaseConnection {

    private DatabaseConnection() {
        // Utility class
    }

    /**
     * Opens a new JDBC {@link Connection} based on system properties or environment variables.
     *
     * @return open JDBC connection
     * @throws SQLException if connecting to the configured database fails
     */
    public static Connection getConnection() throws SQLException {
        String override = System.getProperty("quiz.db");
        if (override != null) {
            return DriverManager.getConnection(override, "sa", "");
        }

        String databaseUrl = System.getenv("DATABASE_URL");
        if (databaseUrl != null && !databaseUrl.isBlank()) {
            URI uri = URI.create(databaseUrl);
            if (!"postgres".equals(uri.getScheme()) && !"postgresql".equals(uri.getScheme())) {
                throw new IllegalArgumentException("DATABASE_URL must be a PostgreSQL URL.");
            }
            String[] credentials = uri.getRawUserInfo().split(":", 2);
            String host = uri.getHost();
            if (host.contains(":")) {
                host = "[" + host + "]";
            }
            String query = uri.getRawQuery();
            if (query == null || query.isBlank()) {
                query = "sslmode=require";
            } else if (!query.contains("sslmode=")) {
                query += "&sslmode=require";
            }
            int port = uri.getPort() < 0 ? 5432 : uri.getPort();
            String jdbc = "jdbc:postgresql://" + host + ":" + port + uri.getRawPath() + "?" + query;
            String username = decode(credentials[0]);
            String password = credentials.length > 1 ? decode(credentials[1]) : "";
            return DriverManager.getConnection(jdbc, username, password);
        }

        String defaultUrl = System.getenv().getOrDefault("QUIZ_DB_URL", "jdbc:h2:./data/quiz");
        String defaultUser = System.getenv().getOrDefault("QUIZ_DB_USER", "sa");
        String defaultPassword = System.getenv().getOrDefault("QUIZ_DB_PASSWORD", "");
        return DriverManager.getConnection(defaultUrl, defaultUser, defaultPassword);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
