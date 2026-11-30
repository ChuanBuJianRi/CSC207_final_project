package view;

import data_access.InMemoryTaskDAO;
import entity.Task;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import org.junit.jupiter.api.Test;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CalendarPanelTest {
    @Test
    void displaysDueTasksAndFiltersByScheduleViewAndCalendarDate() throws Exception {
        InMemoryTaskDAO taskDao = new InMemoryTaskDAO();
        Instant now = Instant.now();
        taskDao.save(new Task("t-overdue", "Overdue Lab", false, now.minus(2, ChronoUnit.DAYS),
                now.minus(3, ChronoUnit.HOURS), null));
        taskDao.save(new Task("t-upcoming", "Future Paper", false, now,
                now.plus(3, ChronoUnit.DAYS), null));
        taskDao.save(new Task("t-undated", "Backlog Item", false, now, null, null));

        TodoViewModel todoViewModel = new TodoViewModel();
        TodoPresenter todoPresenter = new TodoPresenter(todoViewModel);
        TodoController todoController = new TodoController(
                new AddTaskInteractor(taskDao, todoPresenter),
                new ListTasksInteractor(taskDao, todoPresenter),
                new CompleteTaskInteractor(taskDao, todoPresenter));
        todoController.loadTasks();

        SwingUtilities.invokeAndWait(() -> {
            CalendarPanel panel = new CalendarPanel(null, null, todoViewModel, todoController);

            JList<?> dueList = (JList<?>) findByAccessibleName(panel, "Due tasks");
            assertNotNull(dueList);
            assertEquals(2, dueList.getModel().getSize());

            JToggleButton overdueButton = findToggle(panel, "Overdue");
            assertNotNull(overdueButton);
            overdueButton.doClick();
            assertEquals(1, dueList.getModel().getSize());
            assertEquals("t-overdue", ((Task) dueList.getModel().getElementAt(0)).getId());

            JToggleButton allTasksButton = findToggle(panel, "All tasks");
            assertNotNull(allTasksButton);
            allTasksButton.doClick();
            assertEquals(2, dueList.getModel().getSize());

            LocalDate futureDate = LocalDate.now().plusDays(3);
            JButton futureDayCell = findButtonByAccessibleName(panel, futureDate.toString());
            if (futureDayCell != null) {
                futureDayCell.doClick();
                assertEquals(1, dueList.getModel().getSize());
                assertEquals("t-upcoming", ((Task) dueList.getModel().getElementAt(0)).getId());
            }
        });
    }

    private static Component findByAccessibleName(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (child.getAccessibleContext() != null
                    && name.equals(child.getAccessibleContext().getAccessibleName())) {
                return child;
            }
            if (child instanceof Container) {
                Component found = findByAccessibleName((Container) child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JButton findButtonByAccessibleName(Container parent, String name) {
        Component found = findByAccessibleName(parent, name);
        return found instanceof JButton ? (JButton) found : null;
    }

    private static JToggleButton findToggle(Container parent, String text) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JToggleButton && text.equals(((AbstractButton) child).getText())) {
                return (JToggleButton) child;
            }
            if (child instanceof Container) {
                JToggleButton found = findToggle((Container) child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
