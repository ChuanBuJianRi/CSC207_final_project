package view;

import entity.TaskDate;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Compact date button opening the shared wheel picker. No date string is typed by the user. */
public final class DateTimeField extends JButton {
    private final String label;
    private final boolean optional;
    private final boolean deadline;
    private final boolean wholeHours;
    private TaskDate value;

    DateTimeField(String label, boolean optional, boolean deadline) {
        this(label, optional, deadline, false);
    }

    DateTimeField(String label, boolean optional, boolean deadline, boolean wholeHours) {
        this.wholeHours = wholeHours;
        this.label = label;
        this.optional = optional;
        this.deadline = deadline;
        setHorizontalAlignment(LEFT);
        getAccessibleContext().setAccessibleName(label);
        setToolTipText("Choose a date and hour using the scroll wheels");
        addActionListener(event -> choose());
        refresh();
    }

    TaskDate value() { return value; }
    String valueText() { return value == null ? "" : value.toString().replace('T', ' '); }

    public void setValue(TaskDate value) {
        TaskDate previous = this.value;
        this.value = wholeHours && value != null
                ? TaskDate.parse(value.asStart().withMinute(0).withSecond(0).withNano(0).toString()) : value;
        refresh();
        firePropertyChange("dateValue", previous, this.value);
    }

    void load(String text) { setValue(TaskDate.parse(text)); }

    private void refresh() {
        if (value == null) {
            setText("Choose date…");
            setToolTipText("Choose a date and hour using the scroll wheels");
        } else {
            String date =
                    value.getDate()
                            .format(DateTimeFormatter.ofPattern("MMM d, uuuu", Locale.ENGLISH));
            String time = value.hasTime() ? value.asStart().toLocalTime().toString()
                    : deadline ? "end of day" : "date only";
            setText(date + " · " + time);
            setToolTipText(date + " · " + time + ". Click to choose using the scroll wheels.");
        }
    }

    private void choose() {
        DateTimePicker picker = new DateTimePicker(value, optional);
        if (deadline) {
            picker.dateOnly.setText("End of day");
        }
        JPanel form = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        form.add(picker, BorderLayout.CENTER);
        JLabel error = new JLabel(" ");
        form.add(error, BorderLayout.SOUTH);
        String[] options =
                optional
                        ? new String[] {"Apply", "Clear", "Cancel"}
                        : new String[] {"Apply", "Cancel"};
        while (true) {
            int answer = JOptionPane.showOptionDialog(this, form, label, JOptionPane.DEFAULT_OPTION,
                    JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
            if (optional && answer == 1) {
                setValue(null);
                return;
            }
            if (answer != 0) {
                return;
            }
            try {
                TaskDate selected = picker.value();
                if (deadline) {
                    selected.toDeadline(ZoneId.systemDefault());
                }
                setValue(selected);
                return;
            } catch (DateTimeException exception) {
                error.setText(exception.getMessage());
            }
        }
    }
}
