package interface_adapter.settings;

import use_case.agent.settings.AgentSettingsInputBoundary;

/** Adapts the settings dialog to the Agent configuration use case. */
public final class SettingsController {
    private final AgentSettingsInputBoundary settings;

    public SettingsController(AgentSettingsInputBoundary settings) {
        this.settings = settings;
    }

    public String getApiKey() {
        return settings.getApiKey();
    }

    public String getBaseUrl() {
        return settings.getBaseUrl();
    }

    public String getDefaultModel() {
        return settings.getDefaultModel();
    }

    public void save(String apiKey, String baseUrl) {
        settings.save(apiKey, baseUrl);
    }
}
