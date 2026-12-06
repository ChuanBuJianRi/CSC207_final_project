package use_case.todo.details;

import entity.Task;
import use_case.todo.edit_task.EditTaskOutputBoundary;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Supplier;

public final class TaskDetailsInteractor implements TaskDetailsInputBoundary {
    private final TaskDetailsDataAccess tasks;
    private final EditTaskOutputBoundary output;
    private final Clock clock;

    public TaskDetailsInteractor(TaskDetailsDataAccess tasks, EditTaskOutputBoundary output) {
        this(tasks, output, Clock.systemUTC());
    }

    public TaskDetailsInteractor(TaskDetailsDataAccess tasks, EditTaskOutputBoundary output, Clock clock) {
        this.tasks = tasks;
        this.output = output;
        this.clock = clock;
    }

    @Override public void setDueAt(String id, Instant dueAt) {
        update(id, () -> tasks.setDueAt(id, dueAt));
    }

    @Override public void setCompleted(String id, boolean completed) {
        update(id, () -> tasks.setCompletion(id, completed, clock.instant()));
    }

    private void update(String id, Supplier<Optional<Task>> mutation) {
        if (id == null || id.isBlank()) {
            output.prepareFailView("Select a task first.");
            return;
        }
        try {
            Optional<Task> task = mutation.get();
            if (task.isPresent()) {
                output.prepareEditedTask(task.get());
            } else {
                output.prepareFailView("Task not found.");
            }
        } catch (IllegalStateException exception) {
            output.prepareFailView(
                    "Could not update the task. Your previous values were kept. Try again.");
        }
    }
}
