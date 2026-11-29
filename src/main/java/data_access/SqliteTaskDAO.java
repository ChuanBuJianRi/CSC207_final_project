package data_access;

import entity.Task;
import use_case.todo.TaskDataAccessInterface;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stores Todo tasks in the shared local SQLite database.
 */
public final class SqliteTaskDAO implements TaskDataAccessInterface {
    private final SqliteDatabase database;

    public SqliteTaskDAO(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public void save(Task task) {
        String sql = "INSERT INTO task (id, title, completed) VALUES (?, ?, ?)";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, task.getId());
            statement.setString(2, task.getTitle());
            statement.setBoolean(3, task.isCompleted());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save the task.", exception);
        }
    }

    @Override
    public List<Task> findAll() {
        String sql = "SELECT id, title, completed FROM task ORDER BY creation_order";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Task> tasks = new ArrayList<>();
            while (rows.next()) {
                tasks.add(readTask(rows));
            }
            return List.copyOf(tasks);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not load tasks.", exception);
        }
    }

    @Override
    public Optional<Task> markCompleted(String taskId) {
        return updateTask("UPDATE task SET completed = 1 WHERE id = ? RETURNING id, title, completed", taskId);
    }

    @Override
    public Optional<Task> rename(String taskId, String title) {
        return updateTask("UPDATE task SET title = ? WHERE id = ? RETURNING id, title, completed", title, taskId);
    }

    @Override
    public boolean delete(String taskId) {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM task WHERE id = ?")) {
            statement.setString(1, taskId);
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not delete the task.", exception);
        }
    }

    private Optional<Task> updateTask(String sql, String... parameters) {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setString(index + 1, parameters[index]);
            }
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(readTask(rows)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not update the task.", exception);
        }
    }

    private Task readTask(ResultSet row) throws SQLException {
        return new Task(row.getString("id"), row.getString("title"), row.getBoolean("completed"));
    }
}
