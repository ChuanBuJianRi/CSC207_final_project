package view;

import use_case.agent.AgentCreationReview;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolResult;

import javax.swing.SwingUtilities;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/** Bridges the Agent worker to a review card without blocking Swing's event thread. */
final class ChatCreationReview implements AgentCreationReview {
    private final MarkdownTranscript transcript;
    private AgentDraftCard card;
    private boolean cancelled;

    ChatCreationReview(MarkdownTranscript transcript) { this.transcript = transcript; }

    @Override public AgentToolCall review(AgentToolCall proposed) {
        if (SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Creation review must run on the Agent worker.");
        }
        FutureTask<AgentDraftCard> show =
                new FutureTask<>(
                        () -> {
                            if (cancelled) {
                                return null;
                            }
                            card = new AgentDraftCard(proposed);
                            transcript.showDraft(card);
                            return card;
                        });
        SwingUtilities.invokeLater(show);
        try {
            AgentDraftCard shown = show.get();
            return shown == null ? null : shown.decision.get();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            SwingUtilities.invokeLater(this::cancel);
            return null;
        } catch (ExecutionException error) {
            SwingUtilities.invokeLater(() -> transcript.addErrorMessage(
                    "The AI draft could not be opened: " + error.getCause().getMessage()));
            return null;
        }
    }

    @Override public void completed(AgentToolResult result) {
        SwingUtilities.invokeLater(
                () -> {
                    if (card != null) {
                        card.showResult(result);
                    }
                    if (card != null && result.isSuccess() && "add_task".equals(result.getName())) {
                        try {
                            String id =
                                    new org.json.JSONObject(result.getContent()).getString("id");
                            transcript.applyTaskCreation(id, card.confirmedDue());
                        } catch (RuntimeException error) {
                            card.status.setText("Task saved. Reopen My day to refresh the list.");
                            transcript.addErrorMessage(
                                    "The task was saved, but the task list could not be"
                                        + " refreshed.");
                        }
                    }
                    if (!result.isSuccess()) {
                        transcript.addErrorMessage(result.getContent());
                    }
                });
    }

    /** Called on the EDT when the chat closes, clears, or changes context. */
    void cancel() {
        cancelled = true;
        if (card != null) {
            card.cancel();
        }
    }
}
