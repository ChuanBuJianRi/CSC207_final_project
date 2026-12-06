package data_access;

import entity.Task;
import entity.TaskDetails;
import use_case.todo.TaskDataAccessInterface;
import use_case.todo.details.TaskDetailsDataAccess;
import use_case.todo.plan_task.TaskPlanningDataAccess;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stores tasks for the lifetime of this DAO instance.
 */
public final class InMemoryTaskDAO implements TaskDataAccessInterface, TaskDetailsDataAccess, TaskPlanningDataAccess {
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
        return setCompletion(taskId, true, java.time.Instant.now());
    }

    @Override public synchronized Optional<Task> markCompleted(String taskId, java.time.Instant at) {
        return setCompletion(taskId, true, at);
    }

    @Override public synchronized Optional<Task> setCompletion(String taskId, boolean completed, java.time.Instant at) {
        return Optional.ofNullable(
                tasks.computeIfPresent(
                        taskId, (id, current) -> current.withCompletion(completed, at)));
    }

    @Override public synchronized Optional<Task> setDueAt(String taskId, java.time.Instant at) {
        return Optional.ofNullable(tasks.computeIfPresent(taskId, (id, current) -> current.withDueAt(at)));
    }

    @Override
    public synchronized Optional<Task> markStarted(String taskId) {
        return Optional.ofNullable(
                tasks.computeIfPresent(
                        taskId, (id, task) -> task.withStartedAt(java.time.Instant.now())));
    }

    @Override
    public synchronized Optional<Task> updateDetails(
            String taskId, TaskDetails details, java.time.Instant deadline, String title) {
        return Optional.ofNullable(
                tasks.computeIfPresent(
                        taskId, (id, task) -> task.withDetails(details, deadline, title)));
    }

    @Override
    public synchronized Optional<Task> rename(String taskId, String title) {
        Task task = tasks.computeIfPresent(taskId,
                (id, current) -> current.withTitle(title));
        return Optional.ofNullable(task);
    }

    @Override
    public synchronized boolean delete(String taskId) {
        return tasks.remove(taskId) != null;
    }
}
