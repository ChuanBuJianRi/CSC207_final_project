package interface_adapter.settings;

import data_access.AppSettings;
import data_access.OpenaiClient;

import java.util.Locale;

/**
 * Reads the current model credentials and applies changes made in the GUI.
 */
public final class SettingsController {
    private final OpenaiClient openaiClient;
    private final AppSettings appSettings;

    public SettingsController(OpenaiClient openaiClient, AppSettings appSettings) {
        this.openaiClient = openaiClient;
        this.appSettings = appSettings;
    }

    public String getApiKey() {
        return openaiClient.getApiKey();
    }

    public String getBaseUrl() {
        return openaiClient.getBaseUrl();
    }

    /**
     * Picks a sensible initial model for the configured endpoint. The user
     * can still edit the model field in either agent panel.
     */
    public String getDefaultModel() {
        String url = openaiClient.getBaseUrl() == null
                ? "" : openaiClient.getBaseUrl().toLowerCase(Locale.ROOT);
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

    public void save(String apiKey, String baseUrl) {
        String key = apiKey == null ? "" : apiKey.trim();
        String url = baseUrl == null ? "" : baseUrl.trim();
        openaiClient.setApiKey(key);
        if (!url.isEmpty()) {
            openaiClient.setBaseUrl(url);
        }
        appSettings.save(key, url);
    }
}
