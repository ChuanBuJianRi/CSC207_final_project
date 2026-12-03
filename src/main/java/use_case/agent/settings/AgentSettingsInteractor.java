package use_case.agent.settings;

import java.util.Objects;

/** Saves Agent configuration before changing the active model connection. */
public final class AgentSettingsInteractor implements AgentSettingsInputBoundary {
    private final ModelConfiguration connection;
    private final AgentSettingsDataAccess settings;
    private final DefaultModelSelector models;

    public AgentSettingsInteractor(ModelConfiguration connection, AgentSettingsDataAccess settings) {
        this(connection, settings, ConfiguredModelSelector.defaults());
    }

    public AgentSettingsInteractor(ModelConfiguration connection, AgentSettingsDataAccess settings,
                                   DefaultModelSelector models) {
        this.models = Objects.requireNonNull(models);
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
        return models.select(getBaseUrl());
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
