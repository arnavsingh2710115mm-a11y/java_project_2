package quiz;

/**
 * Immutable summary of a completed quiz attempt stored in the {@code attempts} table.
 */
public class Attempt {

    public final int id;
    public final String participant;
    public final String quizTitle;
    public final int score;
    public final int total;
    public final int seconds;
    public final String finishedAt;

    /**
     * Creates an attempt summary record.
     *
     * @param id unique attempt ID
     * @param participant participant display name
     * @param quizTitle title of the quiz at submission time
     * @param score number of correct answers
     * @param total total number of questions
     * @param seconds elapsed time in seconds
     * @param finishedAt completion timestamp string
     */
    public Attempt(int id, String participant, String quizTitle,
                   int score, int total, int seconds, String finishedAt) {
        this.id = id;
        this.participant = participant;
        this.quizTitle = quizTitle;
        this.score = score;
        this.total = total;
        this.seconds = seconds;
        this.finishedAt = finishedAt;
    }

    /**
     * Calculates the percentage score for this attempt.
     *
     * @return score percentage between 0.0 and 100.0
     */
    public double percentage() {
        return 100.0 * score / total;
    }
}
