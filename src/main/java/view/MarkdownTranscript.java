package view;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * A chat transcript that renders assistant messages as Markdown while keeping
 * streamed updates smooth and scrollable.
 */
public final class MarkdownTranscript extends JPanel {
    private final JEditorPane pane = new JEditorPane();
    private final JScrollPane scroll;
    private final java.awt.CardLayout cards = new java.awt.CardLayout();
    private final JPanel conversation = new JPanel(cards);
    private java.util.function.Consumer<String> suggestionHandler = text -> { };
    private final java.util.Hashtable<java.net.URL, java.awt.Image> imageCache = new java.util.Hashtable<>();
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
        if (taskCreatedListener == null) {
            return false;
        }
        taskCreatedListener.accept(id, due);
        return true;
    }

    public MarkdownTranscript() {
        super(new BorderLayout());
        pane.setContentType("text/html");
        pane.setEditable(false);
        setOpaque(false);
        pane.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));
        pane.setBackground(WorkspaceTheme.BG);
        pane.getAccessibleContext().setAccessibleName("Agent conversation");
        MarkdownRenderer.installLinkHandler(pane);
        scroll = new JScrollPane(pane);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        conversation.setOpaque(false);
        conversation.add(scroll, "messages");
        conversation.add(welcome(), "welcome");
        add(conversation, BorderLayout.CENTER);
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
        addUserMessage(text, List.of());
    }

    public void addUserMessage(String text, List<use_case.agent.AgentImage> images) {
        Entry entry = new Entry("You", false, false);
        entry.text.append(text == null ? "" : text);
        for (use_case.agent.AgentImage image : images) {
            java.awt.image.BufferedImage thumb = ChatImages.thumbnail(image, 180, 120);
            if (thumb == null) {
                continue;
            }
            try {
                java.net.URL url =
                        new java.net.URL("file:/studydesk-chat/" + java.util.UUID.randomUUID());
                imageCache.put(url, thumb);
                entry.imageHtml.append("<img src='").append(url).append("' width='")
                        .append(thumb.getWidth()).append("' height='").append(thumb.getHeight())
                        .append("' alt='").append(escapeHtml(image.getName()).replace("'", "&#39;"))
                        .append("'> &nbsp; ");
                entry.imageNames.add(image.getName());
            } catch (java.net.MalformedURLException exception) { throw new IllegalStateException(exception); }
        }
        entries.add(entry);
        renderNow();
    }

    void setSuggestionHandler(java.util.function.Consumer<String> handler) { suggestionHandler = handler; }

    private JPanel welcome() {
        JPanel center = WorkspaceTheme.transparent(new java.awt.GridBagLayout());
        JPanel content = WorkspaceTheme.transparent(new java.awt.GridBagLayout());
        java.awt.GridBagConstraints position = new java.awt.GridBagConstraints();
        position.gridx = 0;
        position.gridy = 0;
        position.insets = new java.awt.Insets(0, 0, 16, 0);
        javax.swing.JLabel mark = WorkspaceTheme.label("✦", 44, WorkspaceTheme.ACCENT);
        content.add(mark, position);
        position.gridy++;
        content.add(
                WorkspaceTheme.label("What would you like to work on?", 26, WorkspaceTheme.INK),
                position);
        position.gridy++;
        content.add(WorkspaceTheme.label("Talk through your notes, make a plan, or share an image.",
                14, WorkspaceTheme.MUTED), position);
        position.gridy++;
        position.insets = new java.awt.Insets(16, 0, 0, 0);
        JPanel suggestions = WorkspaceTheme.transparent(new java.awt.GridLayout(1, 3, 10, 0));
        String[][] items = {{"Explain a concept", "Help me understand a concept from my notes."},
                {"Plan my next step", "Help me plan what to work on next."},
                {"Review an image", "Help me understand this image."}};
        for (String[] item : items) {
            javax.swing.JButton button = new javax.swing.JButton(item[0]);
            button.setMargin(new java.awt.Insets(12, 16, 12, 16));
            button.addActionListener(event -> suggestionHandler.accept(item[1]));
            suggestions.add(button);
        }
        content.add(suggestions, position);
        center.add(content);
        return center;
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
        if (draft != null) {
            remove(draft);
            draft = null;
        }
        renderTimer.stop();
        entries.clear();
        imageCache.clear();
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
        if (creationReview != null) {
            creationReview.cancel();
        }
    }

    void showDraft(AgentDraftCard card) {
        if (draft != null) {
            addEntry(
                    "Draft",
                    draft.status.getText() + " " + draft.titleField.getText(),
                    false,
                    false);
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
            for (String name : entry.imageNames) {
                builder.append("[Image: ").append(name).append("]\n");
            }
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
        pane.getDocument().putProperty("imageCache", imageCache);
        pane.setText(buildHtml());
        cards.show(conversation, entries.isEmpty() ? "welcome" : "messages");
        if (followBottom) {
            SwingUtilities.invokeLater(() ->
                    bar.setValue(bar.getMaximum()));
        }
    }

    private String buildHtml() {
        StringBuilder html =
                new StringBuilder("<html><head><style>")
                        .append(
                                "body { font-family: sans-serif; font-size: 12px; color: #1c2c46;"
                                    + " margin: 0; }")
                        .append("p { margin: 8px 0; }")
                        .append("h1, h2, h3 { color: #0f172a; }")
                        .append("pre { background-color: #f1f5f9; padding: 6px; }")
                        .append("code { background-color: #f1f5f9; }")
                        .append("blockquote { color: #475569; }")
                        .append("</style></head><body>");
        for (Entry entry : entries) {
            String background = entry.error ? "#fef2f2"
                    : "You".equals(entry.speaker) ? "#eaf0fc"
                    : "Quoted".equals(entry.speaker) ? "#fffbeb" : "#ffffff";
            html.append("<table width='100%' cellpadding='16' cellspacing='0' border='0'>")
                    .append("<tr><td bgcolor='")
                    .append(background)
                    .append("'>")
                    .append("<font color='")
                    .append(entry.error ? "#b91c1c" : "#64748b")
                    .append("' size='3'><b>")
                    .append(
                            entry.assistant
                                    ? "STUDY ASSISTANT"
                                    : entry.speaker.toUpperCase(java.util.Locale.ROOT))
                    .append("</b></font><br><br>");
            if (entry.imageHtml.length() > 0) {
                html.append(entry.imageHtml).append("<br><br>");
            }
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
                html.append(entry.text.length() == 0 ? "<font color='#64748b'>Thinking…</font>"
                        : "<font color='#2563eb'> ▍</font>");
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
        private final StringBuilder imageHtml = new StringBuilder();
        private final List<String> imageNames = new ArrayList<>();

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
