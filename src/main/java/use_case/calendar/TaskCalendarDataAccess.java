package use_case.calendar;

import entity.Event;
import entity.Task;
import entity.TaskDate;
import use_case.todo.TaskDataAccessInterface;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Calendar projection of the shared to-do store; no second copy of a task is created. */
public final class TaskCalendarDataAccess implements EventDataAccessInterface {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm");
    private final TaskDataAccessInterface tasks;
    private final Clock clock;
    private final ZoneId zone;

    public TaskCalendarDataAccess(TaskDataAccessInterface tasks, Clock clock, ZoneId zone) {
        this.tasks = tasks;
        this.clock = clock;
        this.zone = zone;
    }

    @Override public void save(Event event) {
        try {
            tasks.save(new Task(event.getId(), event.getTitle(), false, clock.instant(),
                    TaskDate.parse(event.getTime()).toDeadline(zone), null));
        } catch (java.time.DateTimeException exception) {
            throw new IllegalStateException("Choose an hour outside a daylight-saving transition.", exception);
        }
    }

    @Override public List<Event> findAll() {
        List<Event> items = new ArrayList<>();
        for (Task task : tasks.findAll()) {
            LocalDateTime time;
            boolean dateOnly;
            if (task.getDueAt() != null) {
                time = task.getDueAt().atZone(zone).toLocalDateTime();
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
            items.add(new Event(task.getId(), task.getTitle(), time.format(TIME), task.isCompleted(), dateOnly));
        }
        items.sort(Comparator.comparing(Event::getDateTime, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Event::getId));
        return List.copyOf(items);
    }

    @Override public boolean delete(String id) { return tasks.delete(id); }
}
