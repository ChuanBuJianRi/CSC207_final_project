package entity;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * Calendar display of a to do, using a local date and whole hour when scheduled.
 */
public final class Event {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private final boolean completed;
    private final boolean dateOnly;
    private final String id;
    private final String title;
    private final String time;

    public Event(String id, String title, String time) {
        this(id, title, time, false, false);
    }

    public Event(String id, String title, String time, boolean completed, boolean dateOnly) {
        this(id, title, time, completed, dateOnly, false);
    }

    public static Event unscheduled(String id, String title, boolean completed) {
        return new Event(id, title, null, completed, false, true);
    }

    private Event(String id, String title, String time, boolean completed, boolean dateOnly, boolean unscheduled) {
        this.completed = completed;
        this.dateOnly = dateOnly;
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("A to do must have an id.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Enter a to do title.");
        }
        if (unscheduled) {
            this.id = id;
            this.title = title.trim();
            this.time = "";
            return;
        }
        if (time == null || !time.trim().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}")) {
            throw new IllegalArgumentException("Choose a date and hour using the time picker.");
        }
        try {
            LocalDateTime parsed = LocalDateTime.parse(time.trim(), TIME_FORMAT);
            if (parsed.getYear() < 1) {
                throw new IllegalArgumentException("Use a year between 0001 and 9999.");
            }
            this.time = parsed.withMinute(0).format(TIME_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Choose a valid calendar date and hour (00:00 to 23:00).", exception);
        }
        this.id = id;
        this.title = title.trim();
    }

    public boolean isScheduled() { return !time.isEmpty(); }
    public boolean isCompleted() { return completed; }
    public boolean isDateOnly() { return dateOnly; }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getTime() {
        return time;
    }

    public LocalDateTime getDateTime() {
        return isScheduled() ? LocalDateTime.parse(time, TIME_FORMAT) : null;
    }
}
