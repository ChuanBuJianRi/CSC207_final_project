package data_access;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppSettingsTest {
    @TempDir
    Path tempDir;

    @Test
    void savesAndReloadsTheApiSettings() {
        Path file = tempDir.resolve("nested").resolve("settings.properties");
        AppSettings settings = new AppSettings(file);

        settings.save("  key-123  ", "  https://gateway.example/v1  ");

        AppSettings loaded = AppSettings.load(file);
        assertEquals("key-123", loaded.getApiKey());
        assertEquals("https://gateway.example/v1", loaded.getBaseUrl());
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void missingFileLoadsEmptySettings() {
        AppSettings settings = AppSettings.load(tempDir.resolve("missing.properties"));

        assertEquals("", settings.getApiKey());
        assertEquals("", settings.getBaseUrl());
    }

    @Test
    void savingBlankValuesClearsTheStoredValues() {
        Path file = tempDir.resolve("settings.properties");
        AppSettings settings = new AppSettings(file);
        settings.save("key", "https://gateway.example/v1");

        settings.save("", "");

        AppSettings loaded = AppSettings.load(file);
        assertEquals("", loaded.getApiKey());
        assertEquals("", loaded.getBaseUrl());
    }
}
