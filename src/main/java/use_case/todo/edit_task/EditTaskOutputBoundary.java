package use_case.todo.edit_task;

import entity.Task;

public interface EditTaskOutputBoundary {
    void prepareEditedTask(Task task);

    void prepareFailView(String errorMessage);
}
