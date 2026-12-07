package quiz;

import java.util.HashMap;
import java.util.Map;

/**
 * Thread-safe timer and answer tracker shared between UI/Servlet request threads and
 * background countdown threads during an active quiz attempt.
 */
public class QuizSession {

    private final long startedAt = System.nanoTime();
    private final int durationSeconds;
    private final Map<Integer, Integer> answers = new HashMap<>();
    private boolean finished;
    private int timeUsed;

    /**
     * Starts a new timed quiz session.
     *
     * @param durationSeconds total allowed time in seconds
     */
    public QuizSession(int durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    /**
     * Returns the number of seconds remaining before the session expires.
     *
     * @return remaining seconds (0 once expired)
     */
    public synchronized int remainingSeconds() {
        long elapsed = (System.nanoTime() - startedAt) / 1_000_000_000L;
        return Math.max(0, durationSeconds - (int) elapsed);
    }

    /**
     * Records a selected option for a question if the session is still active.
     *
     * @param question zero-based question index
     * @param option zero-based option index (0 to 3)
     * @return {@code true} if the answer was accepted, or {@code false} if finished/expired
     */
    public synchronized boolean answer(int question, int option) {
        if (finished || remainingSeconds() == 0) {
            return false;
        }
        answers.put(question, option);
        return true;
    }

    /**
     * Returns a defensive copy of the currently recorded answers.
     *
     * @return map from question index to selected option index
     */
    public synchronized Map<Integer, Integer> getAnswers() {
        return new HashMap<>(answers);
    }

    /**
     * Returns the elapsed time in seconds recorded when {@link #finish()} was called.
     *
     * @return elapsed seconds
     */
    public synchronized int getTimeUsed() {
        return timeUsed;
    }

    /**
     * Checks whether this quiz session has already been finalized.
     *
     * @return {@code true} if finished
     */
    public synchronized boolean isFinished() {
        return finished;
    }

    /**
     * Marks the session as finished atomically so concurrent finish attempts have only one winner.
     *
     * @return {@code true} for the first caller that finishes the session, {@code false} thereafter
     */
    public synchronized boolean finish() {
        if (finished) {
            return false;
        }
        finished = true;
        timeUsed = durationSeconds - remainingSeconds();
        return true;
    }
}
