package use_case.agent.settings;

/** Active model connection settings, independent of any HTTP client implementation. */
public interface ModelConfiguration {
    String getApiKey();

    String getBaseUrl();

    void setApiKey(String apiKey);

    void setBaseUrl(String baseUrl);
}
