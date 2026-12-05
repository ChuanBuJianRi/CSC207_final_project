package view;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import use_case.agent.AgentCreationReview;

/** Runs a chat request off the EDT and delivers one completion on the EDT. */
final class AgentRequestRunner {
    private final AgentController controller;
    private final AgentViewModel model;

    AgentRequestRunner(AgentController controller, AgentViewModel model) {
        this.controller = controller;
        this.model = model;
    }

    void execute(String prompt, String selectedModel, String effort, AgentCreationReview review,
                 BiConsumer<String, String> completion) {
        execute(prompt, selectedModel, effort, review, java.util.List.of(), completion);
    }

    void execute(String prompt, String selectedModel, String effort, AgentCreationReview review,
                 java.util.List<use_case.agent.AgentImage> images, BiConsumer<String, String> completion) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Start chat requests from the Swing event thread.");
        }
        model.setResponse("");
        model.setErrorMessage("");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                controller.execute(prompt, selectedModel, effort, review, images);
                return null;
            }

            @Override
            protected void done() {
                String failure = null;
                try {
                    get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    failure = "The request was interrupted.";
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    failure = "The request failed: " + (cause == null ? exception.getMessage() : cause.getMessage());
                }
                completion.accept(failure == null ? model.getResponse() : null,
                        failure == null ? model.getErrorMessage() : failure);
            }
        }.execute();
    }
}
