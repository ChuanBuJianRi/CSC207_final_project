package interface_adapter.todo;

import entity.TaskDetails;
import use_case.todo.plan_task.PlanTaskInputBoundary;

import java.time.Instant;

import use_case.todo.add_task.AddTaskInputBoundary;
import use_case.todo.add_task.AddTaskInputData;
import use_case.todo.complete_task.CompleteTaskInputBoundary;
import use_case.todo.complete_task.CompleteTaskInputData;
import use_case.todo.delete_task.DeleteTaskInputBoundary;
import use_case.todo.edit_task.EditTaskInputBoundary;
import use_case.todo.list_tasks.ListTasksInputBoundary;
import use_case.todo.list_tasks.ListTasksInputData;

public final class TodoController {
    private final AddTaskInputBoundary addTask;
    private final ListTasksInputBoundary listTasks;
    private final CompleteTaskInputBoundary completeTask;
    private final EditTaskInputBoundary editTask;
    private final DeleteTaskInputBoundary deleteTask;
    private final use_case.todo.details.TaskDetailsInputBoundary details;

    private final PlanTaskInputBoundary planning;

    public TodoController(AddTaskInputBoundary addTask, ListTasksInputBoundary listTasks,
                          CompleteTaskInputBoundary completeTask, EditTaskInputBoundary editTask,
                          DeleteTaskInputBoundary deleteTask) {
        this(addTask, listTasks, completeTask, editTask, deleteTask, null);
    }

    public TodoController(AddTaskInputBoundary addTask, ListTasksInputBoundary listTasks,
                          CompleteTaskInputBoundary completeTask, EditTaskInputBoundary editTask,
                          DeleteTaskInputBoundary deleteTask, use_case.todo.details.TaskDetailsInputBoundary details) {
        this(addTask, listTasks, completeTask, editTask, deleteTask, details, null);
    }

    public TodoController(AddTaskInputBoundary addTask, ListTasksInputBoundary listTasks,
                          CompleteTaskInputBoundary completeTask, EditTaskInputBoundary editTask,
                          DeleteTaskInputBoundary deleteTask, use_case.todo.details.TaskDetailsInputBoundary details,
                          PlanTaskInputBoundary planning) {
        this.planning = planning;
        this.details = details;
        this.addTask = addTask;
        this.listTasks = listTasks;
        this.completeTask = completeTask;
        this.editTask = editTask;
        this.deleteTask = deleteTask;
    }

    public void loadTasks() {
        listTasks.execute(new ListTasksInputData());
    }

    public void addTask(String title) {
        addTask.execute(new AddTaskInputData(title));
    }

    public void addTask(String title, java.time.Instant dueAt) {
        addTask.execute(new AddTaskInputData(title, dueAt));
    }

    public boolean supportsDetails() { return details != null; }

    public void setDueAt(String taskId, java.time.Instant dueAt) {
        if (details == null) {
            throw new IllegalStateException("Task scheduling is unavailable.");
        }
        details.setDueAt(taskId, dueAt);
    }

    public void setCompleted(String taskId, boolean completed) {
        if (completed) {
            completeTask(taskId);
        } else if (details != null) {
            details.setCompleted(taskId, false);
        } else {
            throw new IllegalStateException("Reopening tasks is unavailable.");
        }
    }

    public boolean supportsPlanning() {
        return planning != null;
    }

    public void saveDetails(String taskId, TaskDetails taskDetails, Instant deadline, String title) {
        planning.saveDetails(taskId, taskDetails, deadline, title);
    }

    public void startTask(String taskId) {
        planning.start(taskId);
    }

    public void completeTask(String taskId) {
        completeTask.execute(new CompleteTaskInputData(taskId));
    }

    public void editTask(String taskId, String title) {
        editTask.execute(taskId, title);
    }

    public void deleteTask(String taskId) {
        deleteTask.execute(taskId);
    }
}
