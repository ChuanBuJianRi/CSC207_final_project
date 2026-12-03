package agent;

import entity.Memory;
import org.junit.jupiter.api.Test;
import use_case.agent.*;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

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
        assertEquals(1, requests.get(1).getMessages().stream().flatMap(message -> message.getImages().stream()).count());
        agent.clearConversation();
        agent.execute(new AgentInputData("New conversation", "gpt-6.1-sol", "medium"));
        assertTrue(requests.get(2).getMessages().stream().allMatch(message -> message.getImages().isEmpty()));
        assertEquals(6, saved.size());
    }

    @Test void switchingToTextOnlyModelOmitsPreviousImages() {
        List<OpenAiRequest> requests = new ArrayList<>();
        AgentInteractor agent = new AgentInteractor(request -> {
            requests.add(request);
            return OpenAiResponse.success("Answer");
        }, output, memory);
        AgentImage image = new AgentImage("diagram.png", "image/png", new byte[]{1});
        agent.execute(new AgentInputData("Explain", "gpt-6.1-sol", "medium", null, List.of(image)));
        agent.execute(new AgentInputData("Summarize", "deepseek-chat", "medium"));
        assertTrue(requests.get(1).getMessages().stream().allMatch(message -> message.getImages().isEmpty()));
        assertTrue(requests.get(1).getMessages().stream().anyMatch(message -> message.getContent().contains("Earlier image omitted")));
    }
}
