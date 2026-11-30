package todo;

import entity.TaskDate;
import entity.TaskDetails;
import org.junit.jupiter.api.Test;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskValidationTest {
    private static final ZoneId TORONTO = ZoneId.of("America/Toronto");

    @Test
    void deadlinesAcceptLocalDatesAndTimesAndAllowClearingTheField() {
        assertEquals(Instant.parse("2026-12-02T04:59:00Z"), TaskDate.parseDeadline("2026-12-01", TORONTO));
        Instant afternoon = Instant.parse("2026-12-01T22:30:00Z");
        assertEquals(afternoon, TaskDate.parseDeadline("2026-12-01 17:30", TORONTO));
        assertEquals(afternoon, TaskDate.parseDeadline("2026-12-01T17:30", TORONTO));
        assertNull(TaskDate.parseDeadline("  ", TORONTO));
        assertNull(TaskDate.parseDeadline(null, TORONTO));
    }

    @Test
    void rejectsInvalidAndAmbiguousLocalDeadlines() {
        assertThrows(DateTimeException.class, () -> TaskDate.parseDeadline("2026-02-30", TORONTO));
        assertThrows(DateTimeException.class, () -> TaskDate.parseDeadline("2026-03-08 02:30", TORONTO));
        assertThrows(DateTimeException.class, () -> TaskDate.parseDeadline("2026-11-01 01:30", TORONTO));
    }

    @Test
    void estimatedDurationMustBePositiveWhenPresent() {
        assertNull(details(null).getEstimateMinutes());
        assertEquals(1, details(1).getEstimateMinutes());
        assertThrows(IllegalArgumentException.class, () -> details(0));
        assertThrows(IllegalArgumentException.class, () -> details(-1));
    }

    private TaskDetails details(Integer estimate) {
        return new TaskDetails(null, null, estimate, TaskDetails.Priority.NORMAL, "", "");
    }
}
