package use_case.todo.plan_task;

import entity.TaskDetails;

public interface PlanTaskInputBoundary {
    void saveDetails(String taskId, TaskDetails details);

    void start(String taskId);
}
