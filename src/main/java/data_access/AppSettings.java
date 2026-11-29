package data_access;

import use_case.agent.settings.AgentSettingsDataAccess;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/**
 * Persists the API key and model base URL chosen in the GUI.
 *
 * The file lives under the gitignored data/ folder and is written with
 * owner-only permissions where the platform supports them.
 */
public final class AppSettings implements AgentSettingsDataAccess {
    public static final String DEFAULT_PATH = "data/settings.properties";
    public static final String API_KEY = "apiKey";
    public static final String BASE_URL = "baseUrl";

    private final Path path;
    private String apiKey = "";
    private String baseUrl = "";

    public AppSettings(Path path) {
        this.path = path.toAbsolutePath().normalize();
    }

    public static AppSettings load() {
        return load(Path.of(DEFAULT_PATH));
    }

    public static AppSettings load(Path path) {
        AppSettings settings = new AppSettings(path);
        settings.read();
        return settings;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public Path getPath() {
        return path;
    }

    public void save(String apiKey, String baseUrl) {
        String key = apiKey == null ? "" : apiKey.trim();
        String url = baseUrl == null ? "" : baseUrl.trim();
        Properties properties = new Properties();
        properties.setProperty(API_KEY, key);
        properties.setProperty(BASE_URL, url);
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (OutputStream output = Files.newOutputStream(path)) {
                properties.store(output, "Desktop Assistant API settings");
            }
            try {
                Files.setPosixFilePermissions(path,
                        PosixFilePermissions.fromString("rw-------"));
            } catch (UnsupportedOperationException | IOException ignored) {
                // Non-POSIX filesystems keep their default permissions.
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save the API settings.", exception);
        }
        this.apiKey = key;
        this.baseUrl = url;
    }

    private void read() {
        if (!Files.isRegularFile(path)) {
            return;
        }
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            properties.load(input);
        } catch (IOException exception) {
            return;
        }
        apiKey = properties.getProperty(API_KEY, "").trim();
        baseUrl = properties.getProperty(BASE_URL, "").trim();
    }
}
