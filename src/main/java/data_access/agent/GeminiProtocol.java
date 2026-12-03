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
import java.util.Locale;
import static data_access.agent.ProtocolSupport.schema;
import static data_access.agent.ProtocolSupport.finishStream;
import static data_access.agent.ProtocolSupport.sseData;
import static data_access.agent.ProtocolSupport.systemText;
import static data_access.agent.ProtocolSupport.normalizedEffort;
import static data_access.agent.ProtocolSupport.argumentsObject;
import static data_access.agent.ModelServiceErrors.message;
import static data_access.agent.ProtocolSupport.serviceRoot;

/** Gemini wire-format encoding and decoding, independent of HTTP transport. */
public final class GeminiProtocol implements ModelProtocol {
    @Override
    public String url(String baseUrl, String model, boolean stream) {
        return serviceRoot(baseUrl) + "/v1beta/models/" + model
                + (stream ? ":streamGenerateContent?alt=sse" : ":generateContent");
    }

    @Override
    public String encode(OpenAiRequest request, boolean stream) {
        return geminiBody(request, request.getModel().trim()).toString();
    }

    @Override
    public OpenAiResponse decode(String body) {
        try {
            return parseGemini(new JSONObject(body));
        } catch (JSONException exception) {
            return OpenAiResponse.failure("The model returned an invalid response.");
        }
    }

    @Override
    public OpenAiResponse decodeStream(BufferedReader reader, OpenAiStreamListener listener) throws IOException {
        return parseGeminiStream(reader, listener);
    }

    private JSONObject geminiBody(OpenAiRequest request, String model) {
        JSONObject body = new JSONObject();
        body.put("model", model);
        String system = systemText(request.getMessages());
        if (!system.isEmpty()) {
            body.put("systemInstruction", new JSONObject()
                    .put("parts", new JSONArray().put(new JSONObject().put("text", system))));
        }
        JSONArray contents = new JSONArray();
        for (AgentMessage message : request.getMessages()) {
            if (message.getRole() == AgentMessage.Role.SYSTEM) {
                continue;
            }
            contents.put(geminiContent(message));
        }
        body.put("contents", contents);
        String effort = normalizedEffort(request.getEffort());
        String level = effort.isEmpty() ? "MEDIUM" : effort.toUpperCase(Locale.ROOT);
        body.put("generationConfig", new JSONObject()
                .put("thinkingConfig", new JSONObject().put("thinkingLevel", level)));
        if (request.hasTools()) {
            body.put("tools", geminiTools(request.getTools()));
        }
        return body;
    }

    private JSONObject geminiContent(AgentMessage message) {
        JSONArray parts = new JSONArray();
        String role;
        switch (message.getRole()) {
            case USER:
                role = "user";
                for (use_case.agent.AgentImage image : message.getImages()) {
                    parts.put(new JSONObject().put("inlineData", new JSONObject()
                            .put("mimeType", image.getMediaType()).put("data", image.getBase64())));
                }
                parts.put(new JSONObject().put("text", message.getContent()));
                break;
            case ASSISTANT:
                role = "model";
                if (!message.getContent().isEmpty()) {
                    parts.put(new JSONObject().put("text", message.getContent()));
                }
                for (AgentToolCall call : message.getToolCalls()) {
                    parts.put(new JSONObject().put("functionCall", new JSONObject()
                            .put("name", call.getName())
                            .put("args", argumentsObject(call))));
                }
                break;
            case TOOL:
                role = "user";
                for (AgentToolResult result : message.getToolResults()) {
                    parts.put(new JSONObject().put("functionResponse", new JSONObject()
                            .put("name", result.getName())
                            .put("response", new JSONObject()
                                    .put("success", result.isSuccess())
                                    .put("content", result.getContent()))));
                }
                break;
            default:
                role = "user";
                break;
        }
        return new JSONObject().put("role", role).put("parts", parts);
    }

    private JSONArray geminiTools(List<AgentToolDefinition> tools) {
        JSONArray declarations = new JSONArray();
        for (AgentToolDefinition tool : tools) {
            declarations.put(new JSONObject()
                    .put("name", tool.getName())
                    .put("description", tool.getDescription())
                    .put("parameters", geminiSchema(schema(tool))));
        }
        return new JSONArray().put(new JSONObject().put("functionDeclarations", declarations));
    }

    private static Object geminiSchema(Object value) {
        if (value instanceof JSONObject) {
            JSONObject source = (JSONObject) value;
            JSONObject result = new JSONObject();
            for (String key : source.keySet()) {
                switch (key) {
                    case "type":
                        result.put("type", source.optString("type", "")
                                .toUpperCase(Locale.ROOT));
                        break;
                    case "description":
                    case "required":
                    case "enum":
                        result.put(key, source.get(key));
                        break;
                    case "properties":
                        JSONObject properties = source.optJSONObject("properties");
                        JSONObject converted = new JSONObject();
                        if (properties != null) {
                            for (String property : properties.keySet()) {
                                converted.put(property, geminiSchema(properties.get(property)));
                            }
                        }
                        result.put("properties", converted);
                        break;
                    case "items":
                        result.put("items", geminiSchema(source.get("items")));
                        break;
                    default:
                        break;
                }
            }
            return result;
        }
        if (value instanceof JSONArray) {
            JSONArray source = (JSONArray) value;
            JSONArray result = new JSONArray();
            for (int index = 0; index < source.length(); index++) {
                result.put(geminiSchema(source.get(index)));
            }
            return result;
        }
        return value;
    }

    private OpenAiResponse parseGemini(JSONObject root) {
        JSONArray candidates = root.optJSONArray("candidates");
        if (candidates == null || candidates.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
        if (content == null) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        JSONArray parts = content.optJSONArray("parts");
        StringBuilder text = new StringBuilder();
        List<AgentToolCall> calls = new ArrayList<>();
        if (parts != null) {
            for (int index = 0; index < parts.length(); index++) {
                JSONObject part = parts.getJSONObject(index);
                String partText = part.optString("text", "");
                if (!partText.isEmpty()) {
                    text.append(partText);
                }
                JSONObject functionCall = part.optJSONObject("functionCall");
                if (functionCall != null) {
                    Object args = functionCall.opt("args");
                    calls.add(new AgentToolCall(
                            functionCall.optString("id", "gemini_" + index),
                            functionCall.optString("name", ""),
                            args == null ? "{}" : args.toString()));
                }
            }
        }
        String responseText = text.toString();
        if (responseText.isBlank() && calls.isEmpty()) {
            return OpenAiResponse.failure("The model returned no text.");
        }
        return calls.isEmpty()
                ? OpenAiResponse.success(responseText)
                : OpenAiResponse.toolCalls(responseText, calls);
    }

    private OpenAiResponse parseGeminiStream(BufferedReader reader,
                                             OpenAiStreamListener listener) throws IOException {
        StringBuilder text = new StringBuilder();
        List<AgentToolCall> calls = new ArrayList<>();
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
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.isEmpty()) {
                continue;
            }
            JSONObject candidate = candidates.optJSONObject(0);
            JSONObject content = candidate == null ? null : candidate.optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts == null) {
                continue;
            }
            for (int index = 0; index < parts.length(); index++) {
                JSONObject part = parts.optJSONObject(index);
                if (part == null) {
                    continue;
                }
                String chunk = part.optString("text", "");
                if (!chunk.isEmpty()) {
                    text.append(chunk);
                    listener.onChunk(chunk);
                }
                JSONObject functionCall = part.optJSONObject("functionCall");
                if (functionCall != null) {
                    Object args = functionCall.opt("args");
                    calls.add(new AgentToolCall(
                            functionCall.optString("id", "gemini_" + calls.size()),
                            functionCall.optString("name", ""),
                            args == null ? "{}" : args.toString()));
                }
            }
        }
        return finishStream(text.toString(), calls);
    }
}
