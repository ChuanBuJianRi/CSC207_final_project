package view;

import data_access.SqliteDatabase;
import data_access.SqliteEventDAO;
import entity.Event;
import interface_adapter.calendar.CalendarController;
import interface_adapter.calendar.CalendarPresenter;
import interface_adapter.calendar.CalendarViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import use_case.calendar.EventDataAccessInterface;
import use_case.calendar.create_event.CreateEventInteractor;
import use_case.calendar.delete_event.DeleteEventInteractor;
import use_case.calendar.list_events.ListEventsInteractor;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class CalendarPanelTest {
    @TempDir Path directory;
    private final AtomicBoolean confirmation = new AtomicBoolean();

    @Test
    void completingAndReopeningFromCalendarUpdatesTheSamePersistedTask() throws Exception {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("completion-ui.db"));
        database.initializeSchema();
        data_access.SqliteTaskDAO tasks = new data_access.SqliteTaskDAO(database);
        tasks.save(new entity.Task("shared", "Review notes", false));
        CalendarPanel panel = panel(new use_case.calendar.TaskCalendarDataAccess(
                tasks, java.time.Clock.systemUTC(), java.time.ZoneId.systemDefault()));
        SwingUtilities.invokeAndWait(() -> {
            panel.setCompletionAction((id, completed) -> {
                tasks.setCompletion(id, completed, java.time.Instant.parse("2026-12-03T12:00:00Z"));
                panel.refresh();
            });
            assertFalse(panel.completeButton.isEnabled());
            panel.eventList.setSelectedIndex(0);
            assertEquals("Complete", panel.completeButton.getText());
            panel.completeButton.doClick(0);
        });
        awaitIdle(panel);
        assertTrue(new data_access.SqliteTaskDAO(database).findAll().get(0).isCompleted());
        SwingUtilities.invokeAndWait(() -> {
            panel.eventList.setSelectedIndex(0);
            assertTrue(panel.listModel.get(0).isCompleted());
            assertEquals("Reopen", panel.completeButton.getText());
            panel.completeButton.doClick(0);
        });
        awaitIdle(panel);
        assertFalse(new data_access.SqliteTaskDAO(database).findAll().get(0).isCompleted());
        SwingUtilities.invokeAndWait(() -> assertFalse(panel.listModel.get(0).isCompleted()));
    }

    private SqliteEventDAO store() {
        SqliteDatabase db = new SqliteDatabase(directory.resolve("calendar.db"));
        db.initializeSchema();
        return new SqliteEventDAO(db);
    }

    private CalendarPanel panel(EventDataAccessInterface store) throws Exception {
        AtomicReference<CalendarPanel> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            CalendarViewModel model = new CalendarViewModel();
            CalendarPresenter presenter = new CalendarPresenter(model, SwingUtilities::invokeLater);
            CalendarController controller = new CalendarController(new CreateEventInteractor(store, presenter),
                    new ListEventsInteractor(store, presenter), new DeleteEventInteractor(store, presenter));
            CalendarPanel panel = new CalendarPanel(controller, model, message -> confirmation.get());
            result.set(panel);
            panel.refresh();
        });
        awaitIdle(result.get());
        return result.get();
    }

    @Test
    void addsReopensFiltersAndConfirmsDeletionThroughTheUi() throws Exception {
        CalendarPanel panel = panel(store());
        SwingUtilities.invokeAndWait(() -> {
            panel.titleField.setText("Exam");
            panel.eventTime.load("2028-02-29T14:00");
            panel.addButton.doClick(0);
        });
        awaitIdle(panel);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("To do saved.", panel.status.getText());
            assertEquals("", panel.titleField.getText());
            assertEquals("Exam", panel.listModel.get(0).getTitle());
            assertEquals("2028-02-29T14:00", panel.listModel.get(0).getTime());
            button(panel, "Calendar day 2028-02-28").doClick(0);
            assertTrue(panel.listModel.isEmpty());
            assertEquals("2028-02-28", panel.eventTime.value().getDate().toString());
            button(panel, "All to dos").doClick(0);
            assertEquals(1, panel.listModel.size());
            button(panel, "Next month").doClick(0);
            assertEquals("2028-03-01", panel.eventTime.value().getDate().toString());
        });
        CalendarPanel reopened = panel(store());
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(1, reopened.listModel.size());
            reopened.eventList.setSelectedIndex(0);
            reopened.deleteButton.doClick(0);
            assertEquals(1, reopened.listModel.size());
        });
        assertEquals(1, store().findAll().size());
        confirmation.set(true);
        SwingUtilities.invokeAndWait(() -> reopened.deleteButton.doClick(0));
        awaitIdle(reopened);
        assertTrue(store().findAll().isEmpty());
        SwingUtilities.invokeAndWait(() -> assertEquals("To do deleted.", reopened.status.getText()));
    }

    @Test
    void invalidInputAndStorageFailuresKeepDraftAndDisplayedEvents() throws Exception {
        SqliteEventDAO actual = store();
        actual.save(new Event("existing", "Keep", "2026-12-01T09:00"));
        AtomicBoolean fail = new AtomicBoolean();
        EventDataAccessInterface failing = new EventDataAccessInterface() {
            private void check() {
                assertFalse(SwingUtilities.isEventDispatchThread(), "Storage must not run on the EDT");
                if (fail.get()) {
                    throw new IllegalStateException("Offline");
                }
            }
            public void save(Event event) {
                check();
                actual.save(event);
            }
            public List<Event> findAll() {
                check();
                return actual.findAll();
            }
            public boolean delete(String id) {
                check();
                return actual.delete(id);
            }
        };
        CalendarPanel panel = panel(failing);
        SwingUtilities.invokeAndWait(() -> {
            panel.titleField.setText("   ");
            panel.addButton.doClick(0);
        });
        awaitIdle(panel);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("   ", panel.titleField.getText());
            assertTrue(panel.status.getText().contains("title"));
            panel.titleField.setText("Draft");
            assertFalse(panel.confirmLeaveWorkspace());
        });
        fail.set(true);
        SwingUtilities.invokeAndWait(() -> {
            panel.eventTime.load("2026-12-01T09:00");
            panel.addButton.doClick(0);
        });
        awaitIdle(panel);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("Draft", panel.titleField.getText());
            assertEquals("To do not saved. Please try again.", panel.status.getText());
            panel.refreshButton.doClick(0);
        });
        awaitIdle(panel);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(1, panel.listModel.size());
            assertEquals("To dos not loaded. Please try again.", panel.status.getText());
            panel.eventList.setSelectedIndex(0);
            confirmation.set(true);
            panel.deleteButton.doClick(0);
        });
        awaitIdle(panel);
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(1, panel.listModel.size());
            assertEquals("Deletion failed. Please try again.", panel.status.getText());
            assertTrue(panel.confirmLeaveWorkspace());
        });
        assertEquals(1, actual.findAll().size());
    }

    @Test
    void pendingSaveDisablesDuplicateSubmissionAndPreventsClosing() throws Exception {
        SqliteEventDAO actual = store();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        EventDataAccessInterface slow = new EventDataAccessInterface() {
            public void save(Event event) {
                entered.countDown();
                try {
                    if (!release.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                actual.save(event);
            }
            public List<Event> findAll() { return actual.findAll(); }
            public boolean delete(String id) { return actual.delete(id); }
        };
        CalendarPanel panel = panel(slow);
        try {
            SwingUtilities.invokeAndWait(() -> {
                panel.titleField.setText("Only once");
                panel.addButton.doClick(0);
                panel.addButton.doClick(0);
            });
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(panel.addButton.isEnabled());
                assertFalse(panel.confirmLeaveWorkspace());
            });
        } finally {
            release.countDown();
        }
        awaitIdle(panel);
        assertEquals(1, actual.findAll().size());
    }

    @Test
    void myDayTasksAppearInCalendarAndCalendarCreationWritesTheSameTaskStore() throws Exception {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("shared-ui.db"));
        database.initializeSchema();
        data_access.SqliteTaskDAO tasks = new data_access.SqliteTaskDAO(database);
        tasks.save(new entity.Task("undated", "Choose a subject", false));
        tasks.save(new entity.Task("dated", "Existing My day task", false, java.time.Instant.now(),
                entity.TaskDate.parse("2028-02-29T09:00").toDeadline(java.time.ZoneId.systemDefault()), null));
        CalendarPanel panel = panel(new use_case.calendar.TaskCalendarDataAccess(
                tasks, java.time.Clock.systemUTC(), java.time.ZoneId.systemDefault()));
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(2, panel.listModel.size());
            panel.titleField.setText("From calendar");
            panel.eventTime.load("2028-02-29T14:37:12");
            assertEquals("2028-02-29T14:00", panel.eventTime.value().toString());
            panel.addButton.doClick(0);
        });
        awaitIdle(panel);
        assertEquals(3, tasks.findAll().size());
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(2, panel.listModel.size());
            JButton day = button(panel, "Calendar day 2028-02-29");
            assertNotNull(day);
            assertTrue(day.getToolTipText().contains("From calendar"));
            assertTrue(day.getToolTipText().contains("Existing My day task"));
            assertTrue(day.getToolTipText().contains("14:00"));
            button(panel, "All to dos").doClick(0);
            assertEquals(3, panel.listModel.size());
            assertFalse(panel.listModel.lastElement().isScheduled());
        });
    }

    @Test
    void refreshDuringAnInFlightLoadIsReplayedSoUpdatesAreNotLost() throws Exception {
        java.util.concurrent.atomic.AtomicInteger loads = new java.util.concurrent.atomic.AtomicInteger();
        CountDownLatch firstLoad = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Event fresh = new Event("new", "New to do", "2026-12-04T10:00");
        EventDataAccessInterface store = new EventDataAccessInterface() {
            public void save(Event event) { }
            public boolean delete(String id) { return false; }
            public List<Event> findAll() {
                if (loads.incrementAndGet() == 1) {
                    firstLoad.countDown();
                    try { assertTrue(release.await(5, TimeUnit.SECONDS)); }
                    catch (InterruptedException error) { throw new IllegalStateException(error); }
                    return List.of();
                }
                return List.of(fresh);
            }
        };
        AtomicReference<CalendarPanel> reference = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            CalendarViewModel model = new CalendarViewModel();
            CalendarPresenter presenter = new CalendarPresenter(model, SwingUtilities::invokeLater);
            CalendarPanel panel = new CalendarPanel(new CalendarController(
                    new CreateEventInteractor(store, presenter), new ListEventsInteractor(store, presenter),
                    new DeleteEventInteractor(store, presenter)), model, message -> true);
            reference.set(panel);
            panel.refresh();
        });
        assertTrue(firstLoad.await(5, TimeUnit.SECONDS));
        try { SwingUtilities.invokeAndWait(() -> reference.get().refresh()); }
        finally { release.countDown(); }
        awaitIdle(reference.get());
        SwingUtilities.invokeAndWait(() -> assertEquals("new", reference.get().listModel.get(0).getId()));
        assertEquals(2, loads.get());
    }

    private static void awaitIdle(CalendarPanel panel) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        AtomicBoolean busy = new AtomicBoolean(true);
        while (System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(() -> busy.set(panel.isBusy()));
            if (!busy.get()) {
                return;
            }
            Thread.sleep(15);
        }
        fail("Calendar operation did not finish");
    }

    private static JButton button(Container container, String name) {
        for (Component child : container.getComponents()) {
            if (child instanceof JButton) {
                JButton button = (JButton) child;
                if (name.equals(button.getText()) || name.equals(button.getAccessibleContext().getAccessibleName())) {
                    return button;
                }
            }
            if (child instanceof Container) {
                JButton found = button((Container) child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
