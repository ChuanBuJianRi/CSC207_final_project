package use_case.todo.delete_task;

public interface DeleteTaskOutputBoundary {
    void prepareDeletedTask(String taskId);

    void prepareFailView(String errorMessage);
}
