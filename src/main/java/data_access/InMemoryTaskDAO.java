package data_access;

import entity.Task;
import entity.TaskDetails;
import use_case.todo.TaskDataAccessInterface;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stores tasks for the lifetime of this DAO instance.
 */
public final class InMemoryTaskDAO implements TaskDataAccessInterface {
    private final Map<String, Task> tasks = new LinkedHashMap<>();

    @Override
    public synchronized void save(Task task) {
        if (tasks.putIfAbsent(task.getId(), task) != null) {
            throw new IllegalStateException("A task with this ID already exists.");
        }
    }

    @Override
    public synchronized List<Task> findAll() {
        return List.copyOf(tasks.values());
    }

    @Override
    public synchronized Optional<Task> markCompleted(String taskId) {
        Task task = tasks.computeIfPresent(taskId, (id, current) -> {
            if (current.isCompleted()) {
                return current;
            }
            return new Task(id, current.getTitle(), true, current.getDetails(),
                    current.getStartedAt(), Instant.now());
        });
        return Optional.ofNullable(task);
    }

    @Override
    public synchronized Optional<Task> rename(String taskId, String title) {
        Task task = tasks.computeIfPresent(taskId,
                (id, current) -> new Task(id, title, current.isCompleted(), current.getDetails(),
                        current.getStartedAt(), current.getCompletedAt()));
        return Optional.ofNullable(task);
    }

    @Override
    public synchronized Optional<Task> markStarted(String taskId) {
        Task task = tasks.computeIfPresent(taskId, (id, current) -> {
            if (current.isCompleted() || current.getStartedAt() != null) {
                return current;
            }
            return new Task(id, current.getTitle(), false, current.getDetails(), Instant.now(), null);
        });
        return Optional.ofNullable(task);
    }

    @Override
    public synchronized Optional<Task> updateDetails(String taskId, TaskDetails details) {
        Task task = tasks.computeIfPresent(taskId, (id, current) ->
                new Task(id, current.getTitle(), current.isCompleted(), details,
                        current.getStartedAt(), current.getCompletedAt()));
        return Optional.ofNullable(task);
    }

    @Override
    public synchronized boolean delete(String taskId) {
        return tasks.remove(taskId) != null;
    }
}
