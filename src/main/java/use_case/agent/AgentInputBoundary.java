package use_case.agent;

public interface AgentInputBoundary {
    void execute(AgentInputData agentInputData);

    default void clearConversation() { }
}
