package use_case.calendar;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import entity.Event;
import entity.Task;
import entity.TaskDate;
import use_case.todo.TaskDataAccessInterface;

public final class TaskCalendarDataAccess implements EventDataAccessInterface {
    /** Formats projected event timestamps.*/
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm");

    private final TaskDataAccessInterface tasks;
    private final Clock clock;
    private final ZoneId zone;

    /**
     * Creates a calendar data-access adapter backed by a task store.
     *
     * @param tasks underlying task repository
     * @param clock clock used to stamp creation time when saving an event
     * @param zone  time zone used for date-time conversions and deadline resolution
     */
    public TaskCalendarDataAccess(TaskDataAccessInterface tasks, Clock clock, ZoneId zone) {
        this.tasks = tasks;
        this.clock = clock;
        this.zone = zone;
    }

    /**
     * Converts an {@link Event} into an incomplete {@link Task} and persists it via the
     * underlying task repository.
     *
     * @param event event to save as a task
     * @throws IllegalStateException if parsing or converting the event time fails during a
     *                               daylight-saving transition
     */
    @Override
    public void save(Event event) {
        try {
            tasks.save(new Task(
                    event.getId(),
                    event.getTitle(),
                    false,
                    clock.instant(),
                    TaskDate.parse(event.getTime()).toDeadline(zone),
                    null));
        } catch (java.time.DateTimeException exception) {
            throw new IllegalStateException(
                    "Choose an hour outside a daylight-saving transition.", exception);
        }
    }

    @Override
    public List<Event> findAll() {
        List<Event> items = new ArrayList<>();
        for (Task task : tasks.findAll()) {
            LocalDateTime time;
            boolean dateOnly;
            if (task.getDueAt() != null) {
                time = task.getDueAt().atZone(zone).toLocalDateTime();
                // 23:59 is conventionally used to represent an all-day/date-only due instant.
                dateOnly = time.toLocalTime().equals(LocalTime.of(23, 59));
            } else {
                TaskDate plan = task.getDetails().getPlannedStart() != null
                        ? task.getDetails().getPlannedStart() : task.getDetails().getPlannedEnd();
                if (plan == null) {
                    items.add(Event.unscheduled(task.getId(), task.getTitle(), task.isCompleted()));
                    continue;
                }
                time = plan.asStart();
                dateOnly = !plan.hasTime();
            }
            items.add(new Event(
                    task.getId(), task.getTitle(), time.format(TIME), task.isCompleted(), dateOnly));
        }
        items.sort(Comparator.comparing(
                Event::getDateTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Event::getId));
        return List.copyOf(items);
    }

    /**
     * Deletes the underlying task matching the given event/task ID.
     *
     * @param id identifier of the task/event to remove
     * @return {@code true} if a task was deleted, {@code false} otherwise
     */
    @Override
    public boolean delete(String id) {
        return tasks.delete(id);
    }
}
