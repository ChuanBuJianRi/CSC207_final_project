package use_case.todo.delete_task;

public interface DeleteTaskInputBoundary {
    void execute(String taskId);
}
