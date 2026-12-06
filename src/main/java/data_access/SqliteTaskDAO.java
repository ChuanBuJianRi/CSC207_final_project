package data_access;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import use_case.todo.details.TaskDetailsDataAccess;
import use_case.todo.plan_task.TaskPlanningDataAccess;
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
public final class SqliteTaskDAO implements TaskDataAccessInterface, TaskDetailsDataAccess, TaskPlanningDataAccess {
    private static final String COLUMNS =
            "id, title, completed, created_at, due_at, completed_at, started_at,"
                    + " planned_start, planned_end, estimate_minutes, priority, tags, notes";
    private final SqliteDatabase database;

    public SqliteTaskDAO(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public void save(Task task) {
        String sql =
                "INSERT INTO task (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, task.getId());
            statement.setString(2, task.getTitle());
            statement.setBoolean(3, task.isCompleted());
            statement.setString(4, timestamp(task.getCreatedAt()));
            statement.setString(5, timestamp(task.getDueAt()));
            statement.setString(6, timestamp(task.getCompletedAt()));
            statement.setString(7, timestamp(task.getStartedAt()));
            TaskDetails details = task.getDetails();
            statement.setString(8, text(details.getPlannedStart()));
            statement.setString(9, text(details.getPlannedEnd()));
            statement.setObject(10, details.getEstimateMinutes());
            statement.setString(11, details.getPriority().name());
            statement.setString(12, details.getTags());
            statement.setString(13, details.getNotes());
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
        return setCompletion(taskId, true, java.time.Instant.now());
    }

    @Override public Optional<Task> markCompleted(String taskId, java.time.Instant at) {
        return setCompletion(taskId, true, at);
    }

    @Override public Optional<Task> setCompletion(String taskId, boolean completed, java.time.Instant at) {
        return updateTask(
                "UPDATE task SET completed_at = CASE WHEN ? = '0' THEN NULL WHEN completed = 1 THEN"
                    + " completed_at ELSE ? END, completed = ? WHERE id = ? RETURNING "
                        + COLUMNS,
                completed ? "1" : "0",
                timestamp(at),
                completed ? "1" : "0",
                taskId);
    }

    @Override public Optional<Task> setDueAt(String taskId, java.time.Instant at) {
        return updateTask(
                "UPDATE task SET due_at = ? WHERE id = ? RETURNING " + COLUMNS,
                timestamp(at),
                taskId);
    }

    @Override
    public Optional<Task> markStarted(String taskId) {
        return updateTask(
                "UPDATE task SET started_at = CASE WHEN completed = 0 "
                        + "THEN COALESCE(started_at, ?) ELSE started_at END WHERE id = ? RETURNING "
                        + COLUMNS,
                timestamp(Instant.now()),
                taskId);
    }

    @Override
    public Optional<Task> updateDetails(String taskId, TaskDetails details, Instant deadline, String title) {
        return updateTask(
                "UPDATE task SET planned_start = ?, planned_end = ?, estimate_minutes = ?, priority"
                    + " = ?, tags = ?, notes = ?, due_at = ?, title = COALESCE(?, title) WHERE id ="
                    + " ? RETURNING "
                        + COLUMNS,
                text(details.getPlannedStart()),
                text(details.getPlannedEnd()),
                details.getEstimateMinutes(),
                details.getPriority().name(),
                details.getTags(),
                details.getNotes(),
                timestamp(deadline),
                title,
                taskId);
    }

    @Override
    public Optional<Task> rename(String taskId, String title) {
        return updateTask(
                "UPDATE task SET title = ? WHERE id = ? RETURNING " + COLUMNS, title, taskId);
    }

    @Override
    public boolean delete(String taskId) {
        try (Connection connection = database.connect();
                PreparedStatement statement =
                        connection.prepareStatement("DELETE FROM task WHERE id = ?")) {
            statement.setString(1, taskId);
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not delete the task.", exception);
        }
    }

    private Optional<Task> updateTask(String sql, Object... parameters) {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? Optional.of(readTask(rows)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not update the task.", exception);
        }
    }

    private Task readTask(ResultSet row) throws SQLException {
        int minutes = row.getInt("estimate_minutes");
        Integer estimate = row.wasNull() ? null : minutes;
        TaskDetails details =
                new TaskDetails(
                        TaskDate.parse(row.getString("planned_start")),
                        TaskDate.parse(row.getString("planned_end")),
                        estimate,
                        TaskDetails.Priority.valueOf(row.getString("priority")),
                        row.getString("tags"),
                        row.getString("notes"));
        return new Task(
                row.getString("id"),
                row.getString("title"),
                row.getBoolean("completed"),
                instant(row.getString("created_at")),
                instant(row.getString("due_at")),
                instant(row.getString("completed_at")),
                instant(row.getString("started_at")),
                details);
    }

    private static String text(TaskDate value) {
        return value == null ? null : value.toString();
    }

    private static String timestamp(java.time.Instant value) { return value == null ? null : value.toString(); }

    private static java.time.Instant instant(String value) {
        return value == null ? null : java.time.Instant.parse(value);
    }
}
