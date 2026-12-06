package agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import entity.Memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import use_case.agent.AgentDataAccessInterface;
import use_case.agent.AgentImage;
import use_case.agent.AgentInputData;
import use_case.agent.AgentInteractor;
import use_case.agent.AgentMessage;
import use_case.agent.AgentOutputBoundary;
import use_case.agent.AgentOutputData;
import use_case.agent.OpenAiGateway;
import use_case.agent.OpenAiRequest;
import use_case.agent.OpenAiResponse;

import java.util.ArrayList;
import java.util.List;

class AgentImageConversationTest {
    private final List<Memory> saved = new ArrayList<>();
    private final AgentDataAccessInterface memory = new AgentDataAccessInterface() {
        public void save(Memory item) { saved.add(item); }
        public List<Memory> findRelevant(String query) { return List.of(); }
    };
    private final AgentOutputBoundary output = new AgentOutputBoundary() {
        public void prepareSuccessView(AgentOutputData result) { }
        public void prepareFailView(String error) { fail(error); }
    };

    @Test void imagesReachTheGatewaySurviveFollowUpAndClearWithConversation() {
        List<OpenAiRequest> requests = new ArrayList<>();
        AgentInteractor agent = new AgentInteractor(request -> {
            requests.add(request);
            return OpenAiResponse.success("A diagram.");
        }, output, memory);
        AgentImage image = new AgentImage("diagram.png", "image/png", new byte[]{1, 2, 3});
        agent.execute(new AgentInputData("", "gpt-6.1-sol", "medium", null, List.of(image)));
        assertEquals(List.of(image), requests.get(0).getMessages().stream()
                .filter(message -> message.getRole() == AgentMessage.Role.USER).findFirst().orElseThrow().getImages());
        agent.execute(new AgentInputData("Explain its labels", "gpt-6.1-sol", "medium"));
        assertEquals(
                1,
                requests.get(1).getMessages().stream()
                        .flatMap(message -> message.getImages().stream())
                        .count());
        agent.clearConversation();
        agent.execute(new AgentInputData("New conversation", "gpt-6.1-sol", "medium"));
        assertTrue(requests.get(2).getMessages().stream().allMatch(message -> message.getImages().isEmpty()));
        assertEquals(6, saved.size());
    }

    @Test void switchingToCustomTextOnlyModelOmitsImagesWithoutErasingHistory() {
        List<OpenAiRequest> requests = new ArrayList<>();
        AgentInteractor agent = new AgentInteractor(gateway(requests), output, memory);
        AgentImage image = new AgentImage("diagram.png", "image/png", new byte[]{1});
        // Even a name containing "deepseek" can support images if the gateway says so.
        agent.execute(
                new AgentInputData(
                        "Explain", "deepseek-future-vision", "medium", null, List.of(image)));
        assertEquals(List.of(image), requests.get(0).getMessages().stream()
                .flatMap(message -> message.getImages().stream()).collect(java.util.stream.Collectors.toList()));
        agent.execute(new AgentInputData("Summarize", "custom-text-only", "medium"));
        assertTrue(requests.get(1).getMessages().stream().allMatch(message -> message.getImages().isEmpty()));
        assertTrue(
                requests.get(1).getMessages().stream()
                        .anyMatch(
                                message ->
                                        message.getContent()
                                                .contains("Explain\n[Earlier image omitted")));
        agent.execute(
                new AgentInputData("Read the diagram again", "deepseek-future-vision", "medium"));
        assertEquals(List.of(image), requests.get(2).getMessages().stream()
                .flatMap(message -> message.getImages().stream()).collect(java.util.stream.Collectors.toList()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Explain"})
    void customTextOnlyModelRejectsNewImagesBeforeMemoryOrModelCalls(String message) {
        List<OpenAiRequest> requests = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        AgentDataAccessInterface unusedMemory = new AgentDataAccessInterface() {
            public void save(Memory item) { fail("Rejected input must not be saved."); }
            public List<Memory> findRelevant(String query) {
                fail("Rejected input must not retrieve memories.");
                return List.of();
            }
        };
        AgentOutputBoundary rejected =
                new AgentOutputBoundary() {
                    public void prepareSuccessView(AgentOutputData result) {
                        fail("Images must be rejected.");
                    }

                    public void prepareFailView(String error) {
                        errors.add(error);
                    }
                };
        AgentInteractor agent = new AgentInteractor(gateway(requests), rejected, unusedMemory);
        AgentImage image = new AgentImage("diagram.png", "image/png", new byte[]{1});
        agent.execute(
                new AgentInputData(message, "custom-text-only", "medium", null, List.of(image)));
        assertEquals(
                List.of(
                        "The selected model does not support images. Choose an image-capable"
                            + " model."),
                errors);
        assertTrue(requests.isEmpty());
    }

    private static OpenAiGateway gateway(List<OpenAiRequest> requests) {
        return new OpenAiGateway() {
            @Override public boolean supportsImages(String model) {
                return !model.equals("custom-text-only");
            }
            @Override public OpenAiResponse complete(OpenAiRequest request) {
                requests.add(request);
                return OpenAiResponse.success("Answer");
            }
        };
    }
}
