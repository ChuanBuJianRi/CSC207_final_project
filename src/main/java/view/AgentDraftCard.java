package view;

import interface_adapter.agent.CreationDraft;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolResult;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.concurrent.CompletableFuture;

/** Editable creation proposal; the existing tool executes only after confirmation. */
final class AgentDraftCard extends JPanel {
    final JTextField titleField = new JTextField();
    final JTextArea bodyField = new JTextArea(3, 24);
    final JTextField tagsField = new JTextField();
    final DateTimeField dueField = new DateTimeField("Draft due date", true, true);
    private boolean invalidProposedDate;
    final JButton clearDue = new JButton("Clear");
    private java.time.LocalDateTime confirmedDue;
    final JButton confirm = WorkspaceTheme.primary("Confirm & create");
    final JButton discard = new JButton("Discard");
    final JLabel status = new JLabel(" ");
    final CompletableFuture<AgentToolCall> decision = new CompletableFuture<>();
    private final CreationDraft draft;
    private final boolean note;

    AgentDraftCard(AgentToolCall proposed) {
        super(new BorderLayout(0, 10));
        draft = new CreationDraft(proposed);
        note = draft.isNote();
        titleField.setText(draft.title());
        if (note) {
            bodyField.setText(draft.markdown());
            tagsField.setText(draft.tagsText());
        } else {
            try {
                dueField.load(draft.dueText());
            } catch (java.time.DateTimeException error) {
                invalidProposedDate = true;
                status.setText("Choose a valid due date or Clear before creating.");
            }
            dueField.addPropertyChangeListener("dateValue", event -> invalidProposedDate = false);
        }
        setBackground(WorkspaceTheme.TINT);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(WorkspaceTheme.LINE),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        JLabel heading =
                WorkspaceTheme.label(
                        note ? "New note draft" : "New task draft", 15, WorkspaceTheme.INK);
        heading.setIcon(new WorkspaceIcon(note ? "notes" : "todo", 20, WorkspaceTheme.ACCENT));
        add(heading, BorderLayout.NORTH);

        JPanel fields = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        fields.add(field(note ? "Title" : "Task name", titleField), BorderLayout.NORTH);
        if (note) {
            bodyField.setLineWrap(true);
            bodyField.setWrapStyleWord(true);
            bodyField.setCaretPosition(0);
            bodyField.getAccessibleContext().setAccessibleName("Draft Markdown content");
            fields.add(
                    field("Content (Markdown)", new JScrollPane(bodyField)), BorderLayout.CENTER);
            fields.add(field("Tags (comma-separated)", tagsField), BorderLayout.SOUTH);
        } else {
            dueField.getAccessibleContext().setAccessibleName("Draft due date and time");
            JPanel dateInput = WorkspaceTheme.transparent(new BorderLayout(6, 0));
            dateInput.add(dueField, BorderLayout.CENTER);
            dateInput.add(clearDue, BorderLayout.EAST);
            clearDue.addActionListener(
                    event -> {
                        dueField.setValue(null);
                        invalidProposedDate = false;
                    });
            JPanel timing = WorkspaceTheme.transparent(new BorderLayout(0, 5));
            timing.add(
                    field("Due date · local time (saved with the task)", dateInput),
                    BorderLayout.NORTH);
            String explanation =
                    "Scroll to choose a date and hour, select End of day, or Clear the deadline.";
            String timingNote = draft.timingNote();
            if (!timingNote.isBlank()) {
                explanation += "\n" + timingNote;
            }
            dueField.setToolTipText(explanation);
            fields.add(timing, BorderLayout.CENTER);
        }
        JScrollPane formScroll = new JScrollPane(fields);
        formScroll.setBorder(BorderFactory.createEmptyBorder());
        formScroll.setOpaque(false);
        formScroll.getViewport().setOpaque(false);
        formScroll.getVerticalScrollBar().setUnitIncrement(16);
        add(formScroll, BorderLayout.CENTER);

        JPanel footer = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        status.setForeground(WorkspaceTheme.MUTED);
        status.setFont(status.getFont().deriveFont(12f));
        status.putClientProperty("html.disable", Boolean.TRUE);
        JPanel actions = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.add(discard);
        actions.add(confirm);
        footer.add(status, BorderLayout.NORTH);
        footer.add(actions, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        confirm.addActionListener(event -> confirm());
        discard.addActionListener(event -> cancel());
    }

    private static JPanel field(String name, JComponent component) {
        JPanel row = WorkspaceTheme.transparent(new BorderLayout(0, 4));
        JLabel label = new JLabel(name);
        label.setLabelFor(component);
        component.getAccessibleContext().setAccessibleName("Draft " + name);
        row.add(label, BorderLayout.NORTH);
        row.add(component, BorderLayout.CENTER);
        return row;
    }

    private void confirm() {
        if (decision.isDone()) {
            return;
        }
        String title = titleField.getText().strip();
        if (title.isEmpty()) {
            status.setText("Enter a title before creating.");
            titleField.requestFocusInWindow();
            return;
        }
        if (!note) {
            if (invalidProposedDate) {
                status.setText("Choose a valid due date or Clear before creating.");
                return;
            }
            try {
                confirmedDue = CreationDraft.parseDue(dueField.valueText());
            } catch (java.time.DateTimeException error) {
                status.setText(error.getMessage());
                dueField.requestFocusInWindow();
                return;
            }
        }
        AgentToolCall approved = draft.approve(title, bodyField.getText(), tagsField.getText(), confirmedDue);
        setLocked();
        status.setText("Creating…");
        decision.complete(approved);
    }

    static java.time.LocalDateTime parseDue(String value) {
        return CreationDraft.parseDue(value);
    }

    java.time.LocalDateTime confirmedDue() { return confirmedDue; }

    void cancel() {
        if (!decision.isDone()) {
            setLocked();
            status.setText("Discarded. Nothing was saved.");
            decision.complete(null);
        }
    }

    void showResult(AgentToolResult result) {
        status.setText(result.isSuccess() ? (note ? "Note created." : confirmedDue == null
                ? "Task created." : "Task created. Deadline saved.")
                : "Not created. Draft kept for copying.");
        status.setToolTipText(result.isSuccess() ? null : result.getContent());
    }

    private void setLocked() {
        confirm.setEnabled(false);
        discard.setEnabled(false);
        titleField.setEditable(false);
        bodyField.setEditable(false);
        tagsField.setEditable(false);
        dueField.setEnabled(false);
        clearDue.setEnabled(false);
    }
}
