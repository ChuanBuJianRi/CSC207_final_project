package view;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import entity.TaskDate;

import org.junit.jupiter.api.Test;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseWheelEvent;
import java.time.LocalDateTime;
import java.time.ZoneId;

import javax.swing.SwingUtilities;

class DateTimePickerTest {
    @Test void calendarFieldsNormalizeSecondsWhileUntouchedDetailsKeepTheirSavedPrecision() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    TaskDate saved = TaskDate.parse("2026-12-04T14:37:12");
                    DateTimeField calendar =
                            new DateTimeField("To do date and hour", false, true, true);
                    calendar.setValue(saved);
                    assertEquals("2026-12-04T14:00", calendar.value().toString());
                    DateTimeField details = new DateTimeField("Deadline", true, true);
                    details.setValue(saved);
                    assertEquals(saved, details.value());
                    assertEquals(
                            "2026-12-04T14:00",
                            new DateTimePicker(details.value(), true).value().toString());
                    details.load("2026-12-04");
                    assertFalse(details.value().hasTime());
                    assertFalse(new DateTimePicker(details.value(), true).value().hasTime());
                });
    }

    @Test void zeroHourAndLastHourDoNotShiftTheSelectedDay() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DateTimePicker picker = new DateTimePicker(TaskDate.parse("2026-12-31T23:59:59"), true);
            assertEquals("2026-12-31T23:00", picker.value().toString());
            picker.hour.setValue(0);
            assertEquals("2026-12-31T00:00", picker.value().toString());
            picker.dateOnly.doClick(0);
            picker.dateOnly.doClick(0);
            assertEquals("2026-12-31T00:00", picker.value().toString());
        });
    }
    @Test void changingMonthAndYearClampsTheDayAndNewSelectionsUseWholeHours() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DateTimePicker picker = new DateTimePicker(TaskDate.parse("2028-01-31T14:37"), true);
            assertEquals("2028-01-31T14:00", picker.value().toString());
            picker.month.step(1);
            assertEquals("2028-02-29T14:00", picker.value().toString());
            picker.year.step(1);
            assertEquals("2029-02-28T14:00", picker.value().toString());
            picker.hour.setValue(23);
            picker.hour.step(1);
            assertEquals(23, picker.hour.value());
            picker.hour.setValue(0);
            picker.hour.step(-1);
            assertEquals(0, picker.hour.value());
            assertNoTextEntry(picker);
        });
    }

    @Test void endOfDayAndDstValidationKeepTheirExistingSemantics() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DateTimePicker picker = new DateTimePicker(TaskDate.parse("2026-03-08T01:00"), true);
            picker.hour.step(1);
            assertThrows(java.time.DateTimeException.class,
                    () -> picker.value().toDeadline(ZoneId.of("America/Toronto")));
            picker.hour.step(1);
            assertDoesNotThrow(() -> picker.value().toDeadline(ZoneId.of("America/Toronto")));
            picker.dateOnly.doClick(0);
            assertFalse(picker.hour.isEnabled());
            assertFalse(picker.value().hasTime());
            assertEquals(LocalDateTime.of(2026, 3, 8, 23, 59),
                    LocalDateTime.ofInstant(picker.value().toDeadline(ZoneId.of("America/Toronto")),
                            ZoneId.of("America/Toronto")));
        });
    }

    @Test void mouseWheelActuallyChangesTheSelectionAndClearingDoesNotLeaveAHiddenDeadline() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            DateTimePicker picker = new DateTimePicker(TaskDate.parse("2026-12-18T10:00"), false);
            picker.hour.dispatchEvent(new MouseWheelEvent(picker.hour, MouseWheelEvent.MOUSE_WHEEL,
                    0, 0, 10, 10, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 2));
            assertEquals("2026-12-18T12:00", picker.value().toString());
            DateTimeField field = new DateTimeField("Deadline", true, true);
            field.setValue(picker.value());
            assertEquals("2026-12-18 12:00", field.valueText());
            field.setValue(null);
            assertEquals("", field.valueText());
            assertNull(field.value());
        });
    }

    private void assertNoTextEntry(Container root) {
        for (Component child : root.getComponents()) {
            assertFalse(child instanceof javax.swing.text.JTextComponent);
            if (child instanceof Container) {
                assertNoTextEntry((Container) child);
            }
        }
    }
}
