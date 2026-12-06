package data_access.agent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.agent.AgentMessage;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolDefinition;
import use_case.agent.AgentToolResult;
import use_case.agent.OpenAiRequest;
import use_case.agent.OpenAiResponse;
import use_case.agent.OpenAiStreamListener;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import static data_access.agent.ProtocolSupport.schema;
import static data_access.agent.ProtocolSupport.finishStream;
import static data_access.agent.ProtocolSupport.sseData;
import static data_access.agent.ProtocolSupport.normalizedEffort;
import static data_access.agent.ProtocolSupport.callId;
import static data_access.agent.ProtocolSupport.arguments;
import static data_access.agent.ModelServiceErrors.message;

/** OpenAi wire-format encoding and decoding, independent of HTTP transport. */
public final class OpenAiProtocol implements ModelProtocol {
    private final boolean reasoningEffort;
    private final boolean images;

    public OpenAiProtocol() { this(true); }

    public OpenAiProtocol(boolean reasoningEffort) { this(reasoningEffort, true); }

    public OpenAiProtocol(boolean reasoningEffort, boolean images) {
        this.reasoningEffort = reasoningEffort;
        this.images = images;
    }

    @Override
    public boolean supportsImages() {
        return images;
    }

    @Override
    public String url(String baseUrl, String model, boolean stream) {
        return chatCompletionsUrl(baseUrl);
    }

    @Override
    public String encode(OpenAiRequest request, boolean stream) {
        return openAiBody(request, request.getModel().trim(), stream).toString();
    }

    @Override
    public OpenAiResponse decode(String body) {
        try {
            return parseOpenAi(new JSONObject(body));
        } catch (JSONException exception) {
            return OpenAiResponse.failure("The model returned an invalid response.");
        }
    }

    @Override
    public OpenAiResponse decodeStream(BufferedReader reader, OpenAiStreamListener listener) throws IOException {
        return parseOpenAiStream(reader, listener);
    }

    private JSONObject openAiBody(OpenAiRequest request, String model, boolean stream) {
        JSONObject body = new JSONObject();
        body.put("model", model);
        FastMode.openAi(body, model, reasoningEffort);
        String effort = normalizedEffort(request.getEffort());
        if (!effort.isEmpty() && reasoningEffort) {
            body.put("reasoning_effort", effort);
        }
        body.put("messages", openAiMessages(request.getMessages()));
        if (request.hasTools()) {
            body.put("tools", openAiTools(request.getTools()));
        }
        if (stream) {
            body.put("stream", true);
        }
        return body;
    }

    private JSONArray openAiMessages(List<AgentMessage> messages) {
        JSONArray array = new JSONArray();
        for (AgentMessage message : messages) {
            switch (message.getRole()) {
                case SYSTEM:
                    array.put(new JSONObject()
                            .put("role", "system").put("content", message.getContent()));
                    break;
                case USER:
                    array.put(new JSONObject()
                            .put("role", "user").put("content", userContent(message)));
                    break;
                case ASSISTANT:
                    JSONObject assistant = new JSONObject().put("role", "assistant");
                    assistant.put("content", message.getContent().isEmpty()
                            ? JSONObject.NULL : message.getContent());
                    if (!message.getToolCalls().isEmpty()) {
                        JSONArray calls = new JSONArray();
                        for (AgentToolCall call : message.getToolCalls()) {
                            calls.put(new JSONObject()
                                    .put("id", callId(call, "call"))
                                    .put("type", "function")
                                    .put("function", new JSONObject()
                                            .put("name", call.getName())
                                            .put("arguments", arguments(call))));
                        }
                        assistant.put("tool_calls", calls);
                    }
                    array.put(assistant);
                    break;
                case TOOL:
                    for (AgentToolResult result : message.getToolResults()) {
                        array.put(new JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", result.getCallId())
                                .put("content", result.getContent()));
                    }
                    break;
                default:
                    break;
            }
        }
        return array;
    }

    private Object userContent(AgentMessage message) {
        if (message.getImages().isEmpty()) {
            return message.getContent();
        }
        JSONArray parts =
                new JSONArray()
                        .put(
                                new JSONObject()
                                        .put("type", "text")
                                        .put("text", message.getContent()));
        for (use_case.agent.AgentImage image : message.getImages()) {
            parts.put(new JSONObject().put("type", "image_url").put("image_url", new JSONObject()
                    .put("url", "data:" + image.getMediaType() + ";base64," + image.getBase64())));
        }
        return parts;
    }

    private JSONArray openAiTools(List<AgentToolDefinition> tools) {
        JSONArray array = new JSONArray();
        for (AgentToolDefinition tool : tools) {
            array.put(new JSONObject()
                    .put("type", "function")
                    .put("function", new JSONObject()
                            .put("name", tool.getName())
                            .put("description", tool.getDescription())
                            .put("parameters", schema(tool))));
        }
        return array;
    }

    private OpenAiResponse parseOpenAi(JSONObject root) {
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        JSONObject message = choices.getJSONObject(0).optJSONObject("message");
        if (message == null) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        String content = message.isNull("content") ? "" : message.optString("content", "");
        List<AgentToolCall> calls = new ArrayList<>();
        JSONArray toolCalls = message.optJSONArray("tool_calls");
        if (toolCalls != null) {
            for (int index = 0; index < toolCalls.length(); index++) {
                JSONObject call = toolCalls.getJSONObject(index);
                JSONObject function = call.optJSONObject("function");
                if (function == null) {
                    continue;
                }
                Object arguments = function.opt("arguments");
                calls.add(new AgentToolCall(
                        call.optString("id", "call_" + index),
                        function.optString("name", ""),
                        arguments == null ? "{}" : arguments.toString()));
            }
        }
        if (content.isBlank() && calls.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        return calls.isEmpty()
                ? OpenAiResponse.success(content)
                : OpenAiResponse.toolCalls(content, calls);
    }

    private OpenAiResponse parseOpenAiStream(BufferedReader reader,
                                             OpenAiStreamListener listener) throws IOException {
        StringBuilder text = new StringBuilder();
        Map<Integer, ToolCallBuilder> calls = new TreeMap<>();
        String line;
        while ((line = reader.readLine()) != null) {
            String data = sseData(line);
            if (data == null) {
                continue;
            }
            if ("[DONE]".equals(data)) {
                break;
            }
            JSONObject root;
            try {
                root = new JSONObject(data);
            } catch (JSONException exception) {
                return OpenAiResponse.failure("The model returned an invalid response.");
            }
            if (root.has("error")) {
                return OpenAiResponse.failure(message(data, 200));
            }
            JSONArray choices = root.optJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                continue;
            }
            JSONObject choice = choices.optJSONObject(0);
            JSONObject delta = choice == null ? null : choice.optJSONObject("delta");
            if (delta == null) {
                continue;
            }
            if (!delta.isNull("content")) {
                String chunk = delta.optString("content", "");
                if (!chunk.isEmpty()) {
                    text.append(chunk);
                    listener.onChunk(chunk);
                }
            }
            JSONArray toolCalls = delta.optJSONArray("tool_calls");
            if (toolCalls == null) {
                continue;
            }
            for (int index = 0; index < toolCalls.length(); index++) {
                JSONObject call = toolCalls.optJSONObject(index);
                if (call == null) {
                    continue;
                }
                int callIndex = call.optInt("index", index);
                ToolCallBuilder builder = calls.computeIfAbsent(
                        callIndex, key -> new ToolCallBuilder());
                String id = call.optString("id", "");
                if (!id.isEmpty()) {
                    builder.id = id;
                }
                JSONObject function = call.optJSONObject("function");
                if (function != null) {
                    String name = function.optString("name", "");
                    if (!name.isEmpty()) {
                        builder.name = name;
                    }
                    Object arguments = function.opt("arguments");
                    if (arguments != null) {
                        builder.arguments.append(arguments);
                    }
                }
            }
        }
        return finishStream(text.toString(), buildToolCalls(calls));
    }

    private static List<AgentToolCall> buildToolCalls(Map<Integer, ToolCallBuilder> calls) {
        List<AgentToolCall> results = new ArrayList<>();
        for (Map.Entry<Integer, ToolCallBuilder> entry : calls.entrySet()) {
            ToolCallBuilder builder = entry.getValue();
            String id = builder.id == null || builder.id.isBlank()
                    ? "call_" + entry.getKey() : builder.id;
            results.add(new AgentToolCall(
                    id,
                    builder.name == null ? "" : builder.name,
                    builder.arguments.length() == 0 ? "{}" : builder.arguments.toString()));
        }
        return results;
    }

    private static final class ToolCallBuilder {
        private String id;
        private String name;
        private final StringBuilder arguments = new StringBuilder();
    }

    private String chatCompletionsUrl(String baseUrl) {
        if (baseUrl.endsWith("/chat/completions")) {
            return baseUrl;
        }
        if (baseUrl.endsWith("/v1")) {
            return baseUrl + "/chat/completions";
        }
        return baseUrl + "/v1/chat/completions";
    }
}
