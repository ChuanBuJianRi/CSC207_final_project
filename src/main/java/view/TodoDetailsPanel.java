package view;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import interface_adapter.todo.TodoController;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The selected task's editable planning fields and recorded times.
 */
final class TodoDetailsPanel extends JPanel {
    private static final DateTimeFormatter ACTUAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private final JButton back = new JButton("Back to tasks");
    private final JLabel title = new JLabel();
    private final JLabel activity = new JLabel();
    private final JLabel actualStart = new JLabel();
    private final JLabel actualFinish = new JLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JTextField plannedStart = new JTextField(16);
    private final JTextField plannedFinish = new JTextField(16);
    private final JTextField deadline = new JTextField(16);
    private final JTextField estimateMinutes = new JTextField(7);
    private final JComboBox<TaskDetails.Priority> priority = new JComboBox<>(TaskDetails.Priority.values());
    private final JTextField tags = new JTextField(16);
    private final JTextArea notes = new JTextArea(7, 20);
    private final Map<String, Draft> drafts = new HashMap<>();

    private String taskId;
    private Instant savedDeadline;
    private List<String> savedValues;

    TodoDetailsPanel(TodoController controller, Runnable goBack) {
        super(new BorderLayout(0, 18));
        setBackground(WorkspaceTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        back.addActionListener(event -> goBack.run());
        JButton rename = new JButton("Edit title");
        rename.addActionListener(event -> {
            String updated = (String) JOptionPane.showInputDialog(this, "Task title", "Edit task",
                    JOptionPane.PLAIN_MESSAGE, null, null, title.getText());
            if (updated != null && taskId != null) {
                controller.editTask(taskId, updated);
            }
        });
        JPanel navigation = WorkspaceTheme.transparent(new BorderLayout());
        JPanel backArea = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEADING, 0, 0));
        backArea.add(back);
        navigation.add(backArea, BorderLayout.WEST);
        navigation.add(rename, BorderLayout.EAST);

        title.putClientProperty("html.disable", Boolean.TRUE);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 23f));
        JPanel heading = WorkspaceTheme.transparent(new BorderLayout(10, 9));
        heading.add(navigation, BorderLayout.NORTH);
        heading.add(title, BorderLayout.CENTER);
        heading.add(activity, BorderLayout.EAST);
        add(heading, BorderLayout.NORTH);

        JPanel scheduleFields = new JPanel(new GridLayout(0, 2, 10, 10));
        field(scheduleFields, "Planned start", plannedStart);
        field(scheduleFields, "Planned finish", plannedFinish);
        field(scheduleFields, "Deadline", deadline);
        field(scheduleFields, "Estimate (minutes)", estimateMinutes);

        JPanel actualTimes = new JPanel(new GridLayout(0, 1, 0, 5));
        actualTimes.add(actualStart);
        actualTimes.add(actualFinish);
        JPanel schedule = new JPanel(new BorderLayout(0, 12));
        schedule.add(new JLabel("Use yyyy-MM-dd or yyyy-MM-dd HH:mm. A date-only deadline is due at 23:59."), BorderLayout.NORTH);
        schedule.add(scheduleFields, BorderLayout.CENTER);
        schedule.add(actualTimes, BorderLayout.SOUTH);

        JPanel organizationFields = new JPanel(new GridLayout(0, 2, 10, 10));
        field(organizationFields, "Priority", priority);
        tags.setToolTipText("Separate tags with commas.");
        field(organizationFields, "Tags", tags);
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        JLabel notesLabel = new JLabel("Notes");
        notesLabel.setLabelFor(notes);
        JPanel notesArea = new JPanel(new BorderLayout(0, 6));
        notesArea.add(notesLabel, BorderLayout.NORTH);
        notesArea.add(new JScrollPane(notes), BorderLayout.CENTER);
        JPanel organization = new JPanel(new BorderLayout(0, 12));
        organization.add(organizationFields, BorderLayout.NORTH);
        organization.add(notesArea, BorderLayout.CENTER);

        JPanel columns = new JPanel(new GridLayout(1, 2, 20, 0));
        columns.add(section("Schedule", schedule));
        columns.add(section("Organization", organization));
        JPanel form = WorkspaceTheme.transparent(new BorderLayout());
        form.add(columns, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(form, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(WorkspaceTheme.BG);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);

        JButton save = WorkspaceTheme.primary("Save details");
        save.addActionListener(event -> save(controller));
        JPanel actions = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        actions.add(feedback, BorderLayout.CENTER);
        actions.add(save, BorderLayout.EAST);
        add(actions, BorderLayout.SOUTH);
    }

    void showTask(Task task) {
        stashDraft();
        if (task == null) {
            taskId = null;
            savedValues = null;
            savedDeadline = null;
            return;
        }
        if (!task.getId().equals(taskId)) {
            setFeedback(" ");
        }

        taskId = task.getId();
        TaskDetails details = task.getDetails();
        savedDeadline = task.getDueAt();
        savedValues = List.of(dateText(details.getPlannedStart()), dateText(details.getPlannedEnd()),
                deadlineText(savedDeadline), Objects.toString(details.getEstimateMinutes(), ""),
                details.getPriority().name(), details.getTags(), details.getNotes());
        Draft draft = drafts.get(taskId);
        List<String> fields = draft == null ? savedValues : draft.applyTo(savedValues);
        if (!fields.equals(inputValues())) {
            plannedStart.setText(fields.get(0));
            plannedFinish.setText(fields.get(1));
            deadline.setText(fields.get(2));
            estimateMinutes.setText(fields.get(3));
            priority.setSelectedItem(TaskDetails.Priority.valueOf(fields.get(4)));
            tags.setText(fields.get(5));
            notes.setText(fields.get(6));
        }

        title.setText(task.getTitle());
        title.setToolTipText(task.getTitle());
        actualStart.setText("Actual start: " + format(task.getStartedAt()));
        actualFinish.setText("Actual finish: " + format(task.getCompletedAt()));
        String status = task.isCompleted() ? "Completed" : task.getStartedAt() == null ? "Pending" : "In progress";
        if (task.getStartedAt() != null && task.getCompletedAt() != null
                && !task.getCompletedAt().isBefore(task.getStartedAt())) {
            status += "  ·  Actual time: " + TodoSchedule.durationLabel(
                    Duration.between(task.getStartedAt(), task.getCompletedAt()));
        }
        activity.setText(status);
    }

    void focusBack() {
        back.requestFocusInWindow();
    }

    void setFeedback(String message) {
        feedback.setText(message);
    }

    void markSaved(String id) {
        drafts.remove(id);
        if (id.equals(taskId)) {
            savedValues = inputValues();
            setFeedback("Task details saved.");
        }
    }

    private void save(TodoController controller) {
        if (taskId == null) {
            return;
        }

        try {
            String minutesText = estimateMinutes.getText().strip();
            Integer minutes = minutesText.isEmpty() ? null : Integer.valueOf(minutesText);
            TaskDetails details = new TaskDetails(TaskDate.parse(plannedStart.getText()),
                    TaskDate.parse(plannedFinish.getText()), minutes,
                    (TaskDetails.Priority) priority.getSelectedItem(), tags.getText().strip(), notes.getText());
            String enteredDeadline = deadline.getText().strip();
            Instant dueAt = savedValues.get(2).equals(enteredDeadline) ? savedDeadline : parseDeadline(enteredDeadline);
            controller.saveDetails(taskId, details, dueAt);
        } catch (java.time.format.DateTimeParseException exception) {
            setFeedback("Use yyyy-MM-dd or yyyy-MM-dd HH:mm for dates.");
        } catch (DateTimeException exception) {
            setFeedback(exception.getMessage());
        } catch (NumberFormatException exception) {
            setFeedback("Enter estimated minutes as a whole number.");
        }
    }

    private void stashDraft() {
        if (taskId == null) {
            return;
        }
        List<String> current = inputValues();
        if (current.equals(savedValues)) {
            drafts.remove(taskId);
        } else {
            drafts.put(taskId, new Draft(savedValues, current));
        }
    }

    private List<String> inputValues() {
        return List.of(plannedStart.getText(), plannedFinish.getText(), deadline.getText(),
                estimateMinutes.getText(), ((TaskDetails.Priority) priority.getSelectedItem()).name(),
                tags.getText(), notes.getText());
    }

    private static JPanel section(String name, JPanel content) {
        JPanel section = new JPanel(new BorderLayout());
        section.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(name),
                BorderFactory.createEmptyBorder(12, 14, 14, 14)));
        section.add(content, BorderLayout.NORTH);
        return section;
    }

    private static void field(JPanel fields, String text, JComponent input) {
        JLabel label = new JLabel(text);
        label.setLabelFor(input);
        fields.add(label);
        fields.add(input);
    }

    private static final class Draft {
        private final List<String> base;
        private final List<String> edited;

        private Draft(List<String> base, List<String> edited) {
            this.base = base;
            this.edited = edited;
        }

        private List<String> applyTo(List<String> stored) {
            List<String> result = new ArrayList<>(stored);
            for (int index = 0; index < stored.size(); index++) {
                if (!edited.get(index).equals(base.get(index))) {
                    result.set(index, edited.get(index));
                }
            }
            return result;
        }
    }

    private static String dateText(TaskDate value) {
        return Objects.toString(value, "").replace('T', ' ');
    }

    private static String deadlineText(Instant value) {
        return value == null ? "" : LocalDateTime.ofInstant(value, ZoneId.systemDefault()).toString().replace('T', ' ');
    }

    private static Instant parseDeadline(String text) {
        TaskDate value = TaskDate.parse(text);
        return value == null ? null : value.toDeadline(ZoneId.systemDefault());
    }

    private static String format(Instant value) {
        return value == null ? "—" : ACTUAL.format(value);
    }
}
