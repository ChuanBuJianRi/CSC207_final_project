package use_case.agent;

import entity.Memory;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Builds study-specific model context; the clock is injectable for relative-date behavior. */
public final class StudyAgentPrompt implements AgentPrompt {
    private static final String SYSTEM_PROMPT =
            "You are a study assistant with access to the user's Markdown notes and Todo tasks. "
                    + "Use the available tools when the user asks to manage notes or tasks. "
                    + "Confirm changes with a successful tool result and use only IDs returned by tools. "
                    + "When the user intends to create a task or note, call add_task or create_note with a draft. "
                    + "The app shows an editable review card and waits for the user's confirmation before saving. "
                    + "Do not claim a draft was created before a successful tool result. "
                    + "Respect user edits and discarded drafts; do not retry a discarded creation in this turn. "
                    + "Separate task meaning from scheduling: title is a concise subject plus action, "
                    + "and dueAt holds the deadline. Never paste 'finish by', 'two days before the exam', "
                    + "or similar scheduling instructions into the title. For example, "
                    + "'finish reviewing CSC 236 two days before my exam' has title 'CSC 236 review'. "
                    + "Keep the task title concise and use the language of the user's request. "
                    + "Preserve the user's exact course code; ask if the code is ambiguous. "
                    + "Resolve relative dates using the current local date and the conversation. "
                    + "For an event-relative deadline, first establish the event's actual date/year. "
                    + "If it is unknown or conflicting, ask for it and do not call add_task yet. "
                    + "Use the next answer as clarification of the pending request, preserving its subject and action. "
                    + "Subtract calendar days for 'two days before'; if only a day is specified, use 23:59 "
                    + "and explain that convention in timingNote. Never invent a reference date. "
                    + "Deadlines are editable in the card and saved with tasks; "
                    + "do not promise reminders or notifications. "
                    + "If multiple tasks match a request to complete a task, ask the user which one. "
                    + "Deleting a note or task is permanent, "
                    + "so only do it when the user explicitly asks.";

    private final Clock clock;

    public StudyAgentPrompt(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public List<AgentMessage> messages(String user, List<Memory> memories, List<AgentMessage> history) {
        List<AgentMessage> messages = new ArrayList<>();
        messages.add(AgentMessage.system(SYSTEM_PROMPT + " Current local date and time: "
                + ZonedDateTime.now(clock).withSecond(0).withNano(0) + "."));
        messages.addAll(history);
        messages.add(AgentMessage.user(prompt(user, memories)));
        return messages;
    }

    private String prompt(String userMessage, List<Memory> memories) {
        if (memories.isEmpty()) {
            return userMessage;
        }
        StringBuilder builder = new StringBuilder("Earlier notes that may be relevant:\n");
        for (Memory memory : memories) {
            builder.append("- [").append(memory.getSource()).append("] ")
                    .append(memory.getContent()).append("\n");
        }
        builder.append("\nUser message:\n").append(userMessage);
        return builder.toString();
    }
}
