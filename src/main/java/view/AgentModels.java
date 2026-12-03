package view;

/**
 * Models and fixed reasoning default shared by both assistant windows.
 */
public final class AgentModels {
    public static final String[] MODELS = {
            "gpt-6.1-sol", "gemini-3.8-flash", "claude-opus-5-5", "deepseek-chat"};
    public static final String DEFAULT_EFFORT = "medium";

    private AgentModels() {
    }
}
