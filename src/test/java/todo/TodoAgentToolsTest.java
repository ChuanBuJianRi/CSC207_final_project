package todo;

import data_access.SqliteDatabase;
import data_access.SqliteTaskDAO;
import entity.Task;
import interface_adapter.agent.AgentToolDispatcher;
import app.TodoAgentToolFactory;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolDefinition;
import use_case.agent.AgentToolResult;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.details.TaskDetailsInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.todo.plan_task.PlanTaskInteractor;
import view.TodoPanel;

import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TodoAgentToolsTest {
    @TempDir
    Path tempDir;

    private SqliteTaskDAO store;
    private AgentToolDispatcher dispatcher;
    private final AtomicInteger refreshes = new AtomicInteger();

    @BeforeEach
    void setUp() {
        SqliteDatabase database = new SqliteDatabase(tempDir.resolve("notes.db"));
        database.initializeSchema();
        store = new SqliteTaskDAO(database);
        dispatcher =
                new AgentToolDispatcher(
                        TodoAgentToolFactory.create(
                                store, refreshes::incrementAndGet, task -> true));
    }

    @Test
    void declaresTheTodoToolsAndTheirRequiredFields() {
        List<AgentToolDefinition> definitions = dispatcher.getDefinitions();
        assertEquals(
                List.of("add_task", "list_tasks", "complete_task", "edit_task", "delete_task"),
                definitions.stream()
                        .map(AgentToolDefinition::getName)
                        .collect(Collectors.toList()));
        assertEquals(
                "title",
                new JSONObject(definitions.get(0).getParametersJson())
                        .getJSONArray("required")
                        .get(0));
        assertEquals(
                "taskId",
                new JSONObject(definitions.get(2).getParametersJson())
                        .getJSONArray("required")
                        .get(0));
    }

    @Test
    void addsListsAndCompletesTheSelectedIdAndPersistsResults() {
        String first = addTask(dispatcher);
        String second = addTask(dispatcher);
        assertNotEquals(first, second);

        JSONArray listed = payload(call(dispatcher, "list_tasks", "{}")).getJSONArray("tasks");
        assertEquals(first, listed.getJSONObject(0).getString("id"));
        assertEquals(second, listed.getJSONObject(1).getString("id"));
        assertEquals(2, refreshes.get());

        JSONObject completed =
                payload(
                        call(
                                dispatcher,
                                "complete_task",
                                new JSONObject().put("taskId", second).toString()));
        assertEquals(second, completed.getString("id"));
        assertTrue(completed.getBoolean("completed"));
        assertEquals(3, refreshes.get());

        List<Task> reopened =
                new SqliteTaskDAO(new SqliteDatabase(tempDir.resolve("notes.db"))).findAll();
        assertEquals(2, reopened.size());
        assertFalse(reopened.get(0).isCompleted());
        assertTrue(reopened.get(1).isCompleted());
    }

    @Test
    void validatesArgumentsAndReturnsErrorsWithoutRefreshingOrWriting() {
        assertFalse(call(dispatcher, "list_tasks", "[1]").isSuccess());
        assertFalse(call(dispatcher, "add_task", "{\"title\": \"   \"}").isSuccess());
        assertFalse(call(dispatcher, "add_task", "{\"title\": 12}").isSuccess());
        assertFalse(
                call(dispatcher, "complete_task", "{\"title\": \"Review CSC207\"}").isSuccess());
        assertFalse(call(dispatcher, "complete_task", "{\"taskId\": \"unknown\"}").isSuccess());

        assertEquals(0, refreshes.get());
        assertTrue(store.findAll().isEmpty());
        assertTrue(payload(call(dispatcher, "list_tasks", "{}")).getJSONArray("tasks").isEmpty());
    }

    @Test
    void acceptsDateOnlyDeadlinesAndRejectsInvalidDatesBeforeSaving() {
        LocalDate day = LocalDate.of(2026, 12, 1);
        JSONObject arguments =
                new JSONObject().put("title", "Review notes").put("dueAt", "2026-02-30");
        AgentToolResult invalid = call(dispatcher, "add_task", arguments.toString());
        assertFalse(invalid.isSuccess());
        assertTrue(store.findAll().isEmpty());
        assertEquals(0, refreshes.get());

        arguments.put("dueAt", day.toString());
        AgentToolResult success = call(dispatcher, "add_task", arguments.toString());
        assertTrue(success.isSuccess());
        assertEquals(day.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant(), store.findAll().get(0).getDueAt());
    }

    @Test
    void editsAndDeletesByIdAndHonorsACancelledConfirmation() {
        String taskId = addTask(dispatcher);
        String otherId = addTask(dispatcher);
        JSONObject id = new JSONObject().put("taskId", taskId);
        payload(call(dispatcher, "complete_task", id.toString()));

        JSONObject updated =
                payload(
                        call(
                                dispatcher,
                                "edit_task",
                                id.put("title", "  Final review  ").toString()));
        assertEquals(taskId, updated.getString("id"));
        assertEquals("Final review", updated.getString("title"));
        assertTrue(updated.getBoolean("completed"));

        SqliteTaskDAO reopenedStore =
                new SqliteTaskDAO(new SqliteDatabase(tempDir.resolve("notes.db")));
        assertEquals("Final review", reopenedStore.findAll().get(0).getTitle());
        assertFalse(call(dispatcher, "edit_task", id.put("title", "  ").toString()).isSuccess());
        assertEquals("Final review", reopenedStore.findAll().get(0).getTitle());

        AgentToolDispatcher denied = new AgentToolDispatcher(TodoAgentToolFactory.create(store,
                refreshes::incrementAndGet, task -> {
                    assertEquals(taskId, task.getId());
                    assertEquals("Final review", task.getTitle());
                    return false;
                }));
        int beforeDelete = refreshes.get();
        assertFalse(call(denied, "delete_task", id.toString()).isSuccess());
        assertEquals(beforeDelete, refreshes.get());
        assertEquals(2, store.findAll().size());

        assertTrue(payload(call(dispatcher, "delete_task", id.toString())).getBoolean("deleted"));
        assertFalse(call(dispatcher, "delete_task", id.toString()).isSuccess());
        assertEquals(beforeDelete + 1, refreshes.get());

        List<Task> reopened =
                new SqliteTaskDAO(new SqliteDatabase(tempDir.resolve("notes.db"))).findAll();
        assertEquals(1, reopened.size());
        assertEquals(otherId, reopened.get(0).getId());
        assertEquals("Review CSC207", reopened.get(0).getTitle());
    }

    @Test
    void refreshesSwingAfterAgentWritesWithoutClearingTheTitleDraft() throws Exception {
        TodoViewModel viewModel = new TodoViewModel();
        TodoPresenter presenter = new TodoPresenter(viewModel);
        TodoController controller = new TodoController(new AddTaskInteractor(store, presenter),
                new ListTasksInteractor(store, presenter), new CompleteTaskInteractor(store, presenter),
                new EditTaskInteractor(store, presenter), new DeleteTaskInteractor(store, presenter),
                new TaskDetailsInteractor(store, presenter), new PlanTaskInteractor(store, presenter));

        FutureTask<TodoPanel> buildPanel = new FutureTask<>(() -> new TodoPanel(controller, viewModel));
        SwingUtilities.invokeAndWait(buildPanel);
        TodoPanel panel = buildPanel.get();
        SwingUtilities.invokeAndWait(() -> titleField(panel).setText("Unsubmitted draft"));

        AgentToolDispatcher uiDispatcher = new AgentToolDispatcher(TodoAgentToolFactory.create(store,
                () -> SwingUtilities.invokeLater(controller::loadTasks), task -> false));
        String taskId = addTask(uiDispatcher);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(taskId, displayedTask(panel).getId());
            assertFalse(displayedTask(panel).isCompleted());
        });

        assertTrue(
                call(
                                uiDispatcher,
                                "complete_task",
                                new JSONObject().put("taskId", taskId).toString())
                        .isSuccess());
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(displayedTask(panel).isCompleted());
            assertEquals("Unsubmitted draft", titleField(panel).getText());
        });
    }

    private String addTask(AgentToolDispatcher tools) {
        JSONObject added = payload(call(tools, "add_task", "{\"title\": \"Review CSC207\"}"));
        assertFalse(added.getBoolean("completed"));
        return added.getString("id");
    }

    private AgentToolResult call(AgentToolDispatcher tools, String name, String arguments) {
        return tools.execute(new AgentToolCall("test", name, arguments));
    }

    private JSONObject payload(AgentToolResult result) {
        assertTrue(result.isSuccess(), result.getContent());
        return new JSONObject(result.getContent());
    }

    private Task displayedTask(TodoPanel panel) {
        JScrollPane scroll = (JScrollPane) listLayout(panel).getLayoutComponent(BorderLayout.CENTER);
        JList<?> tasks = (JList<?>) scroll.getViewport().getView();
        assertEquals(1, tasks.getModel().getSize());
        return (Task) tasks.getModel().getElementAt(0);
    }

    private BorderLayout listLayout(TodoPanel panel) {
        return (BorderLayout) ((JPanel) panel.getComponent(0)).getLayout();
    }

    private JTextField titleField(TodoPanel panel) {
        JPanel input = (JPanel) listLayout(panel).getLayoutComponent(BorderLayout.NORTH);
        return (JTextField) ((BorderLayout) input.getLayout()).getLayoutComponent(BorderLayout.CENTER);
    }
}
