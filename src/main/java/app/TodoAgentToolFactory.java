package app;

import entity.Task;
import interface_adapter.todo.TodoAgentTools;
import java.util.List;
import java.util.function.Predicate;
import use_case.agent.AgentToolExecutor;
import use_case.todo.TaskDataAccessInterface;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;

/** Composition root for the Agent's Todo tools; each invocation gets its own result capture. */
public final class TodoAgentToolFactory {
    private TodoAgentToolFactory() { }

    public static List<AgentToolExecutor> create(TaskDataAccessInterface tasks,
                                               Runnable onTasksChanged, Predicate<Task> confirmDeletion) {
        return TodoAgentTools.create(output -> new AddTaskInteractor(tasks, output),
                output -> new ListTasksInteractor(tasks, output),
                output -> new CompleteTaskInteractor(tasks, output),
                output -> new EditTaskInteractor(tasks, output),
                output -> new DeleteTaskInteractor(tasks, output), onTasksChanged, confirmDeletion);
    }
}
