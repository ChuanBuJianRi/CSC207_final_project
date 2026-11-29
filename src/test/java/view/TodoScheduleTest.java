package view;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TodoScheduleTest {
    private final ZoneId zone = ZoneId.of("America/Toronto");
    private final ZonedDateTime today = ZonedDateTime.of(2026, 11, 28, 12, 0, 0, 0, zone);

    @Test
    void keepsAnAllDayDeadlineActiveThroughTheEndOfItsDate() {
        Task task = task("a", null, null, "2026-11-28", false, TaskDetails.Priority.NORMAL);

        assertTrue(TodoSchedule.View.TODAY.matches(task, today));
        assertFalse(TodoSchedule.View.OVERDUE.matches(task, today));
        assertEquals("Due today", TodoSchedule.timeLabel(task, today));
        assertTrue(TodoSchedule.View.OVERDUE.matches(task, today.plusDays(1)));
        assertEquals("Overdue 1d", TodoSchedule.timeLabel(task, today.plusDays(1)));
    }

    @Test
    void distinguishesPlannedFinishAndHardDeadlineAndHidesCompletedCountdowns() {
        Task planned = task("planned", null, "2026-11-28 14:30", null, false, TaskDetails.Priority.NORMAL);
        Task deadline = task("deadline", null, "2026-11-28 14:30", "2026-11-28 17:00", false,
                TaskDetails.Priority.NORMAL);
        Task completed = task("completed", null, null, "2026-11-25", true, TaskDetails.Priority.NORMAL);
        Task upcoming = task("future", "2026-11-30", null, null, false, TaskDetails.Priority.NORMAL);

        assertEquals("Planned in 2h 30m", TodoSchedule.timeLabel(planned, today));
        assertEquals("Behind plan 30m", TodoSchedule.timeLabel(planned, today.plusHours(3)));
        assertEquals("Due in 5h 0m", TodoSchedule.timeLabel(deadline, today));
        assertTrue(TodoSchedule.View.UPCOMING.matches(upcoming, today));
        assertFalse(TodoSchedule.View.TODAY.matches(upcoming, today));
        assertTrue(TodoSchedule.View.COMPLETED.matches(completed, today));
        assertFalse(TodoSchedule.View.OVERDUE.matches(completed, today));
        assertEquals("", TodoSchedule.timeLabel(completed, today));
    }

    @Test
    void prefersDatedTasksAndSortsPriorityIndependently() {
        Task undated = task("undated", null, null, null, false, TaskDetails.Priority.HIGH);
        Task late = task("late", null, null, "2026-12-01", false, TaskDetails.Priority.LOW);
        Task soon = task("soon", null, "2026-11-28 14:30", null, false, TaskDetails.Priority.NORMAL);
        List<Task> tasks = new ArrayList<>(List.of(undated, late, soon));

        tasks.sort(TodoSchedule.Order.DUE.comparator());
        assertEquals(List.of(soon, late, undated), tasks);
        tasks.sort(TodoSchedule.Order.PRIORITY.comparator());
        assertEquals(List.of(undated, soon, late), tasks);
    }

    private Task task(String id, String start, String finish, String deadline, boolean completed,
                      TaskDetails.Priority priority) {
        TaskDetails details = new TaskDetails(TaskDate.parse(start), TaskDate.parse(finish),
                TaskDate.parse(deadline), null, priority, "", "");
        return new Task(id, id, completed, details, null, null);
    }
}
