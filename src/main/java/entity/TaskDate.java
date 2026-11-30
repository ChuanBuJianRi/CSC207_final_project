package entity;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * A local calendar date with an optional time.
 */
public final class TaskDate {
    private final LocalDate date;
    private final LocalDateTime dateTime;

    private TaskDate(LocalDate date, LocalDateTime dateTime) {
        this.date = date;
        this.dateTime = dateTime;
    }

    public static TaskDate parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip().replace(' ', 'T');
        if (value.contains("T")) {
            LocalDateTime parsed = LocalDateTime.parse(value);
            return new TaskDate(calendarDate(parsed.toLocalDate()), parsed);
        }
        return new TaskDate(calendarDate(LocalDate.parse(value)), null);
    }

    /** Resolves a deadline in the workspace zone. A date by itself is due at 23:59. */
    public static Instant parseDeadline(String text, ZoneId zone) {
        TaskDate date;
        try {
            date = parse(text);
        } catch (DateTimeParseException exception) {
            throw new DateTimeException("Use a valid deadline in yyyy-MM-dd or yyyy-MM-dd HH:mm format.", exception);
        }
        return date == null ? null : date.toDeadline(zone);
    }

    public LocalDate getDate() {
        return date;
    }

    public boolean hasTime() {
        return dateTime != null;
    }

    public LocalDateTime asStart() {
        return hasTime() ? dateTime : date.atStartOfDay();
    }

    public LocalDateTime asEnd() {
        return hasTime() ? dateTime : date.plusDays(1).atStartOfDay();
    }

    public Instant toDeadline(ZoneId zone) {
        LocalDateTime local = hasTime() ? dateTime : date.atTime(23, 59);
        List<ZoneOffset> offsets = zone.getRules().getValidOffsets(local);
        if (offsets.size() != 1) {
            throw new DateTimeException("Choose an unambiguous deadline outside a daylight-saving transition.");
        }
        return local.toInstant(offsets.get(0));
    }

    public TaskDate plusMinutes(int minutes) {
        LocalDateTime later = asStart().plusMinutes(minutes);
        return new TaskDate(calendarDate(later.toLocalDate()), later);
    }

    private static LocalDate calendarDate(LocalDate date) {
        if (date.getYear() < 1 || date.getYear() > 9999) {
            throw new DateTimeException("Enter a four-digit calendar year.");
        }
        return date;
    }

    @Override
    public String toString() {
        return hasTime() ? dateTime.toString() : date.toString();
    }
}
