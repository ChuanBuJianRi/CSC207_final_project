package interface_adapter.todo;

import entity.Task;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolDefinition;
import use_case.agent.AgentToolExecutor;
import use_case.agent.AgentToolResult;
import use_case.todo.TaskDataAccessInterface;
import use_case.todo.add_task.AddTaskInputData;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.add_task.AddTaskOutputBoundary;
import use_case.todo.add_task.AddTaskOutputData;
import use_case.todo.complete_task.CompleteTaskInputData;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.complete_task.CompleteTaskOutputBoundary;
import use_case.todo.complete_task.CompleteTaskOutputData;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskOutputBoundary;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.edit_task.EditTaskOutputBoundary;
import use_case.todo.list_tasks.ListTasksInputData;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.todo.list_tasks.ListTasksOutputBoundary;
import use_case.todo.list_tasks.ListTasksOutputData;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Exposes the Todo use cases through the agent tool dispatcher.
 */
public final class TodoAgentTools {
    private TodoAgentTools() {
    }

    public static List<AgentToolExecutor> create(TaskDataAccessInterface tasks, Runnable onTasksChanged,
                                                 Predicate<Task> confirmDeletion) {
        return List.of(
                tool(new AgentToolDefinition("add_task", "Add a new pending task. Returns its ID and status.",
                                parameters("title", "The task title.")),
                        (arguments, output) -> {
                            String title = requiredString(arguments, "title");
                            new AddTaskInteractor(tasks, output).execute(new AddTaskInputData(title, deadline(arguments)));
                        }, onTasksChanged),
                tool(new AgentToolDefinition("list_tasks",
                                "List tasks in creation order, with IDs, titles and completion status.",
                                new JSONObject().put("type", "object")
                                        .put("properties", new JSONObject()).toString()),
                        (arguments, output) ->
                                new ListTasksInteractor(tasks, output).execute(new ListTasksInputData()), () -> { }),
                tool(new AgentToolDefinition("complete_task",
                                "Mark one task complete by its exact ID. Use list_tasks to look up the ID. "
                                        + "If the title matches multiple tasks, ask the user which one to complete.",
                                parameters("taskId", "The exact task ID returned by list_tasks or add_task.")),
                        (arguments, output) -> {
                            String taskId = requiredString(arguments, "taskId");
                            new CompleteTaskInteractor(tasks, output).execute(new CompleteTaskInputData(taskId));
                        }, onTasksChanged),
                tool(new AgentToolDefinition("edit_task",
                                "Rename one task by its exact ID. Ask the user to choose if multiple tasks match.",
                                parameters("taskId", "The exact task ID.", "title", "The new task title.")),
                        (arguments, output) -> new EditTaskInteractor(tasks, output).execute(
                                requiredString(arguments, "taskId"), requiredString(arguments, "title")),
                        onTasksChanged),
                tool(new AgentToolDefinition("delete_task",
                                "Permanently delete one task by its exact ID. Use only when the user asks to delete it. "
                                        + "Ask which one if multiple tasks match. The app will request confirmation.",
                                parameters("taskId", "The exact task ID returned by list_tasks or add_task.")),
                        (arguments, output) -> deleteTask(tasks, requiredString(arguments, "taskId"),
                                confirmDeletion, output), onTasksChanged));
    }

    private static void deleteTask(TaskDataAccessInterface tasks, String taskId, Predicate<Task> confirmDeletion,
                                   ResultCapture output) {
        ResultCapture lookup = new ResultCapture();
        new ListTasksInteractor(tasks, lookup).execute(new ListTasksInputData());
        if (lookup.listedTasks == null) {
            output.prepareFailView(lookup.error);
            return;
        }
        Optional<Task> task = lookup.listedTasks.stream().filter(item -> item.getId().equals(taskId)).findFirst();
        if (task.isEmpty()) {
            output.prepareFailView("Task not found.");
            return;
        }
        if (!confirmDeletion.test(task.get())) {
            output.prepareFailView("Task deletion was cancelled.");
            return;
        }
        new DeleteTaskInteractor(tasks, output).execute(taskId);
    }

    private static AgentToolExecutor tool(AgentToolDefinition definition,
                                          BiConsumer<JSONObject, ResultCapture> invoke,
                                          Runnable afterSuccess) {
        return new AgentToolExecutor() {
            @Override
            public AgentToolDefinition definition() {
                return definition;
            }

            @Override
            public AgentToolResult execute(AgentToolCall call) {
                ResultCapture capture = new ResultCapture();
                try {
                    invoke.accept(parseArguments(call.getArgumentsJson()), capture);
                } catch (IllegalArgumentException exception) {
                    return AgentToolResult.failure(call.getId(), call.getName(), exception.getMessage());
                }
                if (capture.result == null) {
                    return AgentToolResult.failure(call.getId(), call.getName(), capture.error);
                }
                afterSuccess.run();
                return AgentToolResult.success(call.getId(), call.getName(), capture.result.toString());
            }
        };
    }

    private static JSONObject parseArguments(String json) {
        try {
            return json == null || json.isBlank() ? new JSONObject() : new JSONObject(json);
        } catch (JSONException exception) {
            throw new IllegalArgumentException("The tool arguments are not valid JSON.", exception);
        }
    }

    private static String requiredString(JSONObject arguments, String field) {
        Object value = arguments.opt(field);
        if (!(value instanceof String) || ((String) value).isBlank()) {
            throw new IllegalArgumentException("Field " + field + " must be a nonblank string.");
        }
        return ((String) value).strip();
    }

    private static String parameters(String... fields) {
        JSONObject properties = new JSONObject();
        JSONArray required = new JSONArray();
        for (int index = 0; index < fields.length; index += 2) {
            properties.put(fields[index],
                    new JSONObject().put("type", "string").put("description", fields[index + 1]));
            required.put(fields[index]);
        }
        return new JSONObject().put("type", "object").put("properties", properties)
                .put("required", required).toString();
    }

    private static java.time.Instant deadline(JSONObject arguments) {
        if (!arguments.has("dueAt") || arguments.isNull("dueAt")) return null;
        Object raw = arguments.get("dueAt");
        if (!(raw instanceof String)) throw new IllegalArgumentException("dueAt must be a local date and time.");
        if (((String) raw).isBlank()) return null;
        try {
            java.time.LocalDateTime local = java.time.LocalDateTime.parse((String) raw);
            java.time.ZoneId zone = java.time.ZoneId.systemDefault();
            java.util.List<java.time.ZoneOffset> offsets = zone.getRules().getValidOffsets(local);
            if (offsets.size() != 1) throw new IllegalArgumentException("Choose an unambiguous deadline outside a daylight-saving transition.");
            return local.toInstant(offsets.get(0));
        } catch (java.time.format.DateTimeParseException error) {
            throw new IllegalArgumentException("dueAt must use yyyy-MM-ddTHH:mm.");
        }
    }

    private static JSONObject taskJson(Task task) {
        return new JSONObject().put("id", task.getId()).put("title", task.getTitle())
                .put("completed", task.isCompleted())
                .put("createdAt", task.getCreatedAt() == null ? JSONObject.NULL : task.getCreatedAt().toString())
                .put("dueAt", task.getDueAt() == null ? JSONObject.NULL : task.getDueAt().toString())
                .put("completedAt", task.getCompletedAt() == null ? JSONObject.NULL : task.getCompletedAt().toString());
    }

    private static final class ResultCapture implements AddTaskOutputBoundary,
            ListTasksOutputBoundary, CompleteTaskOutputBoundary, EditTaskOutputBoundary, DeleteTaskOutputBoundary {
        private JSONObject result;
        private List<Task> listedTasks;
        private String error = "The Todo operation did not return a result.";

        @Override
        public void prepareSuccessView(AddTaskOutputData output) {
            result = taskJson(output.getTask());
        }

        @Override
        public void prepareSuccessView(ListTasksOutputData output) {
            listedTasks = output.getTasks();
            JSONArray tasks = new JSONArray();
            listedTasks.forEach(task -> tasks.put(taskJson(task)));
            result = new JSONObject().put("tasks", tasks);
        }

        @Override
        public void prepareSuccessView(CompleteTaskOutputData output) {
            result = taskJson(output.getTask());
        }

        @Override
        public void prepareEditedTask(Task task) {
            result = taskJson(task);
        }

        @Override
        public void prepareDeletedTask(String taskId) {
            result = new JSONObject().put("id", taskId).put("deleted", true);
        }

        @Override
        public void prepareFailView(String errorMessage) {
            error = errorMessage;
        }
    }
}
