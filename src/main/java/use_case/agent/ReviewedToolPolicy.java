package use_case.agent;

import java.util.Map;
import java.util.Set;

/** Immutable configuration: additional reviewed tools do not require changing the conversation loop. */
public final class ReviewedToolPolicy implements AgentToolPolicy {
    private final Set<String> reviewedTools;
    private final Map<String, AgentToolDefinition> definitions;

    public ReviewedToolPolicy(Set<String> reviewedTools, Map<String, AgentToolDefinition> definitions) {
        this.reviewedTools = Set.copyOf(reviewedTools);
        this.definitions = Map.copyOf(definitions);
        definitions.forEach((name, definition) -> {
            if (!name.equals(definition.getName())) {
                throw new IllegalArgumentException("A tool definition must keep its registered name.");
            }
        });
    }

    public static AgentToolPolicy defaults() {
        return new ReviewedToolPolicy(Set.of("create_note", "add_task"),
                Map.of("add_task", AgentTaskDraft.definition()));
    }

    @Override
    public AgentToolDefinition definition(AgentToolDefinition registered) {
        return definitions.getOrDefault(registered.getName(), registered);
    }

    @Override
    public boolean requiresReview(String toolName) {
        return reviewedTools.contains(toolName);
    }
}
