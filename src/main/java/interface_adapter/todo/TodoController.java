package interface_adapter.todo;

import entity.TaskDetails;
import use_case.todo.add_task.AddTaskInputBoundary;
import use_case.todo.add_task.AddTaskInputData;
import use_case.todo.complete_task.CompleteTaskInputBoundary;
import use_case.todo.complete_task.CompleteTaskInputData;
import use_case.todo.delete_task.DeleteTaskInputBoundary;
import use_case.todo.edit_task.EditTaskInputBoundary;
import use_case.todo.list_tasks.ListTasksInputBoundary;
import use_case.todo.list_tasks.ListTasksInputData;
import use_case.todo.plan_task.PlanTaskInputBoundary;

public final class TodoController {
    private final AddTaskInputBoundary addTask;
    private final ListTasksInputBoundary listTasks;
    private final CompleteTaskInputBoundary completeTask;
    private final EditTaskInputBoundary editTask;
    private final DeleteTaskInputBoundary deleteTask;
    private final PlanTaskInputBoundary planTask;

    public TodoController(AddTaskInputBoundary addTask, ListTasksInputBoundary listTasks,
                          CompleteTaskInputBoundary completeTask, EditTaskInputBoundary editTask,
                          DeleteTaskInputBoundary deleteTask, PlanTaskInputBoundary planTask) {
        this.addTask = addTask;
        this.listTasks = listTasks;
        this.completeTask = completeTask;
        this.editTask = editTask;
        this.deleteTask = deleteTask;
        this.planTask = planTask;
    }

    public void loadTasks() {
        listTasks.execute(new ListTasksInputData());
    }

    public void addTask(String title) {
        addTask.execute(new AddTaskInputData(title));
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

    public void saveDetails(String taskId, TaskDetails details) {
        planTask.saveDetails(taskId, details);
    }

    public void startTask(String taskId) {
        planTask.start(taskId);
    }
}
