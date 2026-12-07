package quiz;

import java.sql.SQLException;

/**
 * Scheduled background {@link Runnable} that automatically submits overdue web quiz attempts
 * even if the participant has closed their browser window.
 */
public final class QuizMaintenanceService implements Runnable {

    /**
     * Scans for expired attempts via {@link WebStore#expire()} and submits them safely.
     */
    @Override
    public void run() {
        try {
            // WebStore.access is synchronized and locks the attempt row in a transaction.
            WebStore.expire();
        } catch (SQLException | RuntimeException e) {
            // Handle failures so the scheduler can retry on its next run.
            System.err.println("Attempt maintenance failed: " + e.getClass().getSimpleName());
        }
    }
}
