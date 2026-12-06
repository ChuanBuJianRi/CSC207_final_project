package todo;

import data_access.InMemoryTaskDAO;
import data_access.SqliteDatabase;
import data_access.SqliteTaskDAO;
import entity.Task;
import entity.TaskDetails;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import use_case.todo.TaskDataAccessInterface;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.details.TaskDetailsInteractor;
import use_case.todo.plan_task.PlanTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import view.TodoPanel;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.nio.file.Path;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.Predicate;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TodoPanelTest {
    @Test
    void reopeningWorkspaceLoadsSavedTasksOnTheInitialPage(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("notes.db");
        SqliteDatabase database = new SqliteDatabase(file);
        database.initializeSchema();
        SwingUtilities.invokeAndWait(() -> {
            TodoPanel original = createPanel(new SqliteTaskDAO(database));
            JPanel input = (JPanel) listLayout(original).getLayoutComponent(BorderLayout.NORTH);
            BorderLayout inputLayout = (BorderLayout) input.getLayout();
            JTextField title = (JTextField) inputLayout.getLayoutComponent(BorderLayout.CENTER);
            JButton add = (JButton) inputLayout.getLayoutComponent(BorderLayout.EAST);
            title.setText("Review CSC236");
            add.doClick(0);
            title.setText("Submit assignment");
            add.doClick(0);
            JList<?> list = taskList(original);
            list.setSelectedIndex(1);
            JPanel actions = (JPanel) listLayout(original).getLayoutComponent(BorderLayout.SOUTH);
            ((JButton) ((BorderLayout) actions.getLayout()).getLayoutComponent(BorderLayout.EAST)).doClick(0);
        });

        // A fresh DAO, controller and view reproduce a restart with My day as the first card.
        SwingUtilities.invokeAndWait(() -> {
            TodoPanel reopened = createPanel(new SqliteTaskDAO(new SqliteDatabase(file)));
            JPanel pages = new JPanel(new CardLayout());
            pages.add(reopened, "Todo");
            pages.add(new JPanel(), "Notes");
            JList<?> list = taskList(reopened);
            assertEquals(2, list.getModel().getSize());
            Task newest = (Task) list.getModel().getElementAt(0);
            Task older = (Task) list.getModel().getElementAt(1);
            assertEquals("Submit assignment", newest.getTitle());
            assertFalse(newest.isCompleted());
            assertEquals("Review CSC236", older.getTitle());
            assertTrue(older.isCompleted());
        });
    }

    @Test
    void addButtonShowsValidationAndRefreshesTheListAfterSaving() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            InMemoryTaskDAO dataAccess = new InMemoryTaskDAO();
            TodoPanel panel = createPanel(dataAccess);

            BorderLayout layout = listLayout(panel);
            JPanel input = (JPanel) layout.getLayoutComponent(BorderLayout.NORTH);
            BorderLayout inputLayout = (BorderLayout) input.getLayout();
            JTextField title = (JTextField) inputLayout.getLayoutComponent(BorderLayout.CENTER);
            JButton add = (JButton) inputLayout.getLayoutComponent(BorderLayout.EAST);
            JScrollPane scroll = (JScrollPane) layout.getLayoutComponent(BorderLayout.CENTER);
            JList<?> tasks = (JList<?>) scroll.getViewport().getView();
            JPanel actions = (JPanel) layout.getLayoutComponent(BorderLayout.SOUTH);
            JLabel feedback = (JLabel) ((BorderLayout) actions.getLayout()).getLayoutComponent(BorderLayout.CENTER);

            add.doClick(0);
            assertEquals(0, tasks.getModel().getSize());
            assertEquals("Enter a task title.", feedback.getText());

            title.setText("Review CSC207");
            add.doClick(0);
            assertEquals(1, tasks.getModel().getSize());
            Task displayed = (Task) tasks.getModel().getElementAt(0);
            assertEquals(dataAccess.findAll().get(0), displayed);
            assertEquals("", title.getText());
            assertEquals("Task added.", feedback.getText());
            @SuppressWarnings("unchecked")
            JList<Task> typedList = (JList<Task>) tasks;
            java.awt.Component row = typedList.getCellRenderer().getListCellRendererComponent(
                    typedList, displayed, 0, false, false);
            assertTrue(row.getAccessibleContext().getAccessibleName()
                    .contains("Created · " + java.time.LocalDate.now()));
            title.setText("Newest task");
            add.doClick(0);
            assertEquals("Newest task", ((Task) tasks.getModel().getElementAt(0)).getTitle());
            assertEquals(displayed.getId(), ((Task) tasks.getModel().getElementAt(1)).getId());
        });
    }

    @Test
    void openingAndReturningToTodoReloadsTheStoredTasksWithoutDuplicates() throws Exception {
        InMemoryTaskDAO dataAccess = new InMemoryTaskDAO();
        Task completed = new Task("1", "Read project guide", true);
        dataAccess.save(completed);

        FutureTask<JTabbedPane> openTodo = new FutureTask<>(() -> {
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Agent", new JPanel());
            tabs.addTab("Todo", createPanel(dataAccess));
            tabs.setSelectedIndex(1);
            return tabs;
        });
        SwingUtilities.invokeAndWait(openTodo);
        JTabbedPane tabs = openTodo.get();

        SwingUtilities.invokeAndWait(() -> {
            JList<?> tasks = taskList(tabs);
            assertEquals(1, tasks.getModel().getSize());
            assertEquals(completed, tasks.getModel().getElementAt(0));
            assertTrue(((Task) tasks.getModel().getElementAt(0)).isCompleted());
            tabs.setSelectedIndex(0);
        });

        Task pending = new Task("2", "Review CSC207", false);
        dataAccess.save(pending);
        SwingUtilities.invokeAndWait(() -> tabs.setSelectedIndex(1));

        SwingUtilities.invokeAndWait(() -> {
            JList<?> tasks = taskList(tabs);
            assertEquals(2, tasks.getModel().getSize());
            assertEquals(pending, tasks.getModel().getElementAt(0));
            assertEquals(completed, tasks.getModel().getElementAt(1));
        });
    }

    @Test
    void completeButtonUpdatesOnlyTheSelectedTaskAndKeepsItsStateOnReload() throws Exception {
        InMemoryTaskDAO dataAccess = new InMemoryTaskDAO();
        dataAccess.save(new Task("1", "Review CSC207", false));
        dataAccess.save(new Task("2", "Review CSC207", false));

        FutureTask<JTabbedPane> openTodo = new FutureTask<>(() -> {
            JTabbedPane tabs = new JTabbedPane();
            tabs.addTab("Agent", new JPanel());
            tabs.addTab("Todo", createPanel(dataAccess));
            tabs.setSelectedIndex(1);
            return tabs;
        });
        SwingUtilities.invokeAndWait(openTodo);
        JTabbedPane tabs = openTodo.get();

        SwingUtilities.invokeAndWait(() -> {
            TodoPanel panel = (TodoPanel) tabs.getSelectedComponent();
            JList<?> tasks = taskList(tabs);
            JPanel actions = (JPanel) listLayout(panel).getLayoutComponent(BorderLayout.SOUTH);
            BorderLayout actionsLayout = (BorderLayout) actions.getLayout();
            JButton complete = (JButton) actionsLayout.getLayoutComponent(BorderLayout.EAST);
            JLabel feedback = (JLabel) actionsLayout.getLayoutComponent(BorderLayout.CENTER);

            assertFalse(complete.isEnabled());
            tasks.setSelectedIndex(1);
            assertTrue(complete.isEnabled());
            complete.doClick(0);

            assertEquals("Task completed.", feedback.getText());
            assertEquals(1, tasks.getSelectedIndex());
            assertFalse(complete.isEnabled());
            assertFalse(((Task) tasks.getModel().getElementAt(0)).isCompleted());
            assertTrue(((Task) tasks.getModel().getElementAt(1)).isCompleted());
            tabs.setSelectedIndex(0);
            tabs.setSelectedIndex(1);
        });

        SwingUtilities.invokeAndWait(() -> {
            JList<?> tasks = taskList(tabs);
            assertEquals(2, tasks.getModel().getSize());
            Task loaded = (Task) tasks.getModel().getElementAt(1);
            assertEquals("1", loaded.getId());
            assertTrue(loaded.isCompleted());
        });
    }

    @Test
    void filtersTasksByTitleAndStatusAndUpdatesSelectionActions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            InMemoryTaskDAO store = new InMemoryTaskDAO();
            TodoViewModel model = new TodoViewModel();
            TodoPresenter presenter = new TodoPresenter(model);
            TodoController controller = new TodoController(new AddTaskInteractor(store, presenter),
                    new ListTasksInteractor(store, presenter), new CompleteTaskInteractor(store, presenter),
                    new EditTaskInteractor(store, presenter), new DeleteTaskInteractor(store, presenter));
            TodoPanel panel = new TodoPanel(controller, model);
            controller.addTask("Review lecture");
            controller.addTask("Review lab");
            controller.addTask("Submit assignment");
            controller.completeTask(store.findAll().get(1).getId());

            BorderLayout layout = listLayout(panel);
            JPanel header = (JPanel) layout.getLayoutComponent(BorderLayout.NORTH);
            JPanel filters = (JPanel) ((BorderLayout) header.getLayout()).getLayoutComponent(BorderLayout.SOUTH);
            JTextField search = (JTextField) filters.getComponent(1);
            JComboBox<?> status = (JComboBox<?>) filters.getComponent(2);
            JScrollPane scroll = (JScrollPane) layout.getLayoutComponent(BorderLayout.CENTER);
            JList<?> list = (JList<?>) scroll.getViewport().getView();
            JPanel actions = (JPanel) layout.getLayoutComponent(BorderLayout.SOUTH);
            BorderLayout actionsLayout = (BorderLayout) actions.getLayout();
            JPanel management = (JPanel) actionsLayout.getLayoutComponent(BorderLayout.WEST);
            JButton edit = (JButton) management.getComponent(0);
            JButton delete = (JButton) management.getComponent(1);
            JButton complete = (JButton) actionsLayout.getLayoutComponent(BorderLayout.EAST);

            assertEquals(3, list.getModel().getSize());
            search.setText("REVIEW");
            assertEquals(2, list.getModel().getSize());
            status.setSelectedIndex(2);
            assertEquals(1, list.getModel().getSize());
            assertFalse(delete.isEnabled());

            list.setSelectedIndex(0);
            assertTrue(edit.isEnabled());
            assertTrue(delete.isEnabled());
            assertFalse(complete.isEnabled());

            String selectedId = ((Task) list.getSelectedValue()).getId();
            controller.editTask(selectedId, "Review completed lab");
            assertEquals("Review completed lab", ((Task) list.getSelectedValue()).getTitle());
            controller.deleteTask(selectedId);
            assertEquals(0, list.getModel().getSize());
            assertFalse(edit.isEnabled());
        });
    }

    @Test
    void checkboxClickCompletesOnlyTheHitRowAndBlankSpaceDoesNothing() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    InMemoryTaskDAO store = new InMemoryTaskDAO();
                    TodoViewModel model = new TodoViewModel();
                    TodoPresenter presenter = new TodoPresenter(model);
                    TodoController controller =
                            new TodoController(
                                    new AddTaskInteractor(store, presenter),
                                    new ListTasksInteractor(store, presenter),
                                    new CompleteTaskInteractor(store, presenter),
                                    new EditTaskInteractor(store, presenter),
                                    new DeleteTaskInteractor(store, presenter));
                    TodoPanel panel = new TodoPanel(controller, model);
                    controller.addTask("First");
                    controller.addTask("Second");
                    JScrollPane scroll =
                            (JScrollPane) listLayout(panel).getLayoutComponent(BorderLayout.CENTER);
                    JList<?> list = (JList<?>) scroll.getViewport().getView();
                    list.setSize(700, 300);
                    list.dispatchEvent(
                            new java.awt.event.MouseEvent(
                                    list,
                                    java.awt.event.MouseEvent.MOUSE_CLICKED,
                                    0,
                                    0,
                                    12,
                                    90,
                                    1,
                                    false,
                                    java.awt.event.MouseEvent.BUTTON1));
                    assertTrue(store.findAll().get(0).isCompleted());
                    assertFalse(store.findAll().get(1).isCompleted());
                    list.dispatchEvent(
                            new java.awt.event.MouseEvent(
                                    list,
                                    java.awt.event.MouseEvent.MOUSE_CLICKED,
                                    0,
                                    0,
                                    12,
                                    250,
                                    1,
                                    false,
                                    java.awt.event.MouseEvent.BUTTON1));
                    assertFalse(store.findAll().get(1).isCompleted());
                    controller.loadTasks();
                    assertTrue(((Task) list.getModel().getElementAt(1)).isCompleted());
                });
    }

    @Test
    void savesPlanningThroughTheTaskCardAndPreservesCompletionAndReopen() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    InMemoryTaskDAO store = new InMemoryTaskDAO();
                    TodoViewModel model = new TodoViewModel();
                    TodoPresenter presenter = new TodoPresenter(model);
                    TodoController controller =
                            new TodoController(
                                    new AddTaskInteractor(store, presenter),
                                    new ListTasksInteractor(store, presenter),
                                    new CompleteTaskInteractor(store, presenter),
                                    new EditTaskInteractor(store, presenter),
                                    new DeleteTaskInteractor(store, presenter),
                                    new TaskDetailsInteractor(store, presenter),
                                    new PlanTaskInteractor(store, presenter));
                    TodoPanel panel = new TodoPanel(controller, model);
                    controller.addTask("Prepare the demo");
                    JList<?> tasks = taskList(panel);
                    JButton details = button(panel, "Details");
                    assertFalse(details.isEnabled());
                    tasks.setSelectedIndex(0);
                    details.doClick(0);
                    assertFalse(panel.getComponent(0).isVisible());

                    LocalDate today = LocalDate.now();
                    dateField(panel, "Planned start")
                            .setValue(entity.TaskDate.parse(today + "T09:00"));
                    dateField(panel, "Deadline").setValue(entity.TaskDate.parse(today.toString()));
                    durationField(panel).setMinutes(0);
                    field(panel, "Tags").setText("CSC207, Demo");
                    button(panel, "Save details").doClick(0);
                    assertNull(store.findAll().get(0).getDueAt());
                    assertNull(store.findAll().get(0).getDetails().getEstimateMinutes());
                    assertNotNull(
                            findComponent(
                                    panel,
                                    JLabel.class,
                                    label ->
                                            "Estimated minutes must be greater than zero."
                                                    .equals(label.getText())));

                    durationField(panel).setMinutes(60);
                    button(panel, "Save details").doClick(0);
                    Task planned = (Task) tasks.getModel().getElementAt(0);
                    assertEquals(
                            today.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant(),
                            planned.getDueAt());
                    assertEquals(today + "T10:00", planned.getDetails().getPlannedEnd().toString());
                    assertTrue(planned.getDetails().hasTag("demo"));

                    dateField(panel, "Deadline").setValue(null);
                    button(panel, "Save details").doClick(0);
                    assertNull(((Task) tasks.getModel().getElementAt(0)).getDueAt());
                    button(panel, "Back to tasks").doClick(0);
                    assertTrue(panel.getComponent(0).isVisible());
                    assertEquals(planned.getId(), ((Task) tasks.getSelectedValue()).getId());
                    findComponent(
                                    panel,
                                    JToggleButton.class,
                                    entry -> entry.getText().equals("Today"))
                            .doClick(0);
                    assertEquals(1, tasks.getModel().getSize());
                    button(panel, "Start").doClick(0);
                    assertNotNull(store.findAll().get(0).getStartedAt());
                    button(panel, "Complete").doClick(0);
                    assertEquals(0, tasks.getModel().getSize());

                    findComponent(
                                    panel,
                                    JToggleButton.class,
                                    entry -> entry.getText().equals("Completed"))
                            .doClick(0);
                    tasks.setSelectedIndex(0);
                    assertNotNull(((Task) tasks.getSelectedValue()).getCompletedAt());
                    button(panel, "Reopen").doClick(0);
                    Task reopened = store.findAll().get(0);
                    assertFalse(reopened.isCompleted());
                    assertNull(reopened.getCompletedAt());
                    assertNotNull(reopened.getStartedAt());
                });
    }

    @Test
    void taskCardsUsePriorityColorsUntilCompletedAndRestoreThemWhenReopened() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            TodoPanel panel = createPanel(new InMemoryTaskDAO());
            @SuppressWarnings("unchecked")
            JList<Task> list = (JList<Task>) taskList(panel);
            Task normal = new Task("planning", "Prepare demo", false);
            Task high = normal.withDetails(new TaskDetails(null, null, null,
                    TaskDetails.Priority.HIGH, "", ""), null, null);
            Task low = normal.withDetails(new TaskDetails(null, null, null,
                    TaskDetails.Priority.LOW, "", ""), null, null);
            int highColor = cardBackground(list, high);
            int normalColor = cardBackground(list, normal);
            int lowColor = cardBackground(list, low);
            assertNotEquals(highColor, normalColor);
            assertNotEquals(highColor, lowColor);
            assertNotEquals(normalColor, lowColor);

            Instant at = Instant.parse("2026-11-30T06:00:00Z");
            Task completed = high.withCompletion(true, at);
            int completedColor = cardBackground(list, completed);
            assertNotEquals(highColor, completedColor);
            assertEquals(completedColor, cardBackground(list, low.withCompletion(true, at)));
            assertEquals(highColor, cardBackground(list, completed.withCompletion(false, at)));
        });
    }

    private int cardBackground(JList<Task> list, Task task) {
        Component row = list.getCellRenderer().getListCellRendererComponent(list, task, 0, false, false);
        assertTrue(
                row.getAccessibleContext()
                        .getAccessibleName()
                        .contains(task.getDetails().getPriority() + " priority"));
        row.setSize(600, 72);
        BufferedImage canvas = new BufferedImage(600, 72, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = canvas.createGraphics();
        row.paint(graphics);
        graphics.dispose();
        return canvas.getRGB(300, 9);
    }

    private BorderLayout listLayout(TodoPanel panel) {
        return (BorderLayout) ((JPanel) panel.getComponent(0)).getLayout();
    }

    private view.DateTimeField dateField(Container root, String name) {
        return (view.DateTimeField) findComponent(root, JLabel.class,
                label -> name.equals(label.getText())).getLabelFor();
    }

    private view.DurationField durationField(Container root) {
        return (view.DurationField) findComponent(root, JLabel.class,
                label -> "Estimated duration".equals(label.getText())).getLabelFor();
    }

    private JTextField field(Container root, String name) {
        return (JTextField) findComponent(root, JLabel.class, label -> name.equals(label.getText())).getLabelFor();
    }

    private JButton button(Container root, String name) {
        return findComponent(root, JButton.class, candidate -> name.equals(candidate.getText()));
    }

    private <T extends Component> T findComponent(Container root, Class<T> type, Predicate<T> match) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && match.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T result = findComponent((Container) child, type, match);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private TodoPanel createPanel(TaskDataAccessInterface dataAccess) {
        TodoViewModel viewModel = new TodoViewModel();
        TodoPresenter presenter = new TodoPresenter(viewModel);
        TodoController controller = new TodoController(new AddTaskInteractor(dataAccess, presenter),
                new ListTasksInteractor(dataAccess, presenter), new CompleteTaskInteractor(dataAccess, presenter),
                new EditTaskInteractor(dataAccess, presenter), new DeleteTaskInteractor(dataAccess, presenter));
        return new TodoPanel(controller, viewModel);
    }

    private JList<?> taskList(JTabbedPane tabs) {
        return taskList((TodoPanel) tabs.getSelectedComponent());
    }

    private JList<?> taskList(TodoPanel panel) {
        BorderLayout layout = listLayout(panel);
        JScrollPane scroll = (JScrollPane) layout.getLayoutComponent(BorderLayout.CENTER);
        return (JList<?>) scroll.getViewport().getView();
    }
}
