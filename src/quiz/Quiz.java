package quiz;

import java.util.ArrayList;
import java.util.List;

/**
 * Data model representing a quiz and its ordered list of multiple-choice questions.
 */
public class Quiz {

    public int id;
    public int creatorId;
    public String title;
    public String category;
    public int durationSeconds;
    public String status;
    public String reviewNote = "";
    public List<Question> questions = new ArrayList<>();

    /**
     * Creates a quiz model with core metadata fields.
     *
     * @param id database quiz ID (0 for an unsaved quiz)
     * @param creatorId user ID of the creator
     * @param title quiz title
     * @param category quiz category
     * @param durationSeconds allowed attempt time in seconds
     * @param status workflow status ({@code Draft}, {@code Pending}, {@code Approved}, or {@code Rejected})
     */
    public Quiz(int id, int creatorId, String title, String category,
                int durationSeconds, String status) {
        this.id = id;
        this.creatorId = creatorId;
        this.title = title;
        this.category = category;
        this.durationSeconds = durationSeconds;
        this.status = status;
    }
}
