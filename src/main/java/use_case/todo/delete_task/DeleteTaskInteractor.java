package use_case.todo.delete_task;

import use_case.todo.TaskDataAccessInterface;

public final class DeleteTaskInteractor implements DeleteTaskInputBoundary {
    private final TaskDataAccessInterface tasks;
    private final DeleteTaskOutputBoundary presenter;

    public DeleteTaskInteractor(TaskDataAccessInterface tasks, DeleteTaskOutputBoundary presenter) {
        this.tasks = tasks;
        this.presenter = presenter;
    }

    @Override
    public void execute(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            presenter.prepareFailView("Select a task to delete.");
            return;
        }

        boolean deleted;
        try {
            deleted = tasks.delete(taskId);
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("Could not delete the task. Try again.");
            return;
        }
        if (deleted) {
            presenter.prepareDeletedTask(taskId);
        } else {
            presenter.prepareFailView("Task not found.");
        }
    }
}
