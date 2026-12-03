package use_case.todo.plan_task;

import entity.Task;

public interface PlanTaskOutputBoundary {
    void preparePlannedTask(Task task);

    void prepareStartedTask(Task task);

    void prepareFailView(String errorMessage);
}
