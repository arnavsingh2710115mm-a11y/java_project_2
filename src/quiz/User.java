package quiz;

import java.util.List;

/**
 * Abstract base model for all Quiz Platform user roles.
 * Subclasses ({@code Admin}, {@code QuizCreator}, and {@code Participant}) override
 * {@link #getRole()} and {@link #getPermissions()} to provide role-based polymorphism.
 */
public abstract class User {

    private final int id;
    private final String name;
    private final String email;

    /**
     * Creates a user record with shared identity fields.
     *
     * @param id database user ID
     * @param name display name
     * @param email normalized login email
     */
    public User(int id, String name, String email) {
        this.id = id;
        this.name = name;
        this.email = email;
    }

    /**
     * Returns the user's database ID.
     *
     * @return user ID
     */
    public int getId() {
        return id;
    }

    /**
     * Returns the user's full name.
     *
     * @return user name
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the user's email address.
     *
     * @return user email
     */
    public String getEmail() {
        return email;
    }

    /**
     * Returns the role name for this user subclass.
     *
     * @return {@code "Admin"}, {@code "Creator"}, or {@code "Participant"}
     */
    public abstract String getRole();

    /**
     * Returns the immutable list of permissions granted to this role.
     *
     * @return list of permission descriptions
     */
    public abstract List<String> getPermissions();

    /**
     * Factory method that creates the concrete role subclass matching {@code role}.
     *
     * @param id database user ID
     * @param name display name
     * @param email normalized email
     * @param role role name ({@code Admin}, {@code Creator}, or {@code Participant})
     * @return concrete {@link User} instance
     */
    public static User fromRole(int id, String name, String email, String role) {
        switch (role) {
            case "Admin":
                return new Admin(id, name, email);
            case "Creator":
                return new QuizCreator(id, name, email);
            case "Participant":
                return new Participant(id, name, email);
            default:
                throw new IllegalArgumentException("Unknown role.");
        }
    }
}

/**
 * Administrator user with full user, quiz, approval, and result permissions.
 */
class Admin extends User {

    public Admin(int id, String name, String email) {
        super(id, name, email);
    }

    @Override
    public String getRole() {
        return "Admin";
    }

    @Override
    public List<String> getPermissions() {
        return List.of(
            "Manage users",
            "Manage all quizzes",
            "Approve or reject quizzes",
            "View all results"
        );
    }
}

/**
 * Quiz Creator user who authors quizzes, submits them for review, and views results for own quizzes.
 */
class QuizCreator extends User {

    public QuizCreator(int id, String name, String email) {
        super(id, name, email);
    }

    @Override
    public String getRole() {
        return "Creator";
    }

    @Override
    public List<String> getPermissions() {
        return List.of(
            "Manage own quizzes",
            "Submit quizzes for approval",
            "View results for own quizzes"
        );
    }
}

/**
 * Participant user who takes approved quizzes and views personal attempt reports.
 */
class Participant extends User {

    public Participant(int id, String name, String email) {
        super(id, name, email);
    }

    @Override
    public String getRole() {
        return "Participant";
    }

    @Override
    public List<String> getPermissions() {
        return List.of(
            "Take approved quizzes",
            "View own results"
        );
    }
}
