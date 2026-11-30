package use_case.todo.details;

import entity.Task;
import java.time.Instant;
import java.util.Optional;

/** Atomic mutations that preserve unrelated task fields and creation order. */
public interface TaskDetailsDataAccess {
    Optional<Task> setDueAt(String id, Instant dueAt);
    Optional<Task> setCompletion(String id, boolean completed, Instant completedAt);
}
