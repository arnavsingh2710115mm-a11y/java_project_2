package quiz;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Generic in-memory ID index backed by a {@link HashMap} for fast lookups of refreshed records.
 *
 * @param <T> model type indexed by integer database ID
 */
public final class DataRepository<T> {

    private final Map<Integer, T> records = new HashMap<>();

    /**
     * Stores a non-null record under its positive database ID.
     *
     * @param id positive database ID
     * @param record non-null record to index
     */
    public void put(int id, T record) {
        if (id <= 0) {
            throw new IllegalArgumentException("Use the ID of a saved record.");
        }
        records.put(id, Objects.requireNonNull(record));
    }

    /**
     * Looks up an indexed record by ID.
     *
     * @param id database ID
     * @return matching record, or {@code null} if not present
     */
    public T findById(int id) {
        return records.get(id);
    }

    /**
     * Returns the number of records currently stored in the index.
     *
     * @return entry count
     */
    public int size() {
        return records.size();
    }

    /**
     * Removes all entries from the index before reloading fresh data.
     */
    public void clear() {
        records.clear();
    }
}
