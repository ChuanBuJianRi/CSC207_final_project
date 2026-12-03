package use_case.agent;

/** Review one creation on the calling worker; returning null discards the draft. */
@FunctionalInterface
public interface AgentCreationReview {
    AgentToolCall review(AgentToolCall proposed);

    /** Reports the actual persistence outcome after an accepted draft is executed. */
    default void completed(AgentToolResult result) { }
}
