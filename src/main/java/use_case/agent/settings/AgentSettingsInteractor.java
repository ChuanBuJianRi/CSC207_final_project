package use_case.agent.settings;

import java.util.Locale;

/** Saves Agent configuration before changing the active model connection. */
public final class AgentSettingsInteractor implements AgentSettingsInputBoundary {
    private final ModelConfiguration connection;
    private final AgentSettingsDataAccess settings;

    public AgentSettingsInteractor(ModelConfiguration connection, AgentSettingsDataAccess settings) {
        this.connection = connection;
        this.settings = settings;
    }

    @Override
    public String getApiKey() {
        return connection.getApiKey();
    }

    @Override
    public String getBaseUrl() {
        return connection.getBaseUrl();
    }

    @Override
    public String getDefaultModel() {
        String url = getBaseUrl() == null ? "" : getBaseUrl().toLowerCase(Locale.ROOT);
        if (url.contains("deepseek")) {
            return "deepseek-chat";
        }
        if (url.contains("generativelanguage") || url.contains("gemini")) {
            return "gemini-3.8-flash";
        }
        if (url.contains("anthropic") || url.contains("claude")) {
            return "claude-opus-5-5";
        }
        return "gpt-6.1-sol";
    }

    @Override
    public void save(String apiKey, String baseUrl) {
        String key = apiKey == null ? "" : apiKey.trim();
        String url = baseUrl == null ? "" : baseUrl.trim();
        // A failed durable write must not silently change this session's active credentials.
        settings.save(key, url);
        connection.setApiKey(key);
        if (!url.isEmpty()) {
            connection.setBaseUrl(url);
        }
    }
}
