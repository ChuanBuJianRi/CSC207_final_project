package view;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import interface_adapter.todo.TodoController;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.RoundRectangle2D;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The selected task's editable planning fields and recorded times.
 */
final class TodoDetailsPanel extends JPanel {
    enum UnsavedDecision { SAVE, DISCARD, CANCEL }

    private static final int TITLE_FIELD = 7;
    private static final int DEADLINE_FIELD = 2;
    private static final int COLUMN_GAP = 16;
    private static final int TWO_COLUMN_WIDTH = 700;
    private static final DateTimeFormatter ACTUAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private final JButton back = new JButton("Back to tasks");
    private final JTextField title = new JTextField();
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
    private final JTextArea notes = new JTextArea(5, 20);
    private final TodoController controller;

    private String taskId;
    private Instant savedDeadline;
    private List<String> savedValues;

    TodoDetailsPanel(TodoController controller, Runnable goBack) {
        super(new BorderLayout(0, 18));
        setBackground(WorkspaceTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        this.controller = controller;
        back.addActionListener(event -> goBack.run());
        JButton save = WorkspaceTheme.primary("Save details");
        save.addActionListener(event -> save());
        JPanel navigation = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        navigation.add(back, BorderLayout.WEST);
        navigation.add(save, BorderLayout.EAST);

        JLabel titleLabel = WorkspaceTheme.label("Task title", 16, WorkspaceTheme.INK);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD));
        titleLabel.setLabelFor(title);
        JPanel titleRow = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        titleRow.add(titleLabel, BorderLayout.WEST);
        titleRow.add(title, BorderLayout.CENTER);
        activity.setForeground(WorkspaceTheme.MUTED);
        feedback.setForeground(WorkspaceTheme.MUTED);
        feedback.setVisible(false);
        JPanel taskSummary = WorkspaceTheme.transparent(new BorderLayout(0, 6));
        taskSummary.add(titleRow, BorderLayout.NORTH);
        taskSummary.add(activity, BorderLayout.CENTER);
        taskSummary.add(feedback, BorderLayout.SOUTH);
        JPanel heading = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        heading.add(navigation, BorderLayout.NORTH);
        heading.add(new DetailCard(taskSummary), BorderLayout.CENTER);
        add(heading, BorderLayout.NORTH);

        JPanel scheduleFields = WorkspaceTheme.transparent(new GridLayout(0, 2, 12, 12));
        scheduleFields.add(field("Planned start", plannedStart));
        scheduleFields.add(field("Planned finish", plannedFinish));
        scheduleFields.add(field("Deadline", deadline));
        scheduleFields.add(field("Estimate (minutes)", estimateMinutes));
        String dateHint = "Use yyyy-MM-dd or yyyy-MM-dd HH:mm";
        plannedStart.setToolTipText(dateHint);
        plannedFinish.setToolTipText(dateHint);
        deadline.setToolTipText(dateHint + ". A date-only deadline is due at 23:59.");

        JPanel scheduleHints = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 3));
        scheduleHints.add(WorkspaceTheme.label(dateHint, 12, WorkspaceTheme.MUTED));
        scheduleHints.add(WorkspaceTheme.label("Date-only deadlines are due at 23:59.", 12, WorkspaceTheme.MUTED));
        JPanel actualTimes = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 5));
        actualStart.setForeground(WorkspaceTheme.MUTED);
        actualFinish.setForeground(WorkspaceTheme.MUTED);
        actualTimes.add(actualStart);
        actualTimes.add(actualFinish);
        JPanel schedule = WorkspaceTheme.transparent(new BorderLayout(0, 14));
        schedule.add(scheduleHints, BorderLayout.NORTH);
        schedule.add(scheduleFields, BorderLayout.CENTER);
        schedule.add(actualTimes, BorderLayout.SOUTH);

        JPanel organizationFields = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 12));
        organizationFields.add(field("Priority", priority));
        tags.setToolTipText("Separate tags with commas.");
        organizationFields.add(field("Tags", tags));
        notes.setLineWrap(true);
        notes.setWrapStyleWord(true);
        notes.setMargin(new Insets(8, 10, 8, 10));
        JScrollPane notesScroll = new JScrollPane(notes);
        notesScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JLabel notesLabel = new JLabel("Notes");
        notesLabel.setLabelFor(notes);
        JPanel notesArea = WorkspaceTheme.transparent(new BorderLayout(0, 6));
        notesArea.add(notesLabel, BorderLayout.NORTH);
        notesArea.add(notesScroll, BorderLayout.CENTER);
        JPanel organization = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        organization.add(organizationFields, BorderLayout.NORTH);
        organization.add(notesArea, BorderLayout.CENTER);

        DetailColumns columns = new DetailColumns(section("Schedule", schedule), section("Organization", organization));
        JScrollPane scroll = new JScrollPane(columns, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(WorkspaceTheme.BG);
        scroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent event) {
                columns.updateWidth(scroll.getViewport().getExtentSize().width);
            }
        });
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);
    }

    void showTask(Task task) {
        if (task == null) {
            taskId = null;
            savedValues = null;
            savedDeadline = null;
            return;
        }
        boolean sameTask = task.getId().equals(taskId);
        List<String> previous = sameTask ? savedValues : null;
        List<String> input = inputValues();
        if (!sameTask) {
            setFeedback(" ");
        }

        taskId = task.getId();
        TaskDetails details = task.getDetails();
        savedDeadline = task.getDueAt();
        savedValues = List.of(dateText(details.getPlannedStart()), dateText(details.getPlannedEnd()),
                deadlineText(savedDeadline), Objects.toString(details.getEstimateMinutes(), ""),
                details.getPriority().name(), details.getTags(), details.getNotes(), task.getTitle());
        List<String> fields = previous == null ? savedValues : mergeDraft(previous, input, savedValues);
        if (!fields.equals(input)) {
            plannedStart.setText(fields.get(0));
            plannedFinish.setText(fields.get(1));
            deadline.setText(fields.get(2));
            estimateMinutes.setText(fields.get(3));
            priority.setSelectedItem(TaskDetails.Priority.valueOf(fields.get(4)));
            tags.setText(fields.get(5));
            notes.setText(fields.get(6));
            title.setText(fields.get(TITLE_FIELD));
        }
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
        feedback.setVisible(!message.isBlank());
    }

    void markSaved(String id) {
        if (id.equals(taskId)) {
            savedValues = inputValues();
            setFeedback("Task details saved.");
        }
    }

    private boolean save() {
        if (taskId == null) {
            return true;
        }

        try {
            String minutesText = estimateMinutes.getText().strip();
            Integer minutes = minutesText.isEmpty() ? null : Integer.valueOf(minutesText);
            TaskDetails details = new TaskDetails(TaskDate.parse(plannedStart.getText()),
                    TaskDate.parse(plannedFinish.getText()), minutes,
                    (TaskDetails.Priority) priority.getSelectedItem(), tags.getText().strip(), notes.getText());
            String enteredDeadline = deadline.getText().strip();
            Instant dueAt = savedValues.get(DEADLINE_FIELD).equals(enteredDeadline)
                    ? savedDeadline : parseDeadline(enteredDeadline);
            String editedTitle = title.getText();
            controller.saveDetails(taskId, details, dueAt,
                    editedTitle.equals(savedValues.get(TITLE_FIELD)) ? null : editedTitle);
            return !hasUnsavedChanges();
        } catch (java.time.format.DateTimeParseException exception) {
            setFeedback("Use yyyy-MM-dd or yyyy-MM-dd HH:mm for dates.");
        } catch (DateTimeException exception) {
            setFeedback(exception.getMessage());
        } catch (NumberFormatException exception) {
            setFeedback("Enter estimated minutes as a whole number.");
        }
        return false;
    }

    boolean confirmLeave(Supplier<UnsavedDecision> prompt) {
        if (!hasUnsavedChanges()) {
            return true;
        }
        UnsavedDecision decision = prompt.get();
        return decision == UnsavedDecision.DISCARD || (decision == UnsavedDecision.SAVE && save());
    }

    static UnsavedDecision askAboutUnsavedChanges(Component parent) {
        UnsavedChangesDialog dialog = new UnsavedChangesDialog(SwingUtilities.getWindowAncestor(parent));
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
        return dialog.decision;
    }

    private static final class UnsavedChangesDialog extends JDialog {
        private UnsavedDecision decision = UnsavedDecision.CANCEL;

        private UnsavedChangesDialog(Window owner) {
            super(owner, "Task details", Dialog.ModalityType.DOCUMENT_MODAL);
            setDefaultCloseOperation(DISPOSE_ON_CLOSE);
            setResizable(false);

            JPanel message = WorkspaceTheme.transparent(new BorderLayout(0, 8));
            message.add(WorkspaceTheme.label("Save changes before leaving?", 22, WorkspaceTheme.INK), BorderLayout.NORTH);
            message.add(WorkspaceTheme.label("Discarding will remove your unsaved edits.", 13, WorkspaceTheme.MUTED),
                    BorderLayout.CENTER);

            JButton discard = new JButton("Discard");
            discard.addActionListener(event -> closeWith(UnsavedDecision.DISCARD));
            JButton cancel = new JButton("Cancel");
            cancel.addActionListener(event -> dispose());
            JButton save = WorkspaceTheme.primary("Save");
            save.addActionListener(event -> closeWith(UnsavedDecision.SAVE));

            JPanel confirmation = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.TRAILING, 8, 0));
            confirmation.add(cancel);
            confirmation.add(save);
            JPanel actions = WorkspaceTheme.transparent(new BorderLayout(8, 0));
            actions.add(discard, BorderLayout.WEST);
            actions.add(confirmation, BorderLayout.EAST);

            JPanel body = new JPanel(new BorderLayout(0, 16));
            body.setBackground(WorkspaceTheme.BG);
            body.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
            body.add(new DetailCard(message), BorderLayout.CENTER);
            body.add(actions, BorderLayout.SOUTH);
            setContentPane(body);
            getRootPane().setDefaultButton(cancel);
            getRootPane().registerKeyboardAction(event -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                    JComponent.WHEN_IN_FOCUSED_WINDOW);
            pack();
            SwingUtilities.invokeLater(cancel::requestFocusInWindow);
        }

        private void closeWith(UnsavedDecision choice) {
            decision = choice;
            dispose();
        }
    }

    private boolean hasUnsavedChanges() {
        return taskId != null && !inputValues().equals(savedValues);
    }

    private List<String> inputValues() {
        return List.of(plannedStart.getText(), plannedFinish.getText(), deadline.getText(),
                estimateMinutes.getText(), ((TaskDetails.Priority) priority.getSelectedItem()).name(),
                tags.getText(), notes.getText(), title.getText());
    }

    private static JPanel section(String name, JPanel content) {
        JLabel heading = WorkspaceTheme.label(name, 16, WorkspaceTheme.INK);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD));
        JPanel section = WorkspaceTheme.transparent(new BorderLayout(0, 14));
        section.add(heading, BorderLayout.NORTH);
        section.add(content, BorderLayout.CENTER);
        return new DetailCard(section);
    }

    private static JPanel field(String text, JComponent input) {
        JLabel label = new JLabel(text);
        label.setLabelFor(input);
        JPanel field = WorkspaceTheme.transparent(new BorderLayout(0, 5));
        field.add(label, BorderLayout.NORTH);
        field.add(input, BorderLayout.CENTER);
        return field;
    }

    private static final class DetailCard extends JPanel {
        private DetailCard(JPanel content) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
            add(content, BorderLayout.NORTH);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D canvas = (Graphics2D) graphics.create();
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D outline = new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, 16, 16);
            canvas.setColor(WorkspaceTheme.SURFACE);
            canvas.fill(outline);
            canvas.setColor(WorkspaceTheme.LINE);
            canvas.draw(outline);
            canvas.dispose();
        }
    }

    private static final class DetailColumns extends JPanel implements Scrollable {
        private final GridBagLayout grid = new GridBagLayout();
        private final JPanel schedule;
        private final JPanel organization;
        private boolean sideBySide;

        private DetailColumns(JPanel schedule, JPanel organization) {
            this.schedule = schedule;
            this.organization = organization;
            setLayout(grid);
            setOpaque(false);
            add(schedule);
            add(organization);
            arrange(false);
        }

        private void updateWidth(int width) {
            boolean wide = width >= TWO_COLUMN_WIDTH;
            if (wide != sideBySide) {
                arrange(wide);
                revalidate();
            }
        }

        private void arrange(boolean wide) {
            sideBySide = wide;
            GridBagConstraints position = new GridBagConstraints();
            position.weightx = 1;
            position.anchor = GridBagConstraints.FIRST_LINE_START;
            position.fill = GridBagConstraints.HORIZONTAL;
            position.gridx = 0;
            position.gridy = 0;
            position.insets = wide ? new Insets(0, 0, 0, COLUMN_GAP) : new Insets(0, 0, COLUMN_GAP, 0);
            grid.setConstraints(schedule, position);
            position.gridx = wide ? 1 : 0;
            position.gridy = wide ? 0 : 1;
            position.insets = new Insets(0, 0, 0, 0);
            grid.setConstraints(organization, position);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 18;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Math.max(18, visibleRect.height - 18);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    private static List<String> mergeDraft(List<String> previous, List<String> input, List<String> stored) {
        List<String> result = new ArrayList<>(stored);
        for (int index = 0; index < stored.size(); index++) {
            if (!input.get(index).equals(previous.get(index))) {
                result.set(index, input.get(index));
            }
        }
        return result;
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
