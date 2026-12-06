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
import static data_access.agent.ProtocolSupport.sseData;
import static data_access.agent.ProtocolSupport.parseJsonObject;
import static data_access.agent.ProtocolSupport.systemText;
import static data_access.agent.ProtocolSupport.normalizedEffort;
import static data_access.agent.ProtocolSupport.callId;
import static data_access.agent.ProtocolSupport.argumentsObject;
import static data_access.agent.ModelServiceErrors.message;
import static data_access.agent.ProtocolSupport.serviceRoot;

/** Claude wire-format encoding and decoding, independent of HTTP transport. */
public final class ClaudeProtocol implements ModelProtocol {
    @Override
    public String url(String baseUrl, String model, boolean stream) {
        return serviceRoot(baseUrl) + "/v1/messages";
    }

    @Override
    public String encode(OpenAiRequest request, boolean stream) {
        return claudeBody(request, request.getModel().trim(), stream).toString();
    }

    @Override
    public OpenAiResponse decode(String body) {
        try {
            return parseClaude(new JSONObject(body));
        } catch (JSONException exception) {
            return OpenAiResponse.failure("The model returned an invalid response.");
        }
    }

    @Override
    public OpenAiResponse decodeStream(BufferedReader reader, OpenAiStreamListener listener) throws IOException {
        return parseClaudeStream(reader, listener);
    }

    private JSONObject claudeBody(OpenAiRequest request, String model, boolean stream) {
        JSONObject body = new JSONObject();
        body.put("model", model);
        FastMode.claude(body, model);
        body.put("max_tokens", 16000);
        body.put("thinking", new JSONObject().put("type", "adaptive"));
        String effort = normalizedEffort(request.getEffort());
        body.put("output_config", new JSONObject()
                .put("effort", effort.isEmpty() ? "medium" : effort));
        String system = systemText(request.getMessages());
        if (!system.isEmpty()) {
            body.put("system", system);
        }
        JSONArray messages = new JSONArray();
        for (AgentMessage message : request.getMessages()) {
            if (message.getRole() == AgentMessage.Role.SYSTEM) {
                continue;
            }
            messages.put(claudeMessage(message));
        }
        body.put("messages", messages);
        if (request.hasTools()) {
            body.put("tools", claudeTools(request.getTools()));
        }
        if (stream) {
            body.put("stream", true);
        }
        return body;
    }

    private JSONObject claudeMessage(AgentMessage message) {
        switch (message.getRole()) {
            case USER:
                return new JSONObject().put("role", "user").put("content", userContent(message));
            case ASSISTANT:
                JSONObject assistant = new JSONObject().put("role", "assistant");
                if (!message.getProviderContentJson().isEmpty()) {
                    try {
                        assistant.put("content", new JSONArray(message.getProviderContentJson()));
                    } catch (JSONException exception) {
                        assistant.put("content", claudeAssistantBlocks(message));
                    }
                } else {
                    assistant.put("content", claudeAssistantBlocks(message));
                }
                return assistant;
            case TOOL:
                JSONArray results = new JSONArray();
                for (AgentToolResult result : message.getToolResults()) {
                    results.put(new JSONObject()
                            .put("type", "tool_result")
                            .put("tool_use_id", result.getCallId())
                            .put("content", result.getContent()));
                }
                return new JSONObject().put("role", "user").put("content", results);
            default:
                return new JSONObject().put("role", "user").put("content", userContent(message));
        }
    }

    private Object userContent(AgentMessage message) {
        if (message.getImages().isEmpty()) {
            return message.getContent();
        }
        JSONArray blocks = new JSONArray();
        for (use_case.agent.AgentImage image : message.getImages()) {
            blocks.put(
                    new JSONObject()
                            .put("type", "image")
                            .put(
                                    "source",
                                    new JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", image.getMediaType())
                                            .put("data", image.getBase64())));
        }
        return blocks.put(new JSONObject().put("type", "text").put("text", message.getContent()));
    }

    private JSONArray claudeAssistantBlocks(AgentMessage message) {
        JSONArray blocks = new JSONArray();
        if (!message.getContent().isEmpty()) {
            blocks.put(new JSONObject().put("type", "text").put("text", message.getContent()));
        }
        for (AgentToolCall call : message.getToolCalls()) {
            blocks.put(new JSONObject()
                    .put("type", "tool_use")
                    .put("id", callId(call, "toolu"))
                    .put("name", call.getName())
                    .put("input", argumentsObject(call)));
        }
        if (blocks.isEmpty()) {
            blocks.put(new JSONObject().put("type", "text").put("text", ""));
        }
        return blocks;
    }

    private JSONArray claudeTools(List<AgentToolDefinition> tools) {
        JSONArray array = new JSONArray();
        for (AgentToolDefinition tool : tools) {
            array.put(new JSONObject()
                    .put("name", tool.getName())
                    .put("description", tool.getDescription())
                    .put("input_schema", schema(tool)));
        }
        return array;
    }

    private OpenAiResponse parseClaude(JSONObject root) {
        JSONArray content = root.optJSONArray("content");
        if (content == null) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        StringBuilder text = new StringBuilder();
        List<AgentToolCall> calls = new ArrayList<>();
        for (int index = 0; index < content.length(); index++) {
            JSONObject block = content.getJSONObject(index);
            String type = block.optString("type", "");
            if ("text".equals(type)) {
                text.append(block.optString("text", ""));
            } else if ("tool_use".equals(type)) {
                Object input = block.opt("input");
                calls.add(new AgentToolCall(
                        block.optString("id", "toolu_" + index),
                        block.optString("name", ""),
                        input == null ? "{}" : input.toString()));
            }
        }
        String responseText = text.toString();
        if (responseText.isBlank() && calls.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        return calls.isEmpty()
                ? OpenAiResponse.success(responseText)
                : OpenAiResponse.toolCalls(responseText, calls, content.toString());
    }

    private OpenAiResponse parseClaudeStream(BufferedReader reader,
                                             OpenAiStreamListener listener) throws IOException {
        Map<Integer, ClaudeBlock> blocks = new TreeMap<>();
        String line;
        while ((line = reader.readLine()) != null) {
            String data = sseData(line);
            if (data == null) {
                continue;
            }
            JSONObject root;
            try {
                root = new JSONObject(data);
            } catch (JSONException exception) {
                return OpenAiResponse.failure("The model returned an invalid response.");
            }
            String type = root.optString("type", "");
            if ("error".equals(type)) {
                return OpenAiResponse.failure(message(data, 200));
            }
            if ("message_stop".equals(type)) {
                break;
            }
            if ("content_block_start".equals(type)) {
                int index = root.optInt("index", blocks.size());
                JSONObject start = root.optJSONObject("content_block");
                if (start == null) {
                    continue;
                }
                ClaudeBlock block = new ClaudeBlock();
                block.type = start.optString("type", "");
                block.id = start.optString("id", null);
                block.name = start.optString("name", null);
                block.start = start;
                String initialText = start.optString("text", "");
                if (!initialText.isEmpty()) {
                    block.text.append(initialText);
                    listener.onChunk(initialText);
                }
                block.thinking.append(start.optString("thinking", ""));
                blocks.put(index, block);
            } else if ("content_block_delta".equals(type)) {
                int index = root.optInt("index", -1);
                ClaudeBlock block = blocks.get(index);
                JSONObject delta = root.optJSONObject("delta");
                if (block == null || delta == null) {
                    continue;
                }
                String deltaType = delta.optString("type", "");
                if ("text_delta".equals(deltaType)) {
                    String chunk = delta.optString("text", "");
                    if (!chunk.isEmpty()) {
                        block.text.append(chunk);
                        listener.onChunk(chunk);
                    }
                } else if ("thinking_delta".equals(deltaType)) {
                    block.thinking.append(delta.optString("thinking", ""));
                } else if ("signature_delta".equals(deltaType)) {
                    block.signature.append(delta.optString("signature", ""));
                } else if ("input_json_delta".equals(deltaType)) {
                    block.input.append(delta.optString("partial_json", ""));
                }
            }
        }

        StringBuilder text = new StringBuilder();
        List<AgentToolCall> calls = new ArrayList<>();
        JSONArray raw = new JSONArray();
        for (Map.Entry<Integer, ClaudeBlock> entry : blocks.entrySet()) {
            ClaudeBlock block = entry.getValue();
            switch (block.type) {
                case "text":
                    text.append(block.text);
                    raw.put(new JSONObject()
                            .put("type", "text")
                            .put("text", block.text.toString()));
                    break;
                case "thinking":
                    raw.put(new JSONObject()
                            .put("type", "thinking")
                            .put("thinking", block.thinking.toString())
                            .put("signature", block.signature.toString()));
                    break;
                case "tool_use":
                    JSONObject input = parseJsonObject(block.input.toString());
                    String id = block.id == null || block.id.isBlank()
                            ? "toolu_" + entry.getKey() : block.id;
                    String name = block.name == null ? "" : block.name;
                    calls.add(new AgentToolCall(id, name, input.toString()));
                    raw.put(new JSONObject()
                            .put("type", "tool_use")
                            .put("id", id)
                            .put("name", name)
                            .put("input", input));
                    break;
                default:
                    if (block.start != null) {
                        raw.put(block.start);
                    }
                    break;
            }
        }
        String content = text.toString();
        if (content.isBlank() && calls.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        return calls.isEmpty()
                ? OpenAiResponse.success(content)
                : OpenAiResponse.toolCalls(content, calls, raw.toString());
    }

    private static final class ClaudeBlock {
        private String type;
        private String id;
        private String name;
        private JSONObject start;
        private final StringBuilder text = new StringBuilder();
        private final StringBuilder thinking = new StringBuilder();
        private final StringBuilder signature = new StringBuilder();
        private final StringBuilder input = new StringBuilder();
    }
}
