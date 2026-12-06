package view;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import use_case.agent.AgentImage;

/** Full-size workspace assistant with a shared image-capable composer. */
public class AgentPanel extends JPanel {
    private final AgentController agentController;
    private final AgentRequestRunner requests;
    final JComboBox<String> modelBox = new ModelPicker();
    final ChatComposer composer = new ChatComposer();
    final JTextArea input = composer.input;
    final MarkdownTranscript transcript = new MarkdownTranscript();
    final JButton sendButton = composer.sendButton;
    private final JButton clearButton = new JButton("New conversation");

    public AgentPanel(AgentController controller, AgentViewModel model) { this(controller, model, null); }

    public AgentPanel(AgentController controller, AgentViewModel model, String defaultModel) {
        agentController = controller;
        requests = new AgentRequestRunner(controller, model);
        if (defaultModel != null && !defaultModel.isBlank()) {
            modelBox.getEditor().setItem(defaultModel);
        }
        setLayout(new BorderLayout(0, 20));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(0, 4, 4, 4));
        JPanel controls = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        JPanel selection = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        selection.add(modelBox);
        controls.add(selection, BorderLayout.WEST);
        clearButton.putClientProperty("JButton.buttonType", "borderless");
        clearButton.setForeground(WorkspaceTheme.MUTED);
        clearButton.addActionListener(event -> {
            transcript.clear();
            composer.clear();
            agentController.clearConversation();
        });
        controls.add(clearButton, BorderLayout.EAST);
        add(controls, BorderLayout.NORTH);
        add(transcript, BorderLayout.CENTER);
        add(composer, BorderLayout.SOUTH);
        composer.onSend(this::send);
        transcript.setSuggestionHandler(
                text -> {
                    if (composer.isReady()) {
                        input.setText(text);
                        input.requestFocusInWindow();
                    }
                });
        model.addPropertyChangeListener(
                event -> {
                    if (AgentViewModel.STREAM_CHUNK.equals(event.getPropertyName())) {
                        String chunk = (String) event.getNewValue();
                        if (SwingUtilities.isEventDispatchThread()) {
                            transcript.appendChunk(chunk);
                        } else {
                            SwingUtilities.invokeLater(() -> transcript.appendChunk(chunk));
                        }
                    }
                });
    }

    private void send() {
        if (!composer.isReady()) {
            return;
        }
        String text = input.getText().strip();
        List<AgentImage> images = composer.images();
        if (text.isEmpty() && images.isEmpty()) {
            composer.showError("Write a message or add an image.");
            return;
        }
        String model = String.valueOf(modelBox.getEditor().getItem()).trim();
        if (model.isBlank()) {
            composer.showError("Choose a model first.");
            return;
        }
        if (!images.isEmpty() && "DeepSeek".equals(ModelPicker.brand(model))) {
            composer.showError("Choose GPT, Gemini or Claude for images.");
            return;
        }
        String prompt = text.isEmpty() ? "Please help me understand the attached images." : text;
        transcript.addUserMessage(text, images);
        transcript.beginAssistantMessage();
        composer.clear();
        composer.setAvailable(false);
        composer.setSending(true);
        clearButton.setEnabled(false);
        modelBox.setEnabled(false);
        requests.execute(
                prompt,
                model,
                AgentModels.DEFAULT_EFFORT,
                transcript.newCreationReview(),
                images,
                (response, error) -> {
                    transcript.finishAssistantMessage(response, error);
                    composer.setAvailable(true);
                    composer.setSending(false);
                    if (error != null && !error.isBlank()) {
                        composer.restore(text, images);
                    }
                    clearButton.setEnabled(true);
                    modelBox.setEnabled(true);
                    input.requestFocusInWindow();
                });
    }

    public void setTaskCreatedListener(java.util.function.BiConsumer<String, java.time.LocalDateTime> listener) {
        transcript.setTaskCreatedListener(listener);
    }
}
