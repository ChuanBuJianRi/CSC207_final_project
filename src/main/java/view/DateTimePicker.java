package view;

import entity.TaskDate;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shared date and whole-hour picker. Applying a selection always chooses an exact hour. */
final class DateTimePicker extends JPanel {
    final NumberWheel year;
    final NumberWheel month;
    final NumberWheel day;
    final NumberWheel hour;
    final JCheckBox dateOnly = new JCheckBox("Date only");
    private final JLabel preview = new JLabel();
    private final TaskDate original;
    private boolean changed;

    DateTimePicker(TaskDate value, boolean allowDateOnly) {
        super(new BorderLayout(0, 14));
        original = value != null && value.hasTime()
                ? TaskDate.parse(value.asStart().withMinute(0).withSecond(0).withNano(0).toString()) : value;
        LocalDateTime initial = value == null ? LocalDateTime.now().plusHours(1).withMinute(0)
                : value.asStart();
        year =
                new NumberWheel(
                        "Year",
                        initial.getYear(),
                        1,
                        9999,
                        v -> String.format(Locale.ROOT, "%04d", v));
        month = new NumberWheel("Month", initial.getMonthValue(), 1, 12,
                v -> java.time.Month.of(v).getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH));
        day =
                new NumberWheel(
                        "Day",
                        initial.getDayOfMonth(),
                        1,
                        YearMonth.from(initial).lengthOfMonth(),
                        v -> String.format(Locale.ROOT, "%02d", v));
        hour = new NumberWheel("Hour · 24h", initial.getHour(), 0, 23,
                v -> String.format(Locale.ROOT, "%02d:00", v));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 4));
        add(
                WorkspaceTheme.label(
                        "Scroll each column or use its arrow keys.", 13, WorkspaceTheme.MUTED),
                BorderLayout.NORTH);
        JPanel wheels = WorkspaceTheme.transparent(new GridLayout(1, 4, 12, 0));
        wheels.add(year);
        wheels.add(month);
        wheels.add(day);
        wheels.add(hour);
        add(wheels, BorderLayout.CENTER);
        dateOnly.setOpaque(false);
        dateOnly.setSelected(allowDateOnly && value != null && !value.hasTime());
        dateOnly.setVisible(allowDateOnly);
        JPanel footer = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 6));
        footer.add(dateOnly);
        footer.add(preview);
        add(footer, BorderLayout.SOUTH);
        year.onChange(this::dateChanged);
        month.onChange(this::dateChanged);
        day.onChange(this::selectionChanged);
        hour.onChange(this::selectionChanged);
        dateOnly.addActionListener(event -> selectionChanged());
        render();
    }

    private void dateChanged() {
        day.setMaximum(YearMonth.of(year.value(), month.value()).lengthOfMonth());
        selectionChanged();
    }

    private void selectionChanged() {
        changed = true;
        render();
    }

    TaskDate value() {
        if (!changed && original != null) {
            return original;
        }
        LocalDate date = LocalDate.of(year.value(), month.value(), day.value());
        return TaskDate.parse(dateOnly.isSelected() ? date.toString() : date.atTime(hour.value(), 0).toString());
    }

    private void render() {
        hour.setEnabled(!dateOnly.isSelected());
        TaskDate selected = value();
        String date =
                selected.getDate()
                        .format(DateTimeFormatter.ofPattern("EEE, MMM d, uuuu", Locale.ENGLISH));
        preview.setText(
                date
                        + (selected.hasTime()
                                ? " · " + selected.asStart().toLocalTime()
                                : " · date only"));
    }
}
