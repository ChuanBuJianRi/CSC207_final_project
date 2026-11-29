package view;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Hashtable;

public class AgentPanel extends JPanel {
    private final AgentController agentController;
    private final AgentViewModel agentViewModel;
    private final JComboBox<String> modelBox;
    private final JSlider effortSlider;
    private final JTextField input;
    private final MarkdownTranscript transcript;
    private final JButton sendButton;
    private final JButton clearButton = new JButton("Clear conversation");

    public AgentPanel(AgentController agentController, AgentViewModel agentViewModel) {
        this(agentController, agentViewModel, null);
    }

    public AgentPanel(AgentController agentController, AgentViewModel agentViewModel,
                      String defaultModel) {
        this.agentController = agentController;
        this.agentViewModel = agentViewModel;
        this.modelBox = new JComboBox<>(AgentModels.MODELS);
        this.modelBox.setEditable(true);
        if (defaultModel != null && !defaultModel.isBlank()) {
            this.modelBox.getEditor().setItem(defaultModel);
        }
        this.effortSlider = effortSlider();
        this.input = new JTextField(24);
        this.transcript = new MarkdownTranscript();
        this.sendButton = new JButton("Send");

        setLayout(new BorderLayout(8, 8));
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT));
        controls.add(modelBox);
        controls.add(effortSlider);
        clearButton.addActionListener(event -> {
            transcript.clear();
            agentController.clearConversation();
        }); controls.add(clearButton);
        controls.setOpaque(false);
        input.putClientProperty("JTextField.placeholderText", "Ask about your notes, or plan your next step…");
        JPanel compose = WorkspaceTheme.transparent(new BorderLayout(10, 0));
        compose.add(input, BorderLayout.CENTER); compose.add(sendButton, BorderLayout.EAST);
        WorkspaceTheme.primary(sendButton);
        add(controls, BorderLayout.NORTH);
        add(transcript, BorderLayout.CENTER);
        add(compose, BorderLayout.SOUTH);

        sendButton.addActionListener(event -> send());
        input.addActionListener(event -> send());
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
    }

    private void send() {
        if (!sendButton.isEnabled()) return;
        String userMessage = input.getText();
        if (userMessage == null || userMessage.isBlank()) {
            transcript.addErrorMessage("Enter a message.");
            return;
        }
        String model = String.valueOf(modelBox.getEditor().getItem()).trim();
        String effort = AgentModels.EFFORTS[effortSlider.getValue()];
        transcript.addUserMessage("(" + model + ", " + effort + ") " + userMessage);
        transcript.beginAssistantMessage();
        input.setText("");
        sendButton.setEnabled(false);
        clearButton.setEnabled(false);
        use_case.agent.AgentCreationReview review = transcript.newCreationReview();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                agentController.execute(userMessage, model, effort, review);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    showResult();
                } catch (Exception exception) {
                    transcript.finishAssistantMessage(null, exception.getMessage());
                }
                sendButton.setEnabled(true);
                clearButton.setEnabled(true);
            }
        }.execute();
    }

    public void setTaskCreatedListener(java.util.function.BiConsumer<String, java.time.LocalDateTime> listener) {
        transcript.setTaskCreatedListener(listener);
    }

    private void showResult() {
        transcript.finishAssistantMessage(
                agentViewModel.getResponse(), agentViewModel.getErrorMessage());
    }

    private JSlider effortSlider() {
        JSlider slider = new JSlider(0, AgentModels.EFFORTS.length - 1, 1);
        slider.setMajorTickSpacing(1);
        slider.setPaintTicks(true);
        slider.setPaintLabels(true);
        slider.setSnapToTicks(true);
        Hashtable<Integer, JLabel> labels = new Hashtable<>();
        labels.put(0, new JLabel("Low"));
        labels.put(1, new JLabel("Medium"));
        labels.put(2, new JLabel("High"));
        slider.setLabelTable(labels);
        return slider;
    }

}
