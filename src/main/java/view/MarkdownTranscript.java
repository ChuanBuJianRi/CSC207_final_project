package view;

import javax.swing.BorderFactory;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/**
 * A chat transcript that renders assistant messages as Markdown while keeping
 * streamed updates smooth and scrollable.
 */
public final class MarkdownTranscript extends JPanel {
    private final JEditorPane pane = new JEditorPane();
    private final JScrollPane scroll;
    private final Timer renderTimer;
    private final List<Entry> entries = new ArrayList<>();
    private Entry streamingEntry;
    private AgentDraftCard draft;
    private ChatCreationReview creationReview;
    private java.util.function.BiConsumer<String, java.time.LocalDateTime> taskCreatedListener;

    public void setTaskCreatedListener(java.util.function.BiConsumer<String, java.time.LocalDateTime> listener) {
        taskCreatedListener = listener;
    }

    boolean applyTaskCreation(String id, java.time.LocalDateTime due) {
        if (taskCreatedListener == null) return false;
        taskCreatedListener.accept(id, due);
        return true;
    }

    public MarkdownTranscript() {
        super(new BorderLayout());
        pane.setContentType("text/html");
        pane.setEditable(false);
        pane.setBorder(BorderFactory.createEmptyBorder());
        pane.setBackground(Color.WHITE);
        pane.getAccessibleContext().setAccessibleName("Agent conversation");
        MarkdownRenderer.installLinkHandler(pane);
        scroll = new JScrollPane(pane);
        add(scroll, BorderLayout.CENTER);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
                cancelCreationReview();
            }
        });
        renderTimer = new Timer(80, event -> renderNow());
        renderTimer.setRepeats(false);
        renderNow();
    }

    public void addUserMessage(String text) {
        addEntry("You", text == null ? "" : text, false, false);
        renderNow();
    }

    public void addQuotedMessage(String noteTitle, String text) {
        String title = noteTitle == null || noteTitle.isBlank() ? "note" : noteTitle;
        addEntry("Quoted", "From \"" + title + "\":\n" + (text == null ? "" : text),
                false, false);
        renderNow();
    }

    public void addErrorMessage(String text) {
        addEntry("Error", text == null ? "" : text, false, true);
        renderNow();
    }

    public void beginAssistantMessage() {
        if (streamingEntry != null) {
            streamingEntry.streaming = false;
        }
        streamingEntry = new Entry("Agent", true, false, true);
        entries.add(streamingEntry);
        renderNow();
    }

    public void appendChunk(String chunk) {
        if (chunk == null || chunk.isEmpty()) {
            return;
        }
        if (streamingEntry == null) {
            beginAssistantMessage();
        }
        streamingEntry.text.append(chunk);
        renderTimer.restart();
    }

    public void finishAssistantMessage(String finalResponse, String error) {
        Entry entry = streamingEntry;
        if (entry == null) {
            entry = new Entry("Agent", true, false);
            entries.add(entry);
        }
        if (error != null && !error.isBlank()) {
            if (entry.text.length() > 0) {
                entry.text.append("\n\n");
            }
            entry.text.append(error);
            entry.error = true;
        } else {
            String response = finalResponse == null ? "" : finalResponse;
            if (entry.text.length() == 0) {
                entry.text.append(response.isBlank() ? "(no response)" : response);
            } else if (!response.isEmpty() && !entry.text.toString().endsWith(response)) {
                entry.text.append("\n").append(response);
            }
        }
        entry.streaming = false;
        streamingEntry = null;
        renderTimer.stop();
        renderNow();
    }

    public void clear() {
        cancelCreationReview();
        if (draft != null) { remove(draft); draft = null; }
        renderTimer.stop();
        entries.clear();
        streamingEntry = null;
        renderNow();
        revalidate();
        repaint();
    }

    public use_case.agent.AgentCreationReview newCreationReview() {
        cancelCreationReview();
        creationReview = new ChatCreationReview(this);
        return creationReview;
    }

    private void cancelCreationReview() {
        if (creationReview != null) creationReview.cancel();
    }

    void showDraft(AgentDraftCard card) {
        if (draft != null) {
            addEntry("Draft", draft.status.getText() + " " + draft.titleField.getText(), false, false);
            remove(draft);
        }
        draft = card;
        add(card, BorderLayout.SOUTH);
        renderNow();
        revalidate();
        repaint();
    }

    @Override public void doLayout() {
        if (draft != null) {
            draft.setPreferredSize(null);
            java.awt.Dimension natural = draft.getPreferredSize();
            draft.setPreferredSize(new java.awt.Dimension(natural.width,
                    Math.min(natural.height, Math.max(160, getHeight() * 3 / 4))));
        }
        super.doLayout();
    }

    /**
     * Raw text used by tests and accessibility; the visual view renders
     * Markdown instead.
     */
    public String getText() {
        StringBuilder builder = new StringBuilder();
        for (Entry entry : entries) {
            builder.append(entry.speaker).append(": ").append(entry.text).append("\n\n");
        }
        return builder.toString();
    }

    public String getHtml() {
        return pane.getText();
    }

    private void addEntry(String speaker, String text, boolean assistant, boolean error) {
        Entry entry = new Entry(speaker, assistant, error);
        entry.text.append(text);
        entries.add(entry);
    }

    private void renderNow() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(this::renderNow);
            return;
        }
        JScrollBar bar = scroll.getVerticalScrollBar();
        boolean followBottom = bar.getValue() + bar.getVisibleAmount()
                >= bar.getMaximum() - 24 || entries.size() <= 1;
        pane.setText(buildHtml());
        if (followBottom) {
            SwingUtilities.invokeLater(() ->
                    bar.setValue(bar.getMaximum()));
        }
    }

    private String buildHtml() {
        StringBuilder html = new StringBuilder("<html><head><style>")
                .append("body { font-family: sans-serif; font-size: 13px; color: #1e293b; }")
                .append("p { margin: 4px 0; }")
                .append("h1, h2, h3 { color: #0f172a; }")
                .append("pre { background-color: #f1f5f9; padding: 6px; }")
                .append("code { background-color: #f1f5f9; }")
                .append("blockquote { color: #475569; }")
                .append("</style></head><body>");
        for (Entry entry : entries) {
            String background = entry.error ? "#fef2f2"
                    : "You".equals(entry.speaker) ? "#f8fafc"
                    : "Quoted".equals(entry.speaker) ? "#fffbeb" : "#ffffff";
            html.append("<table width='100%' cellpadding='7' cellspacing='0' border='0'>")
                    .append("<tr><td bgcolor='").append(background).append("'>")
                    .append("<font color='").append(entry.error ? "#b91c1c" : "#64748b")
                    .append("'><b>").append(entry.speaker).append("</b></font><br>");
            if (entry.error) {
                html.append("<font color='#b91c1c'>")
                        .append(escapeHtml(entry.text.toString()).replace("\n", "<br>"))
                        .append("</font>");
            } else if (entry.assistant) {
                html.append(MarkdownRenderer.toHtml(entry.text.toString()));
            } else {
                html.append(escapeHtml(entry.text.toString()).replace("\n", "<br>"));
            }
            if (entry.streaming) {
                html.append("<font color='#2563eb'> ▍</font>");
            }
            html.append("</td></tr></table><br>");
        }
        return html.append("</body></html>").toString();
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static final class Entry {
        private final String speaker;
        private final boolean assistant;
        private boolean error;
        private boolean streaming;
        private final StringBuilder text = new StringBuilder();

        private Entry(String speaker, boolean assistant, boolean error) {
            this.speaker = speaker;
            this.assistant = assistant;
            this.error = error;
        }

        private Entry(String speaker, boolean assistant, boolean error, boolean streaming) {
            this(speaker, assistant, error);
            this.streaming = streaming;
        }
    }
}
