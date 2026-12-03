package use_case.agent.settings;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Immutable URL hints, with longest match first and a configured fallback. */
public final class ConfiguredModelSelector implements DefaultModelSelector {
    private final Map<String, String> models;
    private final List<String> hints;
    private final String fallback;

    public ConfiguredModelSelector(Map<String, String> models, String fallback) {
        this.models = Map.copyOf(models);
        this.fallback = Objects.requireNonNull(fallback);
        hints = this.models.keySet().stream()
                .sorted(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()))
                .collect(Collectors.toList());
    }

    public static DefaultModelSelector defaults() {
        return new ConfiguredModelSelector(Map.of(
                "deepseek", "deepseek-chat",
                "generativelanguage", "gemini-3.8-flash",
                "gemini", "gemini-3.8-flash",
                "anthropic", "claude-opus-5-5",
                "claude", "claude-opus-5-5"), "gpt-6.1-sol");
    }

    @Override
    public String select(String baseUrl) {
        String url = baseUrl == null ? "" : baseUrl.toLowerCase(Locale.ROOT);
        for (String hint : hints) {
            if (url.contains(hint)) {
                return models.get(hint);
            }
        }
        return fallback;
    }
}
