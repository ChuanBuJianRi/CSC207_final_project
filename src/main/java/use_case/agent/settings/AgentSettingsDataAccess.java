package use_case.agent.settings;

/** Durable storage needed by the Agent settings use case. */
public interface AgentSettingsDataAccess {
    void save(String apiKey, String baseUrl);
}
