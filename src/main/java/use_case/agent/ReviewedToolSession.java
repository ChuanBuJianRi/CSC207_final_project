package use_case.agent;

/** Confirmation and duplicate suppression are scoped to a single model turn. */
final class ReviewedToolSession {
    private final AgentCreationReview review;
    private final AgentToolRegistry toolRegistry;
    private final AgentToolPolicy policy;
    private final java.util.Map<String, AgentToolResult> outcomes = new java.util.HashMap<>();
    private boolean discarded;

    ReviewedToolSession(AgentCreationReview review, AgentToolRegistry toolRegistry, AgentToolPolicy policy) {
        this.review = review;
        this.toolRegistry = toolRegistry;
        this.policy = policy;
    }

    AgentToolResult execute(AgentToolCall call) {
        if (!policy.requiresReview(call.getName())) {
            return toolRegistry.execute(call);
        }
        if (outcomes.containsKey(call.getId())) {
            return outcomes.get(call.getId());
        }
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
                if (result == null) {
                    result = AgentToolResult.failure(call.getId(), call.getName(), "Creation returned no result.");
                }
                review.completed(result);
                if (result.isSuccess()) {
                    result = AgentToolResult.success(call.getId(), call.getName(),
                            result.getContent() + "\nUser-confirmed fields: " + approved.getArgumentsJson());
                }
            }
        }
        outcomes.put(call.getId(), result);
        return result;
    }
}
