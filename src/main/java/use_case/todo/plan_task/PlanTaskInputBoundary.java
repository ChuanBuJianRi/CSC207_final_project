package use_case.todo.plan_task;

import entity.TaskDetails;

import java.time.Instant;

public interface PlanTaskInputBoundary {
    void saveDetails(String taskId, TaskDetails details, Instant deadline, String title);

    void start(String taskId);
}
