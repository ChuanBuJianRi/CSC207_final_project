package view;

import entity.Note;
import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A compact agent assistant scoped to the note currently open in the Notes tab.
 */
public final class NotesAgentPanel extends JPanel {
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color ERROR = new Color(185, 28, 28);
    private static final int MAX_QUOTE_CHARS = 8_000;

    private final AgentController agentController;
    private final AgentRequestRunner requests;

    final JComboBox<String> modelBox = new ModelPicker();
    final ChatComposer composer = new ChatComposer();
    final JLabel contextLabel = new JLabel("No note selected.");
    final JLabel statusLabel = new JLabel(" ");
    final MarkdownTranscript transcript = new MarkdownTranscript();
    final JTextArea input = composer.input;
    final JButton sendButton = composer.sendButton;
    final JButton summarizeButton = new JButton("Summarize");
    final JButton rewriteButton = new JButton("Rewrite");
    final JButton tagsButton = new JButton("Generate tags");
    final JButton continueButton = new JButton("Continue");
    final JButton explainButton = new JButton("Explain");
    final JButton closeButton = new JButton("×");

    private final List<String> pendingQuotes = new ArrayList<>();
    private Runnable closeAction;

    private ActivityListener activityListener;
    private Note currentNote;
    private boolean dirty;
    private boolean busy;

    @FunctionalInterface
    public interface ActivityListener {
        void agentActivityChanged(boolean busy);
    }

    public NotesAgentPanel(AgentController agentController, AgentViewModel agentViewModel) {
        this(agentController, agentViewModel, null);
    }

    public NotesAgentPanel(AgentController agentController, AgentViewModel agentViewModel,
                           String defaultModel) {
        this.agentController = agentController;
        this.requests = new AgentRequestRunner(agentController, agentViewModel);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(24, 28, 24, 28));
        setPreferredSize(new Dimension(900, 780));
        setMinimumSize(new Dimension(680, 520));

        add(buildHeader(), BorderLayout.NORTH);
        add(buildTranscript(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        summarizeButton.addActionListener(event -> sendQuick(
                "Summarize this note.", summarizePrompt(currentNote)));
        rewriteButton.addActionListener(event -> sendQuick(
                "Rewrite this note.", rewritePrompt(currentNote)));
        tagsButton.addActionListener(event -> sendQuick(
                "Generate tags for this note.", tagsPrompt(currentNote)));
        continueButton.addActionListener(event -> sendQuick(
                "Continue this note.", continuePrompt(currentNote)));
        explainButton.addActionListener(event -> sendQuick(
                "Explain this note.", explainPrompt(currentNote)));
        composer.onSend(this::sendFreeForm);
        transcript.setSuggestionHandler(
                text -> {
                    if (canUseAgent()) {
                        input.setText(text);
                        input.requestFocusInWindow();
                    }
                });
        agentViewModel.addPropertyChangeListener(event -> {
            if (AgentViewModel.STREAM_CHUNK.equals(event.getPropertyName())) {
                String chunk = (String) event.getNewValue();
                if (SwingUtilities.isEventDispatchThread()) {
                    transcript.appendChunk(chunk);
                } else {
                    SwingUtilities.invokeLater(() -> transcript.appendChunk(chunk));
                }
            }
        });

        modelBox.setEditable(true);
        if (defaultModel != null && !defaultModel.isBlank()) {
            modelBox.getEditor().setItem(defaultModel);
        }
        updateControls();
    }

    public void setActivityListener(ActivityListener listener) {
        this.activityListener = listener;
    }

    public void setCloseAction(Runnable closeAction) {
        this.closeAction = closeAction;
    }

    private void notifyActivity(boolean busy) {
        if (activityListener != null) {
            activityListener.agentActivityChanged(busy);
        }
    }

    /**
     * Updates the note and dirty state the agent should work with.
     */
    public void setContext(Note note, boolean dirty) {
        String previousId = currentNote == null ? null : currentNote.getId();
        String newId = note == null ? null : note.getId();
        if (!Objects.equals(previousId, newId) && !busy) {
            transcript.clear();
            agentController.clearConversation();
            pendingQuotes.clear();
            composer.clear();
        }
        this.currentNote = note;
        this.dirty = dirty;
        updateControls();
    }

    public void setTaskCreatedListener(java.util.function.BiConsumer<String, java.time.LocalDateTime> listener) {
        transcript.setTaskCreatedListener(listener);
    }

    /**
     * Adds a quoted selection to the pending context for the next agent message.
     */
    void addQuote(String noteTitle, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String quote = text.strip();
        if (quote.length() > MAX_QUOTE_CHARS) {
            quote = quote.substring(0, MAX_QUOTE_CHARS) + "\n[quote truncated]";
        }
        pendingQuotes.add(quote);
        transcript.addQuotedMessage(noteTitle, quote);
        setStatus("Quote attached. Ask the agent about it.", false);
        if (input.isEnabled()) {
            input.requestFocusInWindow();
        }
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(0, 6));
        header.setOpaque(false);
        contextLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
        contextLabel.setForeground(MUTED);
        JPanel titleRow = new JPanel(new BorderLayout(6, 0));
        titleRow.setOpaque(false);
        titleRow.add(contextLabel, BorderLayout.CENTER);
        closeButton.setToolTipText("Close agent panel");
        closeButton.setFocusable(false);
        closeButton.setMargin(new Insets(0, 6, 0, 6));
        closeButton.getAccessibleContext().setAccessibleName("Close agent panel");
        closeButton.addActionListener(event -> {
            if (closeAction != null) {
                closeAction.run();
            }
        });
        titleRow.add(closeButton, BorderLayout.EAST);
        header.add(titleRow, BorderLayout.NORTH);

        JPanel controls = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 0, 8));
        controls.setOpaque(false);
        controls.add(modelBox);
        header.add(controls, BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(1, 5, 8, 0));
        actions.setOpaque(false);
        actions.add(summarizeButton);
        actions.add(rewriteButton);
        actions.add(tagsButton);
        actions.add(continueButton);
        actions.add(explainButton);
        header.add(actions, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildTranscript() {
        return transcript;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(6, 6));
        footer.setOpaque(false);
        input.getAccessibleContext().setAccessibleName("Message to agent");
        footer.add(composer, BorderLayout.CENTER);
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        statusLabel.setForeground(MUTED);
        footer.add(statusLabel, BorderLayout.SOUTH);
        return footer;
    }

    private void sendQuick(String display, String prompt) {
        if (!canUseAgent() || prompt == null) {
            return;
        }
        if (!composer.isReady()) {
            return;
        }
        transcript.addUserMessage(display);
        execute(prompt, java.util.List.of());
    }

    private void sendFreeForm() {
        if (!canUseAgent()) {
            return;
        }
        String text = input.getText().trim();
        java.util.List<use_case.agent.AgentImage> images = composer.images();
        if (text.isEmpty() && images.isEmpty()) {
            composer.showError("Write a message or add an image.");
            return;
        }
        if (!composer.isReady()) {
            return;
        }
        String selected = String.valueOf(modelBox.getEditor().getItem());
        if (!images.isEmpty() && "DeepSeek".equals(ModelPicker.brand(selected))) {
            composer.showError("Choose GPT, Gemini or Claude for images.");
            return;
        }
        if (selected.isBlank()) {
            composer.showError("Choose a model first.");
            return;
        }
        transcript.addUserMessage(text, images);
        composer.clear();
        retryText = text;
        retryImages = images;
        execute(freeFormPrompt(currentNote, text.isEmpty()
                ? "Please help me understand the attached images." : text), images);
    }

    private String retryText;
    private java.util.List<use_case.agent.AgentImage> retryImages = java.util.List.of();

    private void execute(String prompt, java.util.List<use_case.agent.AgentImage> images) {
        if (!canUseAgent()) {
            return;
        }
        String model = String.valueOf(modelBox.getEditor().getItem()).trim();
        String effort = AgentModels.DEFAULT_EFFORT;
        String fullPrompt = withQuotes(prompt);
        pendingQuotes.clear();
        transcript.beginAssistantMessage();
        busy = true;
        updateControls();
        setStatus("Thinking...", false);
        notifyActivity(true);
        use_case.agent.AgentCreationReview review = transcript.newCreationReview();
        requests.execute(fullPrompt, model, effort, review, images, this::showResult);
    }

    private void showResult(String response, String error) {
        transcript.finishAssistantMessage(response, error);
        busy = false;
        updateControls();
        notifyActivity(false);
        if (error != null && !error.isBlank() && retryText != null) {
            composer.restore(retryText, retryImages);
        }
        retryText = null;
        retryImages = java.util.List.of();
        setStatus(error != null && !error.isBlank() ? "Agent request failed." : "Ready.",
                error != null && !error.isBlank());
    }

    private String withQuotes(String prompt) {
        if (pendingQuotes.isEmpty()) {
            return prompt;
        }
        StringBuilder builder = new StringBuilder("Quoted selections from the current note:\n");
        for (String quote : pendingQuotes) {
            builder.append("\"\"\"\n").append(quote).append("\n\"\"\"\n\n");
        }
        builder.append(prompt);
        return builder.toString();
    }



    private boolean canUseAgent() {
        return currentNote != null
                && currentNote.getId() != null
                && !currentNote.getId().isBlank()
                && !dirty
                && !busy;
    }

    private void updateControls() {
        boolean enabled = canUseAgent();
        for (JButton button : new JButton[]{
                summarizeButton, rewriteButton, tagsButton, continueButton,
                explainButton, sendButton}) {
            button.setEnabled(enabled);
        }
        composer.setAvailable(enabled);
        composer.setSending(busy);
        modelBox.setEnabled(!busy);

        if (currentNote == null || currentNote.getId() == null
                || currentNote.getId().isBlank()) {
            contextLabel.setText("No note selected.");
            setStatus("Select a note to use the agent.", false);
        } else if (dirty) {
            contextLabel.setText("Save changes to use the agent.");
            setStatus("Save your changes first.", false);
        } else if (busy) {
            contextLabel.setText("Working on: " + currentNote.getTitle());
            setStatus("Thinking...", false);
        } else {
            contextLabel.setText("Working on: " + currentNote.getTitle());
            setStatus("Ready.", false);
        }
    }

    private void setStatus(String message, boolean error) {
        statusLabel.setText(message);
        statusLabel.setForeground(error ? ERROR : MUTED);
    }

    static String summarizePrompt(Note note) {
        return interface_adapter.agent.NoteAgentPrompts.summarizePrompt(note);
    }

    static String rewritePrompt(Note note) {
        return interface_adapter.agent.NoteAgentPrompts.rewritePrompt(note);
    }

    static String tagsPrompt(Note note) {
        return interface_adapter.agent.NoteAgentPrompts.tagsPrompt(note);
    }

    static String continuePrompt(Note note) {
        return interface_adapter.agent.NoteAgentPrompts.continuePrompt(note);
    }

    static String explainPrompt(Note note) {
        return interface_adapter.agent.NoteAgentPrompts.explainPrompt(note);
    }

    static String freeFormPrompt(Note note, String text) {
        return interface_adapter.agent.NoteAgentPrompts.freeFormPrompt(note, text);
    }

}
