package todo;

import data_access.InMemoryTaskDAO;
import entity.Task;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import org.junit.jupiter.api.Test;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.todo.plan_task.PlanTaskInteractor;
import view.TodoPanel;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.JToggleButton;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.util.function.Predicate;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TodoPanelTest {
    @Test
    void addButtonShowsValidationAndRefreshesTheListAfterSaving() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            InMemoryTaskDAO dataAccess = new InMemoryTaskDAO();
            TodoPanel panel = createPanel(dataAccess);

            BorderLayout layout = (BorderLayout) listPage(panel).getLayout();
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
            assertEquals(completed, tasks.getModel().getElementAt(0));
            assertEquals(pending, tasks.getModel().getElementAt(1));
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
            JPanel actions = (JPanel) ((BorderLayout) listPage(panel).getLayout()).getLayoutComponent(BorderLayout.SOUTH);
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
            assertEquals("2", loaded.getId());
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
                    new EditTaskInteractor(store, presenter), new DeleteTaskInteractor(store, presenter),
                    new PlanTaskInteractor(store, presenter));
            TodoPanel panel = new TodoPanel(controller, model);
            controller.addTask("Review lecture");
            controller.addTask("Review lab");
            controller.addTask("Submit assignment");
            controller.completeTask(store.findAll().get(1).getId());

            BorderLayout layout = (BorderLayout) listPage(panel).getLayout();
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
    void savesPlanningDetailsAndTracksStartAndFinishFromThePanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            InMemoryTaskDAO store = new InMemoryTaskDAO();
            TodoPanel panel = createPanel(store);
            JTextField title = relatedField(panel, "New task");
            title.setText("Prepare the project demo");
            findComponent(panel, JButton.class, button -> button.getText().equals("Add")).doClick(0);

            JList<?> tasks = findComponent(panel, JList.class, list -> true);
            JButton details = findComponent(panel, JButton.class, button -> button.getText().equals("Details"));
            assertFalse(details.isEnabled());
            tasks.setSelectedIndex(0);
            details.doClick(0);
            JButton back = findComponent(panel, JButton.class, button -> button.getText().equals("Back to tasks"));
            assertNotNull(back);
            assertFalse(listPage(panel).isVisible());
            String today = LocalDate.now().toString();
            relatedField(panel, "Planned start").setText(today + " 09:00");
            relatedField(panel, "Deadline").setText(today);
            relatedField(panel, "Estimate (minutes)").setText("45");
            relatedField(panel, "Tags").setText("CSC207, Demo");
            findComponent(panel, JButton.class, button -> button.getText().equals("Save details")).doClick(0);

            Task planned = store.findAll().get(0);
            assertEquals(today + "T09:45", planned.getDetails().getPlannedEnd().toString());
            assertTrue(planned.getDetails().hasTag("demo"));
            back.doClick(0);
            assertTrue(listPage(panel).isVisible());
            assertEquals(0, tasks.getSelectedIndex());

            findComponent(panel, JToggleButton.class, button -> button.getText().equals("Today")).doClick(0);
            assertEquals(1, tasks.getModel().getSize());
            findComponent(panel, JButton.class, button -> button.getText().equals("Start")).doClick(0);
            assertNotNull(store.findAll().get(0).getStartedAt());
            findComponent(panel, JButton.class, button -> button.getText().equals("Complete")).doClick(0);
            assertEquals(0, tasks.getModel().getSize());

            findComponent(panel, JToggleButton.class, button -> button.getText().equals("Completed")).doClick(0);
            assertEquals(1, tasks.getModel().getSize());
            assertNotNull(((Task) tasks.getModel().getElementAt(0)).getCompletedAt());
        });
    }

    private JTextField relatedField(Container root, String label) {
        JLabel found = findComponent(root, JLabel.class, element -> label.equals(element.getText()));
        return (JTextField) found.getLabelFor();
    }

    private <T extends Component> T findComponent(Container root, Class<T> type, Predicate<T> match) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && match.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T found = findComponent((Container) child, type, match);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private TodoPanel createPanel(InMemoryTaskDAO dataAccess) {
        TodoViewModel viewModel = new TodoViewModel();
        TodoPresenter presenter = new TodoPresenter(viewModel);
        TodoController controller = new TodoController(new AddTaskInteractor(dataAccess, presenter),
                new ListTasksInteractor(dataAccess, presenter), new CompleteTaskInteractor(dataAccess, presenter),
                new EditTaskInteractor(dataAccess, presenter), new DeleteTaskInteractor(dataAccess, presenter),
                    new PlanTaskInteractor(dataAccess, presenter));
        return new TodoPanel(controller, viewModel);
    }

    private JPanel listPage(TodoPanel panel) {
        return (JPanel) panel.getComponent(0);
    }

    private JList<?> taskList(JTabbedPane tabs) {
        TodoPanel panel = (TodoPanel) tabs.getSelectedComponent();
        BorderLayout layout = (BorderLayout) listPage(panel).getLayout();
        JScrollPane scroll = (JScrollPane) layout.getLayoutComponent(BorderLayout.CENTER);
        return (JList<?>) scroll.getViewport().getView();
    }
}
