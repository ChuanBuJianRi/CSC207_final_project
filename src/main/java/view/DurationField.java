package view;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.Duration;

/** Estimated duration selected in days and whole hours; existing estimates survive unrelated edits. */
public final class DurationField extends JButton {
    private Integer minutes;

    DurationField() {
        setHorizontalAlignment(LEFT);
        getAccessibleContext().setAccessibleName("Estimated duration");
        addActionListener(event -> choose());
        setMinutes(null);
    }

    Integer minutes() { return minutes; }
    String valueText() { return minutes == null ? "" : minutes.toString(); }

    public void setMinutes(Integer minutes) {
        this.minutes = minutes;
        setText(
                minutes == null
                        ? "Set duration…"
                        : TodoSchedule.durationLabel(Duration.ofMinutes(minutes)));
        setToolTipText(minutes == null ? "Scroll to choose days and hours"
                : "Saved estimate: " + minutes + " minutes. Select to change using whole hours.");
    }

    private void choose() {
        int hours = minutes == null ? 1 : Math.max(1, minutes / 60);
        NumberWheel days =
                new NumberWheel(
                        "Days",
                        hours / 24,
                        0,
                        Integer.MAX_VALUE / 1440 - 1,
                        v -> Integer.toString(v));
        NumberWheel remainder =
                new NumberWheel("Hours", hours % 24, 0, 23, v -> Integer.toString(v));
        boolean[] changed = {false};
        days.onChange(() -> changed[0] = true);
        remainder.onChange(() -> changed[0] = true);
        JPanel wheels = WorkspaceTheme.transparent(new GridLayout(1, 2, 12, 0));
        wheels.add(days);
        wheels.add(remainder);
        JPanel form = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        form.add(wheels, BorderLayout.CENTER);
        JLabel message = new JLabel("Scroll to choose days and hours.");
        form.add(message, BorderLayout.SOUTH);
        String[] options = {"Apply", "Clear", "Cancel"};
        while (true) {
            int answer =
                    JOptionPane.showOptionDialog(
                            this,
                            form,
                            "Estimated duration",
                            JOptionPane.DEFAULT_OPTION,
                            JOptionPane.PLAIN_MESSAGE,
                            null,
                            options,
                            options[0]);
            if (answer == 1) {
                setMinutes(null);
                return;
            }
            if (answer != 0) {
                return;
            }
            int selected = (days.value() * 24 + remainder.value()) * 60;
            if (selected == 0) {
                message.setText("Choose at least one hour.");
                continue;
            }
            setMinutes(!changed[0] && minutes != null ? minutes : selected);
            return;
        }
    }
}
