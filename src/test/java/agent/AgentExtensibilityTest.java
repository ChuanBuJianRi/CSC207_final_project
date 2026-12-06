package agent;

import entity.Memory;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import use_case.agent.AgentDataAccessInterface;
import use_case.agent.AgentInputData;
import use_case.agent.AgentInteractor;
import use_case.agent.AgentMessage;
import use_case.agent.AgentOutputBoundary;
import use_case.agent.AgentOutputData;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolDefinition;
import use_case.agent.AgentToolRegistry;
import use_case.agent.AgentToolResult;
import use_case.agent.OpenAiGateway;
import use_case.agent.OpenAiResponse;
import use_case.agent.ReviewedToolPolicy;
import use_case.agent.StudyAgentPrompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentExtensibilityTest {
    private static final AgentDataAccessInterface MEMORY = new AgentDataAccessInterface() {
        @Override public void save(Memory memory) { }
        @Override public List<Memory> findRelevant(String query) { return List.of(); }
    };
    private static final AgentOutputBoundary OUTPUT = new AgentOutputBoundary() {
        @Override public void prepareSuccessView(AgentOutputData result) { }
        @Override public void prepareFailView(String error) { throw new AssertionError(error); }
    };

    @Test
    void aNewReviewedToolUsesTheSameApprovalAndDuplicateProtection() {
        AgentToolDefinition definition =
                new AgentToolDefinition("create_event", "Create an event", "{}");
        List<AgentToolCall> executed = new ArrayList<>();
        AgentToolRegistry registry = new AgentToolRegistry() {
            @Override public List<AgentToolDefinition> getDefinitions() { return List.of(definition); }
            @Override public AgentToolResult execute(AgentToolCall call) {
                executed.add(call);
                return AgentToolResult.success(call.getId(), call.getName(), "saved");
            }
        };
        for (boolean approve : List.of(false, true)) {
            executed.clear();
            AtomicInteger requests = new AtomicInteger();
            AtomicInteger reviews = new AtomicInteger();
            AgentToolCall proposed = new AgentToolCall("c1", "create_event", "original");
            OpenAiGateway gateway =
                    request ->
                            requests.getAndIncrement() == 0
                                    ? OpenAiResponse.toolCalls("", List.of(proposed, proposed))
                                    : OpenAiResponse.success("Done");
            AgentInteractor agent = new AgentInteractor(gateway, OUTPUT, MEMORY, registry,
                    (user, memories, history) -> List.of(AgentMessage.user(user)),
                    new ReviewedToolPolicy(Set.of("create_event"), Map.of()));
            agent.execute(
                    new AgentInputData(
                            "Create an event",
                            "custom",
                            "",
                            call -> {
                                reviews.incrementAndGet();
                                return approve
                                        ? new AgentToolCall(
                                                call.getId(), call.getName(), "user edit")
                                        : null;
                            }));
            assertEquals(1, reviews.get());
            assertEquals(approve ? 1 : 0, executed.size());
            if (approve) {
                assertEquals("user edit", executed.get(0).getArgumentsJson());
            }
        }
    }

    @Test
    void historyIsBoundedPerConversationAndClearRemovesIt() {
        List<List<AgentMessage>> histories = new ArrayList<>();
        AgentInteractor agent =
                new AgentInteractor(
                        request -> OpenAiResponse.success("answer"),
                        OUTPUT,
                        MEMORY,
                        null,
                        (user, memories, history) -> {
                            histories.add(history);
                            return List.of(AgentMessage.user(user));
                        },
                        new ReviewedToolPolicy(Set.of(), Map.of()));
        for (int index = 0; index < 6; index++) {
            agent.execute(new AgentInputData("question" + index, "model"));
        }
        List<AgentMessage> latest = histories.get(5);
        assertEquals(8, latest.size());
        assertEquals("question1", latest.get(0).getContent());
        assertEquals("question4", latest.get(6).getContent());
        assertTrue(histories.get(0).isEmpty());
        agent.clearConversation();
        agent.execute(new AgentInputData("fresh", "model"));
        assertTrue(histories.get(6).isEmpty());
    }

    @Test
    void promptUsesInjectedTimeAndPreservesRetrievedMemory() {
        StudyAgentPrompt prompt = new StudyAgentPrompt(Clock.fixed(
                Instant.parse("2026-12-01T12:34:56Z"), ZoneOffset.UTC));
        List<AgentMessage> messages =
                prompt.messages("hello", List.of(new Memory("m", "exam", "note")), List.of());
        assertTrue(messages.get(0).getContent().contains("2026-12-01T12:34Z"));
        assertTrue(messages.get(1).getContent().contains("[note] exam"));
    }

    @Test
    void synchronousGatewayStreamingFallbackPreservesSuccessToolsAndErrors() {
        List<OpenAiResponse> results = List.of(OpenAiResponse.success("hello"),
                OpenAiResponse.toolCalls("", List.of(new AgentToolCall("c", "read_note", "{}"))),
                OpenAiResponse.failure("offline"));
        for (OpenAiResponse expected : results) {
            OpenAiGateway gateway = request -> expected;
            List<String> chunks = new ArrayList<>();
            OpenAiResponse actual =
                    gateway.complete(new use_case.agent.OpenAiRequest("model", "hi"), chunks::add);
            assertEquals(expected, actual);
            assertEquals(
                    expected.isSuccess() && !expected.getContent().isEmpty()
                            ? List.of("hello")
                            : List.of(),
                    chunks);
        }
        assertFalse(results.get(2).isSuccess());
    }
}
