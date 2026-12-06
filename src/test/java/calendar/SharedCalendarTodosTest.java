package calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import data_access.SqliteDatabase;
import data_access.SqliteTaskDAO;

import entity.Event;
import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import use_case.calendar.TaskCalendarDataAccess;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

class SharedCalendarTodosTest {
    @TempDir Path directory;
    private final ZoneId zone = ZoneId.of("America/Toronto");
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    private SqliteTaskDAO tasks() {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("shared.db"));
        database.initializeSchema();
        return new SqliteTaskDAO(database);
    }

    @Test void calendarCreatesTheSameTaskAndTracksEditsCompletionReopenAndDeletion() {
        SqliteTaskDAO tasks = tasks();
        TaskCalendarDataAccess calendar = new TaskCalendarDataAccess(tasks, clock, zone);
        calendar.save(new Event("one", "Study", "2026-12-04T14:37"));
        Task task = tasks.findAll().get(0);
        assertEquals("one", task.getId());
        assertEquals(Instant.parse("2026-12-04T19:00:00Z"), task.getDueAt());
        assertEquals(clock.instant(), task.getCreatedAt());
        tasks.rename("one", "Review notes");
        tasks.setDueAt("one", Instant.parse("2026-12-05T15:00:00Z"));
        tasks.markCompleted("one", clock.instant());
        Event item = calendar.findAll().get(0);
        assertEquals("Review notes", item.getTitle());
        assertEquals("2026-12-05T10:00", item.getTime());
        assertTrue(item.isCompleted());
        tasks.setCompletion("one", false, clock.instant());
        assertFalse(calendar.findAll().get(0).isCompleted());
        assertTrue(calendar.delete("one"));
        assertTrue(tasks().findAll().isEmpty());
        assertTrue(calendar.findAll().isEmpty());
    }

    @Test void existingDeadlinesUseLocalDateAndUndatedTasksRemainInAllTodos() {
        SqliteTaskDAO tasks = tasks();
        tasks.save(new Task("due", "Due tonight", false, clock.instant(), Instant.parse("2026-12-04T02:00:00Z"), null));
        tasks.save(new Task("undated", "Choose a topic", false));
        tasks.save(new Task("date-only", "Read", false, clock.instant(),
                TaskDate.parse("2026-12-06").toDeadline(zone), null));
        TaskDetails plan = new TaskDetails(TaskDate.parse("2026-12-05T13:00"), null, null,
                TaskDetails.Priority.NORMAL, "", "");
        tasks.save(new Task("planned", "Work on draft", false, clock.instant(), null, null, null, plan));
        List<Event> items = new TaskCalendarDataAccess(tasks, clock, zone).findAll();
        assertEquals(4, items.size());
        assertEquals("2026-12-03T21:00", items.get(0).getTime());
        assertEquals("planned", items.get(1).getId());
        assertTrue(items.get(2).isDateOnly());
        assertFalse(items.get(3).isScheduled());
        assertEquals("undated", items.get(3).getId());
    }

    @Test void daylightSavingGapCannotCreateAPartiallySavedTask() {
        SqliteTaskDAO tasks = tasks();
        TaskCalendarDataAccess calendar = new TaskCalendarDataAccess(tasks, clock, zone);
        assertThrows(IllegalStateException.class,
                () -> calendar.save(new Event("gap", "Missing hour", "2026-03-08T02:00")));
        assertTrue(tasks.findAll().isEmpty());
        calendar.save(new Event("valid", "After transition", "2026-03-08T03:00"));
        assertEquals(Instant.parse("2026-03-08T07:00:00Z"), tasks.findAll().get(0).getDueAt());
    }

    @Test void deadlineWinsOverPlanAndRemovingItRevealsThePlanWithoutRewritingStorage() {
        SqliteTaskDAO tasks = tasks();
        TaskDetails plan = new TaskDetails(TaskDate.parse("2026-12-05T13:30"), null, null,
                TaskDetails.Priority.NORMAL, "", "");
        Instant originalDue = Instant.parse("2026-12-06T17:45:12Z");
        tasks.save(new Task("planned", "Draft", false, clock.instant(), originalDue, null, null, plan));
        TaskCalendarDataAccess calendar = new TaskCalendarDataAccess(tasks, clock, zone);
        assertEquals("2026-12-06T12:00", calendar.findAll().get(0).getTime());
        assertEquals(originalDue, tasks.findAll().get(0).getDueAt());
        tasks.setDueAt("planned", null);
        assertEquals("2026-12-05T13:00", calendar.findAll().get(0).getTime());
        assertEquals("2026-12-05T13:30", tasks.findAll().get(0).getDetails().getPlannedStart().toString());
    }

    @Test void endOnlyPlansRemainVisibleAndDuplicateTitlesHaveIndependentIds() {
        SqliteTaskDAO tasks = tasks();
        TaskDetails plan = new TaskDetails(null, TaskDate.parse("2026-12-05"), null,
                TaskDetails.Priority.NORMAL, "", "");
        tasks.save(new Task("b", "Review", false, clock.instant(), null, null, null, plan));
        tasks.save(new Task("a", "Review", true, clock.instant(), null, null, null, plan));
        TaskCalendarDataAccess calendar = new TaskCalendarDataAccess(tasks, clock, zone);
        assertEquals(List.of("a", "b"), calendar.findAll().stream()
                .map(Event::getId).collect(java.util.stream.Collectors.toList()));
        assertTrue(calendar.findAll().get(0).isDateOnly());
        assertTrue(calendar.findAll().get(0).isCompleted());
        assertTrue(calendar.delete("a"));
        assertFalse(calendar.delete("a"));
        assertEquals("b", calendar.findAll().get(0).getId());
    }
}
