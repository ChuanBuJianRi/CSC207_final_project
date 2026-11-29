package interface_adapter.settings;

import data_access.AppSettings;
import data_access.OpenaiClient;
import use_case.agent.settings.AgentSettingsInteractor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsControllerTest {
    @TempDir
    Path tempDir;

    @Test
    void saveUpdatesTheClientAndPersistsTheSettings() {
        OpenaiClient client = new OpenaiClient("https://old.example/v1", "old-key");
        AppSettings settings = new AppSettings(tempDir.resolve("settings.properties"));
        SettingsController controller = new SettingsController(new AgentSettingsInteractor(client, settings));

        controller.save("new-key", "https://new.example/v1");

        assertEquals("new-key", client.getApiKey());
        assertEquals("https://new.example/v1", client.getBaseUrl());
        AppSettings loaded = AppSettings.load(tempDir.resolve("settings.properties"));
        assertEquals("new-key", loaded.getApiKey());
        assertEquals("https://new.example/v1", loaded.getBaseUrl());
    }

    @Test
    void defaultModelFollowsTheConfiguredEndpoint() {
        AppSettings settings = new AppSettings(tempDir.resolve("settings.properties"));

        assertEquals("deepseek-chat", new SettingsController(new AgentSettingsInteractor(
                new OpenaiClient("https://api.deepseek.com/v1", "key"), settings))
                .getDefaultModel());
        assertEquals("gemini-3.8-flash", new SettingsController(new AgentSettingsInteractor(
                new OpenaiClient("https://generativelanguage.googleapis.com", "key"), settings))
                .getDefaultModel());
        assertEquals("gpt-6.1-sol", new SettingsController(new AgentSettingsInteractor(
                new OpenaiClient("https://api.openai.com/v1", "key"), settings))
                .getDefaultModel());
    }

    @Test
    void blankBaseUrlKeepsTheCurrentClientBaseUrl() {
        OpenaiClient client = new OpenaiClient("https://old.example/v1", "old-key");
        AppSettings settings = new AppSettings(tempDir.resolve("settings.properties"));
        SettingsController controller = new SettingsController(new AgentSettingsInteractor(client, settings));

        controller.save("new-key", "");

        assertEquals("new-key", client.getApiKey());
        assertEquals("https://old.example/v1", client.getBaseUrl());
        assertEquals("", AppSettings.load(tempDir.resolve("settings.properties")).getBaseUrl());
    }
}
