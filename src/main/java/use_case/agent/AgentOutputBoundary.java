package use_case.agent;

public interface AgentOutputBoundary {
    void prepareSuccessView(AgentOutputData agentOutputData);

    void prepareFailView(String errorMessage);

    /**
     * Receives an incremental piece of the model reply. Implementations that
     * do not support live output can ignore it.
     */
    default void prepareStreamChunk(String chunk) {
    }
}
