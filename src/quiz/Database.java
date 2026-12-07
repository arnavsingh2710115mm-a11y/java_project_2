package quiz;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Database bootstrap helper.
 * Uses local H2 storage for desktop/local runs and PostgreSQL when DATABASE_URL is configured.
 */
public class Database {

    /**
     * Opens a JDBC connection through the shared connection factory.
     *
     * @return an open JDBC connection
     * @throws SQLException if connecting to the database fails
     */
    public static Connection connect() throws SQLException {
        return DatabaseConnection.getConnection();
    }

    /**
     * Creates all core database tables if they do not already exist.
     * Supports both local filesystem execution and packaged WAR/classpath execution.
     *
     * @throws Exception if the schema script cannot be read or executed
     */
    public static void initialize() throws Exception {
        if (System.getProperty("quiz.db") == null && isBlank(System.getenv("DATABASE_URL"))) {
            Files.createDirectories(Paths.get("data"));
        }
        String schema = loadSqlScript("database/schema.sql");
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            for (String sql : schema.split(";")) {
                if (!sql.trim().isEmpty()) {
                    statement.execute(sql);
                }
            }
        }
    }

    /**
     * Loads an SQL script from the working directory or falls back to the classpath
     * (useful when deployed inside Apache Tomcat as a WAR archive).
     *
     * @param relativePath relative path such as {@code database/schema.sql}
     * @return the UTF-8 SQL text
     * @throws IOException if the SQL file cannot be found in either location
     */
    public static String loadSqlScript(String relativePath) throws IOException {
        Path diskPath = Paths.get(relativePath);
        if (Files.exists(diskPath)) {
            return Files.readString(diskPath, StandardCharsets.UTF_8);
        }
        try (InputStream stream = Database.class.getClassLoader().getResourceAsStream(relativePath)) {
            if (stream != null) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        throw new IOException("SQL schema file not found: " + relativePath);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
