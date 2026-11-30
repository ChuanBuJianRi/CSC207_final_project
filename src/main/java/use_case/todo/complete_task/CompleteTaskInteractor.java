package use_case.todo.complete_task;

import entity.Task;
import use_case.todo.TaskDataAccessInterface;

import java.util.Optional;

public final class CompleteTaskInteractor implements CompleteTaskInputBoundary {
    private final TaskDataAccessInterface taskDataAccess;
    private final CompleteTaskOutputBoundary presenter;
    private final java.time.Clock clock;

    public CompleteTaskInteractor(TaskDataAccessInterface taskDataAccess, CompleteTaskOutputBoundary presenter) {
        this(taskDataAccess, presenter, java.time.Clock.systemUTC());
    }

    public CompleteTaskInteractor(TaskDataAccessInterface taskDataAccess, CompleteTaskOutputBoundary presenter,
                                  java.time.Clock clock) {
        this.clock = clock;
        this.taskDataAccess = taskDataAccess;
        this.presenter = presenter;
    }

    @Override
    public void execute(CompleteTaskInputData input) {
        String taskId = input.getTaskId();
        if (taskId == null || taskId.isBlank()) {
            presenter.prepareFailView("Select a task to complete.");
            return;
        }

        Optional<Task> task;
        try {
            task = taskDataAccess.markCompleted(taskId, clock.instant());
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("Could not complete the task. Try again.");
            return;
        }

        if (task.isPresent()) {
            presenter.prepareSuccessView(new CompleteTaskOutputData(task.get()));
        } else {
            presenter.prepareFailView("Task not found.");
        }
    }
}
