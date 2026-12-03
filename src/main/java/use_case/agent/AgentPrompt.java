package use_case.agent;

import entity.Memory;
import java.util.List;

/** Converts a user message, retrieved memories and prior turns into model context. */
@FunctionalInterface
public interface AgentPrompt {
    List<AgentMessage> messages(String user, List<Memory> memories, List<AgentMessage> history);
}
