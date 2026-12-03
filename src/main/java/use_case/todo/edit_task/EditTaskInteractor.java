package use_case.todo.edit_task;

import entity.Task;
import use_case.todo.TaskDataAccessInterface;

import java.util.Optional;

public final class EditTaskInteractor implements EditTaskInputBoundary {
    private final TaskDataAccessInterface tasks;
    private final EditTaskOutputBoundary presenter;

    public EditTaskInteractor(TaskDataAccessInterface tasks, EditTaskOutputBoundary presenter) {
        this.tasks = tasks;
        this.presenter = presenter;
    }

    @Override
    public void execute(String taskId, String title) {
        if (taskId == null || taskId.isBlank()) {
            presenter.prepareFailView("Select a task to edit.");
            return;
        }
        if (title == null || title.isBlank()) {
            presenter.prepareFailView("Enter a task title.");
            return;
        }

        Optional<Task> updated;
        try {
            updated = tasks.rename(taskId, title.strip());
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("Could not edit the task. Try again.");
            return;
        }
        if (updated.isPresent()) {
            presenter.prepareEditedTask(updated.get());
        } else {
            presenter.prepareFailView("Task not found.");
        }
    }
}
