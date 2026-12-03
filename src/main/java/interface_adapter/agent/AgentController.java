package interface_adapter.agent;

import use_case.agent.AgentInputBoundary;
import use_case.agent.AgentInputData;
import use_case.agent.AgentCreationReview;

public class AgentController {
    private final AgentInputBoundary agentInputBoundary;

    public AgentController(AgentInputBoundary agentInputBoundary) {
        this.agentInputBoundary = agentInputBoundary;
    }

    public void execute(String userMessage, String model, String effort) {
        agentInputBoundary.execute(new AgentInputData(userMessage, model, effort));
    }

    public void execute(String userMessage, String model, String effort, AgentCreationReview review) {
        agentInputBoundary.execute(new AgentInputData(userMessage, model, effort, review));
    }

    public void execute(String userMessage, String model, String effort, AgentCreationReview review,
                        java.util.List<use_case.agent.AgentImage> images) {
        agentInputBoundary.execute(new AgentInputData(userMessage, model, effort, review, images));
    }

    public void clearConversation() { agentInputBoundary.clearConversation(); }
}
