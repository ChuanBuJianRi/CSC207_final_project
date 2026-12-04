package data_access.agent;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Immutable provider registration; longer prefixes win and unknown models use the fallback. */
public final class ModelProtocolRegistry implements ModelProtocolResolver {
    private final Map<String, ModelProtocol> protocols;
    private final List<String> prefixes;
    private final ModelProtocol fallback;

    public ModelProtocolRegistry(Map<String, ModelProtocol> protocols, ModelProtocol fallback) {
        this.protocols = Map.copyOf(protocols);
        this.fallback = Objects.requireNonNull(fallback);
        if (protocols.keySet().stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Protocol prefixes must not be blank.");
        }
        prefixes = this.protocols.keySet().stream()
                .sorted(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()))
                .collect(Collectors.toList());
    }

    public static ModelProtocolResolver defaults() {
        return new ModelProtocolRegistry(Map.of(
                "gemini-", new GeminiProtocol(),
                "claude-", new ClaudeProtocol(),
                "deepseek-", new OpenAiProtocol(false, false)), new OpenAiProtocol());
    }

    @Override
    public ModelProtocol resolve(String model) {
        for (String prefix : prefixes) {
            if (model.startsWith(prefix)) {
                return protocols.get(prefix);
            }
        }
        return fallback;
    }
}
