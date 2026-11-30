package use_case.todo.add_task;

import entity.Task;
import use_case.todo.TaskDataAccessInterface;

import java.util.UUID;

public final class AddTaskInteractor implements AddTaskInputBoundary {
    private final TaskDataAccessInterface taskDataAccess;
    private final AddTaskOutputBoundary presenter;
    private final java.time.Clock clock;

    public AddTaskInteractor(TaskDataAccessInterface taskDataAccess, AddTaskOutputBoundary presenter) {
        this(taskDataAccess, presenter, java.time.Clock.systemUTC());
    }

    public AddTaskInteractor(TaskDataAccessInterface taskDataAccess, AddTaskOutputBoundary presenter,
                             java.time.Clock clock) {
        this.clock = clock;
        this.taskDataAccess = taskDataAccess;
        this.presenter = presenter;
    }

    @Override
    public void execute(AddTaskInputData input) {
        String title = input.getTitle();
        if (title == null || title.isBlank()) {
            presenter.prepareFailView("Enter a task title.");
            return;
        }

        Task task = new Task(UUID.randomUUID().toString(), title.strip(), false,
                clock.instant(), input.getDueAt(), null);
        try {
            taskDataAccess.save(task);
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("Could not save the task. Try again.");
            return;
        }
        presenter.prepareSuccessView(new AddTaskOutputData(task));
    }
}
