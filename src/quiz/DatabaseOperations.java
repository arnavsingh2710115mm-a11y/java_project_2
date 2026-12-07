package quiz;

import java.sql.SQLException;

/**
 * Generic CRUD contract extending {@link Repository} with create, update, and delete operations.
 *
 * @param <T> model type managed by the DAO
 */
public interface DatabaseOperations<T> extends Repository<T> {

    /**
     * Persists a new or existing record on behalf of the acting user.
     *
     * @param actor authenticated user performing the save
     * @param record record to persist
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if the target record no longer exists
     */
    void save(User actor, T record) throws SQLException, QuizNotFoundException;

    /**
     * Updates an already saved record on behalf of the acting user.
     *
     * @param actor authenticated user performing the update
     * @param record modified record with a valid ID
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if the target record no longer exists
     */
    void update(User actor, T record) throws SQLException, QuizNotFoundException;

    /**
     * Deletes a record by ID on behalf of the acting user.
     *
     * @param actor authenticated user performing the deletion
     * @param id database ID of the record to remove
     * @throws SQLException if a database error occurs
     * @throws QuizNotFoundException if the target record no longer exists
     */
    void delete(User actor, int id) throws SQLException, QuizNotFoundException;
}
