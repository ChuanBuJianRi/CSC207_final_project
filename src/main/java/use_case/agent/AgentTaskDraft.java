package use_case.agent;

/** Agent-only draft metadata; the Todo persistence contract remains unchanged. */
final class AgentTaskDraft {
    private AgentTaskDraft() { }

    static AgentToolDefinition definition() {
        return new AgentToolDefinition("add_task",
                "Propose a task for editable review. Keep the task name separate from its deadline. "
                        + "Ask for missing reference dates before proposing event-relative deadlines. "
                        + "The title is saved after confirmation; dueAt is applied to this workspace session only.",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"title\":{\"type\":\"string\",\"description\":\"Concise subject and action in the user's language; "
                        + "exclude deadline phrases and conversational instructions. Preserve course codes.\"},"
                        + "\"dueAt\":{\"type\":\"string\",\"description\":\"Optional local deadline in yyyy-MM-ddTHH:mm format. "
                        + "Omit when no deadline was requested. A date without a specified time uses 23:59. "
                        + "Do not guess an unknown exam/event date.\"},"
                        + "\"timingNote\":{\"type\":\"string\",\"description\":\"Brief explanation of the reference date "
                        + "and deadline calculation, or the date-only 23:59 convention.\"}},"
                        + "\"required\":[\"title\"]}");
    }
}
