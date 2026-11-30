package use_case.todo.plan_task;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.Optional;

public final class PlanTaskInteractor implements PlanTaskInputBoundary {
    private final TaskPlanningDataAccess tasks;
    private final PlanTaskOutputBoundary presenter;

    public PlanTaskInteractor(TaskPlanningDataAccess tasks, PlanTaskOutputBoundary presenter) {
        this.tasks = tasks;
        this.presenter = presenter;
    }

    @Override
    public void saveDetails(String taskId, TaskDetails details, Instant deadline, String title) {
        if (taskId == null || taskId.isBlank()) {
            presenter.prepareFailView("Select a task to plan.");
            return;
        }
        if (title != null && title.isBlank()) {
            presenter.prepareFailView("Enter a task title.");
            return;
        }
        Integer estimate = details.getEstimateMinutes();
        if (estimate != null && estimate < 1) {
            presenter.prepareFailView("Estimated minutes must be greater than zero.");
            return;
        }

        Optional<Task> updated;
        try {
            TaskDetails planned = details.withEstimatedEnd();
            if (endsBeforeStart(planned.getPlannedStart(), planned.getPlannedEnd())) {
                presenter.prepareFailView("Planned finish must not precede the planned start.");
                return;
            }
            updated = tasks.updateDetails(taskId, planned, deadline, title == null ? null : title.strip());
        } catch (DateTimeException exception) {
            presenter.prepareFailView("The planned time is out of range.");
            return;
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("Could not save task details. Try again.");
            return;
        }
        if (updated.isPresent()) {
            presenter.preparePlannedTask(updated.get());
        } else {
            presenter.prepareFailView("Task not found.");
        }
    }

    @Override
    public void start(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            presenter.prepareFailView("Select a task to start.");
            return;
        }
        Optional<Task> updated;
        try {
            updated = tasks.markStarted(taskId);
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("Could not start the task. Try again.");
            return;
        }
        if (updated.isEmpty()) {
            presenter.prepareFailView("Task not found.");
        } else if (updated.get().isCompleted()) {
            presenter.prepareFailView("This task is already completed.");
        } else {
            presenter.prepareStartedTask(updated.get());
        }
    }

    private boolean endsBeforeStart(TaskDate start, TaskDate end) {
        if (start == null || end == null) {
            return false;
        }
        return end.hasTime() ? end.asEnd().isBefore(start.asStart()) : !end.asEnd().isAfter(start.asStart());
    }
}
