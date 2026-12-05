package view;

import data_access.InMemoryTaskDAO;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import org.junit.jupiter.api.Test;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.details.TaskDetailsInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.todo.plan_task.PlanTaskInteractor;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TodoDetailsNavigationTest {
    @Test
    void closesCleanDetailsWithoutPromptingAndHandlesCancelDiscardAndSave() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            InMemoryTaskDAO store = new InMemoryTaskDAO();
            TodoViewModel model = new TodoViewModel();
            TodoPresenter presenter = new TodoPresenter(model);
            TodoController controller = new TodoController(new AddTaskInteractor(store, presenter),
                    new ListTasksInteractor(store, presenter), new CompleteTaskInteractor(store, presenter),
                    new EditTaskInteractor(store, presenter), new DeleteTaskInteractor(store, presenter),
                    new TaskDetailsInteractor(store, presenter), new PlanTaskInteractor(store, presenter));
            AtomicInteger prompts = new AtomicInteger();
            AtomicReference<TodoDetailsPanel.UnsavedDecision> decision =
                    new AtomicReference<>(TodoDetailsPanel.UnsavedDecision.CANCEL);
            TodoPanel panel = new TodoPanel(controller, model, parent -> {
                prompts.incrementAndGet();
                return decision.get();
            });
            controller.addTask("Original task");
            find(panel, JList.class, list -> true).setSelectedIndex(0);
            click(panel, "Details");
            click(panel, "Back to tasks");
            assertEquals(0, prompts.get());

            click(panel, "Details");
            JTextField title = field(panel, "Task title");
            JTextField tags = field(panel, "Tags");
            title.setText("Unsaved title");
            ((JComponent) panel.getComponent(1)).getActionMap().get("showTaskList")
                    .actionPerformed(new ActionEvent(panel, ActionEvent.ACTION_PERFORMED, "escape"));
            assertFalse(panel.getComponent(0).isVisible());
            assertEquals("Unsaved title", title.getText());
            assertEquals("Original task", store.findAll().get(0).getTitle());

            decision.set(TodoDetailsPanel.UnsavedDecision.DISCARD);
            click(panel, "Back to tasks");
            assertTrue(panel.getComponent(0).isVisible());
            click(panel, "Details");
            assertEquals("Original task", title.getText());

            decision.set(TodoDetailsPanel.UnsavedDecision.SAVE);
            title.setText(" ");
            tags.setText("Demo");
            assertFalse(panel.closeDetails());
            assertTrue(store.findAll().get(0).getDetails().getTags().isEmpty());
            title.setText(" Updated task ");
            assertTrue(panel.closeDetails());
            assertEquals("Updated task", store.findAll().get(0).getTitle());
            assertEquals("Demo", store.findAll().get(0).getDetails().getTags());
            assertEquals(4, prompts.get());
        });
    }

    @Test
    void changingTagsPreservesHistoricalTimesAndWheelSelectionsSaveWithTheTask() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            InMemoryTaskDAO store = new InMemoryTaskDAO();
            TodoViewModel model = new TodoViewModel();
            TodoPresenter presenter = new TodoPresenter(model);
            TodoController controller = new TodoController(new AddTaskInteractor(store, presenter),
                    new ListTasksInteractor(store, presenter), new CompleteTaskInteractor(store, presenter),
                    new EditTaskInteractor(store, presenter), new DeleteTaskInteractor(store, presenter),
                    new TaskDetailsInteractor(store, presenter), new PlanTaskInteractor(store, presenter));
            java.time.Instant deadline = java.time.Instant.parse("2026-12-18T22:37:22Z");
            entity.TaskDetails oldDetails = new entity.TaskDetails(entity.TaskDate.parse("2026-12-18T10:25"),
                    entity.TaskDate.parse("2026-12-18T12:10"), 105, entity.TaskDetails.Priority.NORMAL, "", "");
            store.save(new entity.Task("legacy", "Historical task", false, null, deadline, null, null, oldDetails));
            TodoPanel panel = new TodoPanel(controller, model, parent -> TodoDetailsPanel.UnsavedDecision.SAVE);
            find(panel, JList.class, list -> true).setSelectedIndex(0);
            click(panel, "Details");
            field(panel, "Tags").setText("Study");
            assertTrue(panel.closeDetails());
            entity.Task saved = store.findAll().get(0);
            assertEquals(deadline, saved.getDueAt());
            assertEquals("2026-12-18T10:25", saved.getDetails().getPlannedStart().toString());
            assertEquals(105, saved.getDetails().getEstimateMinutes());

            click(panel, "Details");
            DateTimeField start = (DateTimeField) find(panel, JLabel.class,
                    label -> "Planned start".equals(label.getText())).getLabelFor();
            DateTimePicker wheels = new DateTimePicker(start.value(), true);
            wheels.hour.setValue(9);
            start.setValue(wheels.value());
            DurationField duration = (DurationField) find(panel, JLabel.class,
                    label -> "Estimated duration".equals(label.getText())).getLabelFor();
            duration.setMinutes(180);
            assertTrue(panel.closeDetails());
            saved = store.findAll().get(0);
            assertEquals("2026-12-18T09:00", saved.getDetails().getPlannedStart().toString());
            assertEquals(180, saved.getDetails().getEstimateMinutes());
            assertEquals(deadline, saved.getDueAt());
        });
    }

    private static void click(Container root, String text) {
        find(root, JButton.class, button -> text.equals(button.getText())).doClick(0);
    }

    private static JTextField field(Container root, String name) {
        return (JTextField) find(root, JLabel.class, label -> name.equals(label.getText())).getLabelFor();
    }

    private static <T extends Component> T find(Container root, Class<T> type, Predicate<T> matches) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T found = find((Container) child, type, matches);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
