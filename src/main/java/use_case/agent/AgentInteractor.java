package use_case.agent;

import entity.Memory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AgentInteractor implements AgentInputBoundary {
    private static final int MAX_TOOL_ROUNDS = 5;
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
                    + "For Chinese requests use a concise Chinese title such as 'CSC 236复习'. "
                    + "Preserve the user's exact course code; ask if the code is ambiguous. "
                    + "Resolve relative dates using the current local date and the conversation. "
                    + "For an event-relative deadline, first establish the event's actual date/year. "
                    + "If it is unknown or conflicting, ask for it and do not call add_task yet. "
                    + "Use the next answer as clarification of the pending request, preserving its subject and action. "
                    + "Subtract calendar days for 'two days before'; if only a day is specified, use 23:59 "
                    + "and explain that convention in timingNote. Never invent a reference date. "
                    + "Dates are editable in the card and session-only; do not promise reminders or persistent scheduling. "
                    + "If multiple tasks match a request to complete a task, ask the user which one. "
                    + "Deleting a note or task is permanent, "
                    + "so only do it when the user explicitly asks.";

    private static final AgentToolRegistry NO_TOOLS = new AgentToolRegistry() {
        @Override
        public List<AgentToolDefinition> getDefinitions() {
            return List.of();
        }

        @Override
        public AgentToolResult execute(AgentToolCall call) {
            return AgentToolResult.failure(call.getId(), call.getName(), "No tools are available.");
        }
    };

    private final OpenAiGateway openAiGateway;
    private final AgentOutputBoundary agentOutputBoundary;
    private final AgentDataAccessInterface agentDataAccessInterface;
    private final AgentToolRegistry toolRegistry;
    private final List<AgentMessage> recentConversation = new ArrayList<>();

    public AgentInteractor(OpenAiGateway openAiGateway, AgentOutputBoundary agentOutputBoundary,
                           AgentDataAccessInterface agentDataAccessInterface) {
        this(openAiGateway, agentOutputBoundary, agentDataAccessInterface, NO_TOOLS);
    }

    public AgentInteractor(OpenAiGateway openAiGateway, AgentOutputBoundary agentOutputBoundary,
                           AgentDataAccessInterface agentDataAccessInterface,
                           AgentToolRegistry toolRegistry) {
        this.openAiGateway = openAiGateway;
        this.agentOutputBoundary = agentOutputBoundary;
        this.agentDataAccessInterface = agentDataAccessInterface;
        this.toolRegistry = toolRegistry == null ? NO_TOOLS : toolRegistry;
    }

    @Override
    public synchronized void execute(AgentInputData agentInputData) {
        String model = agentInputData.getModel() == null ? "" : agentInputData.getModel().trim();
        String userMessage = agentInputData.getUserMessage() == null
                ? "" : agentInputData.getUserMessage().trim();
        String effort = agentInputData.getEffort() == null ? "" : agentInputData.getEffort().trim();
        if (model.isEmpty()) {
            agentOutputBoundary.prepareFailView("Choose a model.");
            return;
        }
        if (userMessage.isEmpty()) {
            agentOutputBoundary.prepareFailView("Enter a message.");
            return;
        }
        List<Memory> memories;
        try {
            memories = agentDataAccessInterface.findRelevant(userMessage);
        } catch (RuntimeException exception) {
            agentOutputBoundary.prepareFailView("Could not load memories: " + exception.getMessage());
            return;
        }

        List<AgentMessage> messages = new ArrayList<>();
        messages.add(AgentMessage.system(SYSTEM_PROMPT + " Current local date and time: "
                + java.time.ZonedDateTime.now().withSecond(0).withNano(0) + "."));
        messages.addAll(recentConversation);
        messages.add(AgentMessage.user(prompt(userMessage, memories)));
        List<AgentToolDefinition> tools = new ArrayList<>();
        for (AgentToolDefinition definition : toolRegistry.getDefinitions()) {
            tools.add("add_task".equals(definition.getName()) ? AgentTaskDraft.definition() : definition);
        }

        String finalContent;
        CreationSession creations = new CreationSession(agentInputData.getCreationReview());
        int toolRounds = 0;
        while (true) {
            OpenAiResponse response = openAiGateway.complete(
                    new OpenAiRequest(model, messages, effort, tools),
                    agentOutputBoundary::prepareStreamChunk);
            if (!response.isSuccess()) {
                agentOutputBoundary.prepareFailView(response.getErrorMessage());
                return;
            }
            if (!response.hasToolCalls()) {
                finalContent = response.getContent();
                break;
            }
            if (toolRounds >= MAX_TOOL_ROUNDS) {
                agentOutputBoundary.prepareFailView("The agent used too many tool steps.");
                return;
            }
            toolRounds++;
            messages.add(AgentMessage.assistant(
                    response.getContent(),
                    response.getToolCalls(),
                    response.getRawAssistantContentJson()));
            List<AgentToolResult> results = new ArrayList<>();
            for (AgentToolCall call : response.getToolCalls()) {
                results.add(creations.execute(call));
            }
            messages.add(AgentMessage.toolResults(results));
        }
        if (finalContent == null || finalContent.isBlank()) {
            if (toolRounds > 0) {
                finalContent = "Done.";
            } else {
                agentOutputBoundary.prepareFailView("The model returned no text.");
                return;
            }
        }

        rememberTurn(userMessage, finalContent);
        try {
            agentDataAccessInterface.save(new Memory(
                    UUID.randomUUID().toString(), userMessage, "user"));
            agentDataAccessInterface.save(new Memory(
                    UUID.randomUUID().toString(), finalContent, "assistant"));
        } catch (RuntimeException exception) {
            agentOutputBoundary.prepareFailView(finalContent
                    + "\n\nThis reply was not saved: " + exception.getMessage());
            return;
        }
        agentOutputBoundary.prepareSuccessView(
                new AgentOutputData(finalContent, model, null));
    }

    @Override public synchronized void clearConversation() { recentConversation.clear(); }

    private void rememberTurn(String user, String assistant) {
        recentConversation.add(AgentMessage.user(contextText(user)));
        recentConversation.add(AgentMessage.assistant(contextText(assistant), List.of(), ""));
        while (recentConversation.size() > 8) recentConversation.subList(0, 2).clear();
    }

    private static String contextText(String text) {
        return text.length() <= 4000 ? text : text.substring(0, 4000) + "\n[earlier message truncated]";
    }

    /** Review state belongs to a single request, never to the shared tool dispatcher. */
    private final class CreationSession {
        private final AgentCreationReview review;
        private final java.util.Map<String, AgentToolResult> outcomes = new java.util.HashMap<>();
        private boolean discarded;

        private CreationSession(AgentCreationReview review) { this.review = review; }

        private AgentToolResult execute(AgentToolCall call) {
            if (!"create_note".equals(call.getName()) && !"add_task".equals(call.getName())) {
                return toolRegistry.execute(call);
            }
            if (outcomes.containsKey(call.getId())) return outcomes.get(call.getId());
            AgentToolResult result;
            if (review == null || discarded) {
                result = AgentToolResult.failure(call.getId(), call.getName(),
                        discarded ? "Creation discarded. Do not create more drafts in this turn."
                                : "Creation requires the user's confirmation in an editable review card.");
            } else {
                AgentToolCall approved = review.review(call);
                if (approved == null) {
                    discarded = true;
                    result = AgentToolResult.failure(call.getId(), call.getName(),
                            "Creation discarded. Nothing was saved for this draft.");
                } else if (!java.util.Objects.equals(call.getId(), approved.getId())
                        || !java.util.Objects.equals(call.getName(), approved.getName())) {
                    result = AgentToolResult.failure(call.getId(), call.getName(),
                            "The reviewed draft must keep its original tool and call ID.");
                    review.completed(result);
                } else {
                    try {
                        result = toolRegistry.execute(approved);
                    } catch (RuntimeException error) {
                        result = AgentToolResult.failure(call.getId(), call.getName(),
                                "Creation failed: " + error.getMessage());
                    }
                    if (result == null) result = AgentToolResult.failure(call.getId(), call.getName(),
                            "Creation returned no result.");
                    review.completed(result);
                    if (result.isSuccess()) result = AgentToolResult.success(call.getId(), call.getName(),
                            result.getContent() + "\nUser-confirmed fields: " + approved.getArgumentsJson()
                                    + ("add_task".equals(call.getName())
                                    ? "\nAny dueAt is session-only UI metadata, not persisted in the task database." : ""));
                }
            }
            outcomes.put(call.getId(), result);
            return result;
        }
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
