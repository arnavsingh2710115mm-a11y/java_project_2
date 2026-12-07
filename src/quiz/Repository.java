package quiz;

import java.sql.SQLException;
import java.util.List;

/**
 * Generic read-only repository contract implemented by Data Access Objects.
 *
 * @param <T> model record type returned by the repository
 */
public interface Repository<T> {

    /**
     * Lists all records visible to the given signed-in user.
     *
     * @param viewer authenticated user requesting the records
     * @return list of accessible records
     * @throws SQLException if a database error occurs
     */
    List<T> findAll(User viewer) throws SQLException;
}
