package quiz;

/**
 * Custom checked exception thrown when a requested quiz does not exist or has been deleted.
 */
public class QuizNotFoundException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a new exception referencing the missing quiz ID.
     *
     * @param quizId database ID that could not be found
     */
    public QuizNotFoundException(int quizId) {
        super("Quiz #" + quizId + " no longer exists. Refresh the quiz list and try again.");
    }
}
