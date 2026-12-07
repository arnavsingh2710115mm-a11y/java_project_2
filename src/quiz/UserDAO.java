package quiz;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Data Access Object for user authentication, account registration, and admin CRUD operations.
 */
public class UserDAO implements Repository<User> {

    /**
     * Checks whether the {@code users} table is empty and requires initial administrator setup.
     *
     * @return {@code true} if no user accounts exist yet
     * @throws SQLException if a database error occurs
     */
    public boolean needsSetup() throws SQLException {
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM users");
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getInt(1) == 0;
        }
    }

    /**
     * Creates the first Administrator account on a fresh database.
     *
     * @param name administrator display name
     * @param email administrator email address
     * @param password plain-text password (at least 8 characters)
     * @return newly created Admin {@link User}
     * @throws SQLException if a database error occurs
     */
    public User setupAdmin(String name, String email, String password) throws SQLException {
        if (!needsSetup()) {
            throw new IllegalArgumentException("The administrator has already been created.");
        }
        return insert(name, email, password, "Admin");
    }

    /**
     * Self-registers a new Participant or Creator account.
     *
     * @param name display name
     * @param email email address
     * @param password plain-text password (at least 8 characters)
     * @param role {@code "Participant"} or {@code "Creator"}
     * @return newly created {@link User}
     * @throws SQLException if a database error occurs
     */
    public User register(String name, String email, String password, String role) throws SQLException {
        if (!role.equals("Participant") && !role.equals("Creator")) {
            throw new IllegalArgumentException("Registration allows Participant or Creator only.");
        }
        return insert(name, email, password, role);
    }

    /**
     * Creates a user of any role on behalf of an authenticated Administrator.
     *
     * @param admin acting administrator
     * @param name new user's display name
     * @param email new user's email address
     * @param password plain-text password (at least 8 characters)
     * @param role {@code "Admin"}, {@code "Creator"}, or {@code "Participant"}
     * @return newly created {@link User}
     * @throws SQLException if a database error occurs
     */
    public User create(User admin, String name, String email, String password, String role)
            throws SQLException {
        requireAdmin(admin);
        return insert(name, email, password, role);
    }

    /**
     * Authenticates a user by normalized email and salted password hash.
     *
     * @param email login email address
     * @param password plain-text password
     * @return authenticated {@link User} subclass
     * @throws SQLException if a database error occurs
     */
    public User login(String email, String password) throws SQLException {
        String sql = "SELECT * FROM users WHERE email = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email.trim().toLowerCase(Locale.ROOT));
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next() && Passwords.matches(password, resultSet.getString("password_hash"))) {
                    return readUser(resultSet);
                }
            }
        }
        throw new IllegalArgumentException("Email or password is incorrect.");
    }

    /**
     * Lists all registered users (Administrator only).
     *
     * @param viewer acting administrator
     * @return all users ordered by ID
     * @throws SQLException if a database error occurs
     */
    @Override
    public List<User> findAll(User viewer) throws SQLException {
        requireAdmin(viewer);
        List<User> users = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT * FROM users ORDER BY id");
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                users.add(readUser(resultSet));
            }
        }
        return users;
    }

    /**
     * Updates a user's name, email, and role (Administrator only).
     *
     * @param admin acting administrator
     * @param id target user ID
     * @param name updated display name
     * @param email updated email address
     * @param role updated role
     * @throws SQLException if a database error occurs
     */
    public void update(User admin, int id, String name, String email, String role) throws SQLException {
        requireAdmin(admin);
        validate(name, email, role);
        if (id == admin.getId() && !role.equals("Admin")) {
            throw new IllegalArgumentException("You cannot remove your own admin role.");
        }

        try (Connection connection = DatabaseConnection.getConnection()) {
            // A creator with existing quizzes must remain a creator or admin.
            String quizCountSql = "SELECT COUNT(*) FROM quizzes WHERE creator_id = ?";
            try (PreparedStatement countStmt = connection.prepareStatement(quizCountSql)) {
                countStmt.setInt(1, id);
                try (ResultSet resultSet = countStmt.executeQuery()) {
                    resultSet.next();
                    if (resultSet.getInt(1) > 0 && role.equals("Participant")) {
                        throw new IllegalArgumentException(
                            "This user owns quizzes. Keep the Creator or Admin role."
                        );
                    }
                }
            }

            String updateSql = "UPDATE users SET name = ?, email = ?, role = ? WHERE id = ?";
            try (PreparedStatement updateStmt = connection.prepareStatement(updateSql)) {
                updateStmt.setString(1, name.trim());
                updateStmt.setString(2, email.trim().toLowerCase(Locale.ROOT));
                updateStmt.setString(3, role);
                updateStmt.setInt(4, id);
                updateStmt.executeUpdate();
            }
        }
    }

    /**
     * Deletes an unused user account (Administrator only).
     *
     * @param admin acting administrator
     * @param id target user ID
     * @throws SQLException if a database error or foreign-key constraint occurs
     */
    public void delete(User admin, int id) throws SQLException {
        requireAdmin(admin);
        if (id == admin.getId()) {
            throw new IllegalArgumentException("You cannot delete the account you are using.");
        }
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
            statement.setInt(1, id);
            statement.executeUpdate();
        }
    }

    /**
     * Verifies that the supplied user is a signed-in Administrator.
     *
     * @param user candidate user
     */
    public static void requireAdmin(User user) {
        if (user == null || !user.getRole().equals("Admin")) {
            throw new IllegalArgumentException("Administrator access required.");
        }
    }

    private void validate(String name, String email, String role) {
        if (name.trim().isEmpty() || name.trim().length() > 100) {
            throw new IllegalArgumentException("Name must contain 1 to 100 characters.");
        }
        if (!email.trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+") || email.trim().length() > 200) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        User.fromRole(0, name, email, role);
    }

    private User insert(String name, String email, String password, String role) throws SQLException {
        validate(name, email, role);
        if (password.length() < 8) {
            throw new IllegalArgumentException("Use a password with at least 8 characters.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String sql = "INSERT INTO users(name, email, password_hash, role) VALUES(?, ?, ?, ?)";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name.trim());
            statement.setString(2, normalizedEmail);
            statement.setString(3, Passwords.hash(password));
            statement.setString(4, role);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return User.fromRole(keys.getInt(1), name.trim(), normalizedEmail, role);
            }
        }
    }

    private User readUser(ResultSet resultSet) throws SQLException {
        return User.fromRole(
            resultSet.getInt("id"),
            resultSet.getString("name"),
            resultSet.getString("email"),
            resultSet.getString("role")
        );
    }
}
