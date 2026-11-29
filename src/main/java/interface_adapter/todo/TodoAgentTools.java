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
import use_case.todo.list_tasks.ListTasksInputData;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.todo.list_tasks.ListTasksOutputBoundary;
import use_case.todo.list_tasks.ListTasksOutputData;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Exposes the Todo use cases through the agent tool dispatcher.
 */
public final class TodoAgentTools {
    private TodoAgentTools() {
    }

    public static List<AgentToolExecutor> create(TaskDataAccessInterface tasks, Runnable onTasksChanged) {
        return List.of(
                tool(new AgentToolDefinition("add_task", "Add a new pending task. Returns its ID and status.",
                                stringParameter("title", "The task title.")),
                        (arguments, output) -> {
                            String title = requiredString(arguments, "title");
                            new AddTaskInteractor(tasks, output).execute(new AddTaskInputData(title));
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
                                stringParameter("taskId", "The exact task ID returned by list_tasks or add_task.")),
                        (arguments, output) -> {
                            String taskId = requiredString(arguments, "taskId");
                            new CompleteTaskInteractor(tasks, output).execute(new CompleteTaskInputData(taskId));
                        }, onTasksChanged));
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

    private static String stringParameter(String name, String description) {
        JSONObject property = new JSONObject().put("type", "string").put("description", description);
        return new JSONObject().put("type", "object")
                .put("properties", new JSONObject().put(name, property))
                .put("required", new JSONArray().put(name))
                .toString();
    }

    private static JSONObject taskJson(Task task) {
        return new JSONObject().put("id", task.getId()).put("title", task.getTitle())
                .put("completed", task.isCompleted());
    }

    private static final class ResultCapture implements AddTaskOutputBoundary,
            ListTasksOutputBoundary, CompleteTaskOutputBoundary {
        private JSONObject result;
        private String error = "The Todo operation did not return a result.";

        @Override
        public void prepareSuccessView(AddTaskOutputData output) {
            result = taskJson(output.getTask());
        }

        @Override
        public void prepareSuccessView(ListTasksOutputData output) {
            JSONArray tasks = new JSONArray();
            output.getTasks().forEach(task -> tasks.put(taskJson(task)));
            result = new JSONObject().put("tasks", tasks);
        }

        @Override
        public void prepareSuccessView(CompleteTaskOutputData output) {
            result = taskJson(output.getTask());
        }

        @Override
        public void prepareFailView(String errorMessage) {
            error = errorMessage;
        }
    }
}
