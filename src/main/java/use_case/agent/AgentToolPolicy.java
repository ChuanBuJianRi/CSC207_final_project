package use_case.agent;

/** Application policy for tool descriptions and operations needing editable confirmation. */
public interface AgentToolPolicy {
    AgentToolDefinition definition(AgentToolDefinition registered);

    boolean requiresReview(String toolName);
}
