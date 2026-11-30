package use_case.todo.plan_task;

import entity.TaskDetails;

import java.time.Instant;

public interface PlanTaskInputBoundary {
    void saveDetails(String taskId, TaskDetails details, Instant deadline);

    void start(String taskId);
}
