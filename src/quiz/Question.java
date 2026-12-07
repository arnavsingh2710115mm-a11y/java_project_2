package quiz;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Immutable multiple-choice question with four unique options, a correct answer index,
 * and an optional explanation shown in graded reports.
 */
public class Question {

    public final String text;
    public final String[] options;
    public final int correctAnswer;
    public final String explanation;

    /**
     * Creates and validates a multiple-choice question.
     * Uses a {@link HashSet} to ensure all four options are distinct after trimming and lowercasing.
     *
     * @param text question prompt text
     * @param options array of exactly four answer choices
     * @param correctAnswer index of the correct option (0 to 3)
     * @param explanation optional feedback shown after submission
     */
    public Question(String text, String[] options, int correctAnswer, String explanation) {
        this.text = text.trim();
        this.options = options.clone();
        this.correctAnswer = correctAnswer;
        this.explanation = explanation.trim();

        if (this.text.isEmpty() || this.text.length() > 2000 || options.length != 4
                || correctAnswer < 0 || correctAnswer > 3 || this.explanation.length() > 2000) {
            throw new IllegalArgumentException(
                "Enter a question, four options and a correct answer. Text limit: 2000 characters."
            );
        }

        Set<String> uniqueOptions = new HashSet<>();
        for (int i = 0; i < 4; i++) {
            this.options[i] = this.options[i].trim();
            if (this.options[i].isEmpty() || this.options[i].length() > 500) {
                throw new IllegalArgumentException("Each option needs 1 to 500 characters.");
            }
            if (!uniqueOptions.add(this.options[i].toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("The four options must be different.");
            }
        }
    }

    /**
     * Returns the question text for display in lists.
     *
     * @return question prompt text
     */
    @Override
    public String toString() {
        return text;
    }
}
