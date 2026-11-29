package use_case.todo.edit_task;

public interface EditTaskInputBoundary {
    void execute(String taskId, String title);
}
