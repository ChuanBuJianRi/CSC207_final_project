package view;

import org.json.JSONArray;
import org.json.JSONObject;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolResult;

import javax.swing.*;
import java.awt.*;
import java.util.concurrent.CompletableFuture;

/** Editable creation proposal; the existing tool executes only after confirmation. */
final class AgentDraftCard extends JPanel {
    final JTextField titleField = new JTextField();
    final JTextArea bodyField = new JTextArea(3, 24);
    final JTextField tagsField = new JTextField();
    final JTextField dueField = new JTextField();
    final JButton clearDue = new JButton("Clear");
    private java.time.LocalDateTime confirmedDue;
    final JButton confirm = WorkspaceTheme.primary("Confirm & create");
    final JButton discard = new JButton("Discard");
    final JLabel status = new JLabel(" ");
    final CompletableFuture<AgentToolCall> decision = new CompletableFuture<>();
    private final AgentToolCall proposed;
    private final boolean note;

    AgentDraftCard(AgentToolCall proposed) {
        super(new BorderLayout(0, 10));
        this.proposed = proposed;
        note = "create_note".equals(proposed.getName());
        if (!note && !"add_task".equals(proposed.getName())) {
            throw new IllegalArgumentException("This tool does not support a creation draft.");
        }
        JSONObject arguments = new JSONObject(proposed.getArgumentsJson());
        titleField.setText(text(arguments, "title"));
        if (!note) dueField.setText(arguments.isNull("dueAt") ? "" : text(arguments, "dueAt").replace('T', ' '));
        if (note) {
            bodyField.setText(text(arguments, "markdown"));
            JSONArray tags = arguments.optJSONArray("tags");
            if (arguments.has("tags") && tags == null) throw new IllegalArgumentException("Tags must be an array.");
            java.util.List<String> values = new java.util.ArrayList<>();
            if (tags != null) for (int i = 0; i < tags.length(); i++) values.add(tags.getString(i));
            tagsField.setText(String.join(", ", values));
        }
        setBackground(WorkspaceTheme.TINT);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(WorkspaceTheme.LINE),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        JLabel heading = WorkspaceTheme.label(note ? "New note draft" : "New task draft", 15, WorkspaceTheme.INK);
        heading.setIcon(new WorkspaceIcon(note ? "notes" : "todo", 20, WorkspaceTheme.ACCENT));
        add(heading, BorderLayout.NORTH);

        JPanel fields = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        fields.add(field(note ? "Title" : "Task name", titleField), BorderLayout.NORTH);
        if (note) {
            bodyField.setLineWrap(true);
            bodyField.setWrapStyleWord(true);
            bodyField.setCaretPosition(0);
            bodyField.getAccessibleContext().setAccessibleName("Draft Markdown content");
            fields.add(field("Content (Markdown)", new JScrollPane(bodyField)), BorderLayout.CENTER);
            fields.add(field("Tags (comma-separated)", tagsField), BorderLayout.SOUTH);
        } else {
            dueField.putClientProperty("JTextField.placeholderText", "yyyy-MM-dd HH:mm (optional)");
            dueField.getAccessibleContext().setAccessibleName("Draft due date and time");
            JPanel dateInput = WorkspaceTheme.transparent(new BorderLayout(6, 0));
            dateInput.add(dueField, BorderLayout.CENTER);
            dateInput.add(clearDue, BorderLayout.EAST);
            clearDue.addActionListener(event -> dueField.setText(""));
            JPanel timing = WorkspaceTheme.transparent(new BorderLayout(0, 5));
            timing.add(field("Due date · local time (saved with the task)", dateInput), BorderLayout.NORTH);
            String explanation = "Date only: 23:59. Leave blank for no deadline.";
            String timingNote = arguments.isNull("timingNote") ? "" : text(arguments, "timingNote");
            if (!timingNote.isBlank()) explanation += "\n" + timingNote;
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

    private static String text(JSONObject arguments, String name) {
        if (!arguments.has(name)) return "";
        Object value = arguments.get(name);
        if (!(value instanceof String)) throw new IllegalArgumentException(name + " must be text.");
        return (String) value;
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
        if (decision.isDone()) return;
        String title = titleField.getText().strip();
        if (title.isEmpty()) {
            status.setText("Enter a title before creating.");
            titleField.requestFocusInWindow();
            return;
        }
        JSONObject edited = new JSONObject().put("title", title);
        if (note) {
            java.util.Set<String> tags = new java.util.LinkedHashSet<>();
            for (String tag : tagsField.getText().split(",")) if (!tag.isBlank()) tags.add(tag.strip());
            edited.put("markdown", bodyField.getText()).put("tags", new JSONArray(tags));
        } else {
            try {
                confirmedDue = parseDue(dueField.getText());
            } catch (java.time.DateTimeException error) {
                status.setText("Use a valid date: yyyy-MM-dd HH:mm.");
                dueField.requestFocusInWindow();
                return;
            }
            if (confirmedDue != null) {
                edited.put("dueAt", confirmedDue.toString());
                dueField.setText(confirmedDue.format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")));
            }
        }
        setLocked();
        status.setText("Creating…");
        decision.complete(new AgentToolCall(proposed.getId(), proposed.getName(), edited.toString()));
    }

    static java.time.LocalDateTime parseDue(String value) {
        if (value == null || value.isBlank()) return null;
        String text = value.strip();
        if (text.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return java.time.LocalDate.parse(text).atTime(23, 59);
        }
        return java.time.LocalDateTime.parse(text.replace('T', ' '),
                java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                        .withResolverStyle(java.time.format.ResolverStyle.STRICT));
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
                ? "Task created." : "Task created. Due date set for this session.")
                : "Not created. Draft kept for copying.");
        status.setToolTipText(result.isSuccess() ? null : result.getContent());
    }

    private void setLocked() {
        confirm.setEnabled(false);
        discard.setEnabled(false);
        titleField.setEditable(false);
        bodyField.setEditable(false);
        tagsField.setEditable(false);
        dueField.setEditable(false);
        clearDue.setEnabled(false);
    }
}
