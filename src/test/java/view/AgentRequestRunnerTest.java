package view;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import javax.swing.SwingUtilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentRequestRunnerTest {
    @Test
    void aFailedRequestFinishesOnceOnEdtWithoutReusingAnEarlierAnswer() throws Exception {
        AgentViewModel model = new AgentViewModel();
        model.setResponse("old answer");
        model.setErrorMessage("old error");
        AtomicBoolean background = new AtomicBoolean();
        AtomicInteger completions = new AtomicInteger();
        CompletableFuture<String> completed = new CompletableFuture<>();
        AgentRequestRunner runner = new AgentRequestRunner(new AgentController(input -> {
            background.set(!SwingUtilities.isEventDispatchThread());
            throw new IllegalStateException("offline");
        }), model);
        SwingUtilities.invokeAndWait(() -> runner.execute("hi", "model", "", null, (response, error) -> {
            try {
                assertTrue(SwingUtilities.isEventDispatchThread());
                assertNull(response);
                completions.incrementAndGet();
                completed.complete(error);
            } catch (Throwable failure) {
                completed.completeExceptionally(failure);
            }
        }));
        assertEquals("The request failed: offline", completed.get(5, TimeUnit.SECONDS));
        assertTrue(background.get());
        assertEquals(1, completions.get());
        assertEquals("", model.getResponse());
        assertEquals("", model.getErrorMessage());
    }

    @Test
    void aSuccessfulRequestReturnsOnlyItsOwnResult() throws Exception {
        AgentViewModel model = new AgentViewModel();
        model.setErrorMessage("previous error");
        CompletableFuture<String> completed = new CompletableFuture<>();
        AgentRequestRunner runner = new AgentRequestRunner(new AgentController(input -> {
            assertFalse(SwingUtilities.isEventDispatchThread());
            model.setResponse("fresh answer");
        }), model);
        SwingUtilities.invokeAndWait(() -> runner.execute("hi", "model", "", null, (response, error) -> {
            if (!error.isEmpty()) {
                completed.completeExceptionally(new AssertionError(error));
            } else {
                completed.complete(response);
            }
        }));
        assertEquals("fresh answer", completed.get(5, TimeUnit.SECONDS));
    }
}
