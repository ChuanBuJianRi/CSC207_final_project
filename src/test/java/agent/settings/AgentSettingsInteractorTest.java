package agent.settings;

import org.junit.jupiter.api.Test;
import use_case.agent.settings.AgentSettingsInteractor;
import use_case.agent.settings.ModelConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgentSettingsInteractorTest {
    @Test
    void aNewModelSelectionPolicyDoesNotChangeSettingsPersistence() {
        ConnectionFake connection = new ConnectionFake();
        AgentSettingsInteractor interactor = new AgentSettingsInteractor(connection, (key, url) -> { },
                url -> "custom-model");
        assertEquals("custom-model", interactor.getDefaultModel());
        interactor.save("new-key", "https://new.example");
        assertEquals("new-key", connection.getApiKey());
        assertEquals("custom-model", interactor.getDefaultModel());
    }

    @Test
    void failedPersistenceLeavesTheActiveConnectionUnchanged() {
        ConnectionFake connection = new ConnectionFake();
        AgentSettingsInteractor interactor = new AgentSettingsInteractor(connection, (key, url) -> {
            throw new IllegalStateException("Disk is full.");
        });

        assertThrows(IllegalStateException.class, () -> interactor.save("new-key", "https://new.example"));
        assertEquals("old-key", connection.getApiKey());
        assertEquals("https://old.example", connection.getBaseUrl());
    }

    @Test
    void persistenceReceivesNormalizedValuesBeforeTheConnectionChanges() {
        ConnectionFake connection = new ConnectionFake();
        AgentSettingsInteractor interactor = new AgentSettingsInteractor(connection, (key, url) -> {
            assertEquals("new-key", key);
            assertEquals("https://new.example", url);
            assertEquals("old-key", connection.getApiKey());
        });

        interactor.save(" new-key ", " https://new.example ");
        assertEquals("new-key", interactor.getApiKey());
        assertEquals("https://new.example", interactor.getBaseUrl());
    }

    private static final class ConnectionFake implements ModelConfiguration {
        private String key = "old-key";
        private String url = "https://old.example";

        @Override
        public String getApiKey() {
            return key;
        }

        @Override
        public String getBaseUrl() {
            return url;
        }

        @Override
        public void setApiKey(String value) {
            key = value;
        }

        @Override
        public void setBaseUrl(String value) {
            url = value;
        }
    }
}
