package data_access.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import use_case.agent.AgentImage;
import use_case.agent.AgentMessage;
import use_case.agent.OpenAiRequest;

import java.util.List;

class MultimodalRequestTest {
    private final AgentImage image = new AgentImage("test.png", "image/png", new byte[]{1, 2, 3});
    private OpenAiRequest request(String model) {
        return new OpenAiRequest(
                model, List.of(AgentMessage.user("Explain", List.of(image))), "medium", List.of());
    }

    @Test void openAiSendsImageBytesAndRequestsMediumFast() {
        JSONObject body = new JSONObject(new OpenAiProtocol().encode(request("gpt-6.1-sol"), true));
        assertEquals("medium", body.getString("reasoning_effort"));
        assertEquals("priority", body.getString("service_tier"));
        JSONArray content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content");
        assertEquals("Explain", content.getJSONObject(0).getString("text"));
        assertEquals(
                "data:image/png;base64,AQID",
                content.getJSONObject(1).getJSONObject("image_url").getString("url"));
    }

    @Test void geminiSendsInlineImageAndMediumWithoutInventingSpeedOption() {
        JSONObject body =
                new JSONObject(new GeminiProtocol().encode(request("gemini-3.8-flash"), false));
        JSONObject imagePart = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
                .getJSONObject(0).getJSONObject("inlineData");
        assertEquals("image/png", imagePart.getString("mimeType"));
        assertEquals("AQID", imagePart.getString("data"));
        assertEquals(
                "MEDIUM",
                body.getJSONObject("generationConfig")
                        .getJSONObject("thinkingConfig")
                        .getString("thinkingLevel"));
        assertFalse(body.has("speed"));
        assertFalse(body.has("service_tier"));
    }

    @Test void claudeSendsImageSourceAndMediumFast() {
        JSONObject body =
                new JSONObject(new ClaudeProtocol().encode(request("claude-opus-5-5"), true));
        JSONObject source = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
                .getJSONObject(0).getJSONObject("source");
        assertEquals("base64", source.getString("type"));
        assertEquals("image/png", source.getString("media_type"));
        assertEquals("AQID", source.getString("data"));
        assertEquals("fast", body.getString("speed"));
        assertEquals("medium", body.getJSONObject("output_config").getString("effort"));
    }

    @Test void unknownModelsAndDeepseekDoNotReceiveFastParameters() {
        assertFalse(
                new JSONObject(new OpenAiProtocol(false).encode(request("deepseek-chat"), false))
                        .has("service_tier"));
        assertFalse(
                new JSONObject(new OpenAiProtocol().encode(request("custom-model"), false))
                        .has("service_tier"));
        assertFalse(
                new JSONObject(new ClaudeProtocol().encode(request("claude-custom"), false))
                        .has("speed"));
    }

    @Test void fastFallbackRequiresAnExplicitRejectionAndPreservesImagesAndEffort() {
        String original = new OpenAiProtocol().encode(request("gpt-6.1-sol"), true);
        JSONObject retry =
                new JSONObject(
                        FastMode.fallbackBody(original, 400, "Unknown parameter: service_tier"));
        assertFalse(retry.has("service_tier"));
        assertEquals("medium", retry.getString("reasoning_effort"));
        assertTrue(retry.getBoolean("stream"));
        assertTrue(retry.getJSONArray("messages").toString().contains("AQID"));
        assertNull(FastMode.fallbackBody(original, 401, "Invalid API key"));
        assertNull(FastMode.fallbackBody(original, 400, "Invalid image format"));
        assertNull(FastMode.fallbackBody(original, 429, "service_tier unavailable"));
    }
}
