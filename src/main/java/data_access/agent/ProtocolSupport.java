package data_access.agent;

import org.json.JSONException;
import org.json.JSONObject;
import use_case.agent.AgentMessage;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolDefinition;
import use_case.agent.OpenAiResponse;
import java.util.List;
import java.util.Locale;

/** Shared wire-format primitives; no provider selection or network I/O. */
final class ProtocolSupport {
    private ProtocolSupport() { }

    static JSONObject schema(AgentToolDefinition tool) {
        try {
            return new JSONObject(tool.getParametersJson());
        } catch (JSONException exception) {
            return new JSONObject().put("type", "object")
                    .put("properties", new JSONObject());
        }
    }

    static OpenAiResponse finishStream(String content, List<AgentToolCall> calls) {
        if (content.isBlank() && calls.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        return calls.isEmpty()
                ? OpenAiResponse.success(content)
                : OpenAiResponse.toolCalls(content, calls);
    }

    static String sseData(String line) {
        if (line == null) {
            return null;
        }
        String trimmed = line.trim();
        if (trimmed.isEmpty()
                || trimmed.startsWith(":")
                || trimmed.startsWith("event:")
                || trimmed.startsWith("id:")
                || trimmed.startsWith("retry:")) {
            return null;
        }
        if (trimmed.startsWith("data:")) {
            return trimmed.substring("data:".length()).trim();
        }
        return trimmed.startsWith("{") ? trimmed : null;
    }

    static JSONObject parseJsonObject(String value) {
        if (value == null || value.isBlank()) {
            return new JSONObject();
        }
        try {
            return new JSONObject(value);
        } catch (JSONException exception) {
            return new JSONObject();
        }
    }

    static String systemText(List<AgentMessage> messages) {
        StringBuilder builder = new StringBuilder();
        for (AgentMessage message : messages) {
            if (message.getRole() == AgentMessage.Role.SYSTEM && !message.getContent().isEmpty()) {
                if (builder.length() > 0) {
                    builder.append('\n');
                }
                builder.append(message.getContent());
            }
        }
        return builder.toString();
    }

    static String normalizedEffort(String effort) {
        return effort == null ? "" : effort.trim().toLowerCase(Locale.ROOT);
    }

    static String callId(AgentToolCall call, String prefix) {
        return call.getId() == null || call.getId().isBlank()
                ? prefix + "_" + Integer.toHexString(System.identityHashCode(call))
                : call.getId();
    }

    static String arguments(AgentToolCall call) {
        return call.getArgumentsJson() == null || call.getArgumentsJson().isBlank()
                ? "{}" : call.getArgumentsJson();
    }

    static JSONObject argumentsObject(AgentToolCall call) {
        try {
            return new JSONObject(arguments(call));
        } catch (JSONException exception) {
            return new JSONObject();
        }
    }

    static String serviceRoot(String baseUrl) {
        String root = baseUrl;
        if (root.endsWith("/chat/completions")) {
            root = root.substring(0, root.length() - "/chat/completions".length());
        }
        if (root.endsWith("/v1")) {
            root = root.substring(0, root.length() - "/v1".length());
        }
        return root;
    }

}
