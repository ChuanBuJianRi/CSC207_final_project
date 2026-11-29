package data_access;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import use_case.todo.TaskDataAccessInterface;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stores Todo tasks in the shared local SQLite database.
 */
public final class SqliteTaskDAO implements TaskDataAccessInterface {
    private static final String COLUMNS = "id, title, completed, planned_start, planned_end, deadline,"
            + " estimate_minutes, priority, tags, notes, started_at, completed_at";

    private final SqliteDatabase database;

    public SqliteTaskDAO(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public void save(Task task) {
        String sql = "INSERT INTO task (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, task.getId());
            statement.setString(2, task.getTitle());
            statement.setBoolean(3, task.isCompleted());
            bindDetails(statement, 4, task.getDetails());
            statement.setString(11, textOrNull(task.getStartedAt()));
            statement.setString(12, textOrNull(task.getCompletedAt()));
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save the task.", exception);
        }
    }

    @Override
    public List<Task> findAll() {
        String sql = "SELECT " + COLUMNS + " FROM task ORDER BY creation_order";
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
        String sql = "UPDATE task SET completed_at = CASE WHEN completed = 0 THEN ? ELSE completed_at END,"
                + " completed = 1 WHERE id = ?";
        return updateTask(sql, statement -> {
            statement.setString(1, Instant.now().toString());
            statement.setString(2, taskId);
        });
    }

    @Override
    public Optional<Task> markStarted(String taskId) {
        String sql = "UPDATE task SET started_at = CASE WHEN completed = 0"
                + " THEN COALESCE(started_at, ?) ELSE started_at END WHERE id = ?";
        return updateTask(sql, statement -> {
            statement.setString(1, Instant.now().toString());
            statement.setString(2, taskId);
        });
    }

    @Override
    public Optional<Task> updateDetails(String taskId, TaskDetails details) {
        String sql = "UPDATE task SET planned_start = ?, planned_end = ?, deadline = ?,"
                + " estimate_minutes = ?, priority = ?, tags = ?, notes = ? WHERE id = ?";
        return updateTask(sql, statement -> {
            bindDetails(statement, 1, details);
            statement.setString(8, taskId);
        });
    }

    @Override
    public Optional<Task> rename(String taskId, String title) {
        return updateTask("UPDATE task SET title = ? WHERE id = ?", statement -> {
            statement.setString(1, title);
            statement.setString(2, taskId);
        });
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

    private Optional<Task> updateTask(String sql, StatementParameters parameters) {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql + " RETURNING " + COLUMNS)) {
            parameters.bind(statement);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(readTask(rows)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not update the task.", exception);
        }
    }

    private void bindDetails(PreparedStatement statement, int first, TaskDetails details) throws SQLException {
        statement.setString(first, textOrNull(details.getPlannedStart()));
        statement.setString(first + 1, textOrNull(details.getPlannedEnd()));
        statement.setString(first + 2, textOrNull(details.getDeadline()));
        statement.setObject(first + 3, details.getEstimateMinutes());
        statement.setString(first + 4, details.getPriority().name());
        statement.setString(first + 5, details.getTags());
        statement.setString(first + 6, details.getNotes());
    }

    private Task readTask(ResultSet row) throws SQLException {
        int minutes = row.getInt("estimate_minutes");
        Integer estimate = row.wasNull() ? null : minutes;
        TaskDetails details = new TaskDetails(TaskDate.parse(row.getString("planned_start")),
                TaskDate.parse(row.getString("planned_end")), TaskDate.parse(row.getString("deadline")),
                estimate, TaskDetails.Priority.valueOf(row.getString("priority")),
                row.getString("tags"), row.getString("notes"));
        String started = row.getString("started_at");
        String completed = row.getString("completed_at");
        return new Task(row.getString("id"), row.getString("title"), row.getBoolean("completed"), details,
                started == null ? null : Instant.parse(started), completed == null ? null : Instant.parse(completed));
    }

    private String textOrNull(Object value) {
        return value == null ? null : value.toString();
    }

    @FunctionalInterface
    private interface StatementParameters {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
