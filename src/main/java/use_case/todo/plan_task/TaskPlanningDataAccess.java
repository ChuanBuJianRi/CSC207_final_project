package use_case.todo.plan_task;

import entity.Task;
import entity.TaskDetails;

import java.time.Instant;
import java.util.Optional;

/** Storage operations needed to plan and start a task. */
public interface TaskPlanningDataAccess {
    Optional<Task> markStarted(String taskId);

    /** Saves planning and an optional edited title in one write. A null title leaves the current title in place. */
    Optional<Task> updateDetails(String taskId, TaskDetails details, Instant deadline, String title);
}
