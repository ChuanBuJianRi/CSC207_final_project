package use_case.todo.plan_task;

import entity.Task;
import entity.TaskDetails;

import java.time.Instant;
import java.util.Optional;

/** Storage operations needed to plan and start a task. */
public interface TaskPlanningDataAccess {
    Optional<Task> markStarted(String taskId);

    Optional<Task> updateDetails(String taskId, TaskDetails details, Instant deadline);
}
