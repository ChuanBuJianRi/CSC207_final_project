package use_case.agent.settings;

/** Operations exposed to the settings controller; no file or network types cross this boundary. */
public interface AgentSettingsInputBoundary {
    String getApiKey();

    String getBaseUrl();

    String getDefaultModel();

    void save(String apiKey, String baseUrl);
}
