package use_case.agent;

import entity.Memory;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AgentInteractor implements AgentInputBoundary {
    private static final int MAX_TOOL_ROUNDS = 5;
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
    private final ConversationHistory history = new ConversationHistory();
    private final AgentPrompt prompt;
    private final AgentToolPolicy policy;

    public AgentInteractor(OpenAiGateway openAiGateway, AgentOutputBoundary agentOutputBoundary,
                           AgentDataAccessInterface agentDataAccessInterface) {
        this(openAiGateway, agentOutputBoundary, agentDataAccessInterface, NO_TOOLS);
    }

    public AgentInteractor(OpenAiGateway openAiGateway, AgentOutputBoundary agentOutputBoundary,
                           AgentDataAccessInterface agentDataAccessInterface,
                           AgentToolRegistry toolRegistry) {
        this(openAiGateway, agentOutputBoundary, agentDataAccessInterface, toolRegistry,
                new StudyAgentPrompt(java.time.Clock.systemDefaultZone()), ReviewedToolPolicy.defaults());
    }

    public AgentInteractor(OpenAiGateway openAiGateway, AgentOutputBoundary agentOutputBoundary,
                           AgentDataAccessInterface agentDataAccessInterface, AgentToolRegistry toolRegistry,
                           AgentPrompt prompt, AgentToolPolicy policy) {
        this.prompt = java.util.Objects.requireNonNull(prompt);
        this.policy = java.util.Objects.requireNonNull(policy);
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
        if (userMessage.isEmpty() && !agentInputData.getImages().isEmpty()) {
            userMessage = "Please help me understand the attached images.";
        }
        boolean supportsImages = openAiGateway.supportsImages(model);
        if (!supportsImages && !agentInputData.getImages().isEmpty()) {
            agentOutputBoundary.prepareFailView(
                    "The selected model does not support images. Choose an image-capable model.");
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
            agentOutputBoundary.prepareFailView(
                    "Could not load memories: " + exception.getMessage());
            return;
        }

        List<AgentMessage> messages = new ArrayList<>(prompt.messages(userMessage, memories, history.snapshot()));
        if (!agentInputData.getImages().isEmpty()) {
            for (int index = messages.size() - 1; index >= 0; index--) {
                if (messages.get(index).getRole() == AgentMessage.Role.USER) {
                    messages.set(
                            index,
                            AgentMessage.user(
                                    messages.get(index).getContent(), agentInputData.getImages()));
                    break;
                }
            }
        }
        // Text-only models cannot replay earlier image attachments either.
        if (!supportsImages) {
            messages.replaceAll(
                    message ->
                            message.getImages().isEmpty()
                                    ? message
                                    : AgentMessage.user(
                                            message.getContent()
                                                    + "\n"
                                                    + "[Earlier image omitted for this text-only"
                                                    + " model.]"));
        }
        List<AgentToolDefinition> tools = new ArrayList<>();
        for (AgentToolDefinition definition : toolRegistry.getDefinitions()) {
            tools.add(policy.definition(definition));
        }

        String finalContent;
        ReviewedToolSession creations = new ReviewedToolSession(
                agentInputData.getCreationReview(), toolRegistry, policy);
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

        history.remember(userMessage, finalContent, agentInputData.getImages());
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

    @Override public synchronized void clearConversation() { history.clear(); }

}
