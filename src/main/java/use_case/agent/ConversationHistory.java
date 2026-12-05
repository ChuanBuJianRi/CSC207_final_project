package use_case.agent;

import java.util.ArrayList;
import java.util.List;

/** Request-serialized, bounded conversation context owned by one Agent instance. */
final class ConversationHistory {
    private final List<AgentMessage> recentConversation = new ArrayList<>();

    List<AgentMessage> snapshot() { return List.copyOf(recentConversation); }

    void clear() { recentConversation.clear(); }

    void remember(String user, String assistant) {
        remember(user, assistant, List.of());
    }

    void remember(String user, String assistant, List<AgentImage> images) {
        recentConversation.add(AgentMessage.user(contextText(user), images));
        recentConversation.add(AgentMessage.assistant(contextText(assistant), List.of(), ""));
        while (recentConversation.size() > 8 || recentConversation.stream()
                .flatMap(message -> message.getImages().stream()).mapToLong(AgentImage::getByteSize).sum()
                > AgentImage.MAX_TOTAL_BYTES) {
            recentConversation.subList(0, 2).clear();
        }
    }

    private static String contextText(String text) {
        return text.length() <= 4000 ? text : text.substring(0, 4000) + "\n[earlier message truncated]";
    }

}
