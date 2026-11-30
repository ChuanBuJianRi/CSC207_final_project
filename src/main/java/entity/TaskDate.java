package entity;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
