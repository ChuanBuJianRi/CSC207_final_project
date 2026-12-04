package data_access.agent;

import com.sun.net.httpserver.HttpServer;
import data_access.OpenaiClient;
import java.io.BufferedReader;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import use_case.agent.OpenAiRequest;
import use_case.agent.OpenAiResponse;
import use_case.agent.OpenAiStreamListener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelProtocolExtensionTest {
    @Test
    void invalidConnectionConfigurationReturnsFailureForBothRequestModes() {
        OpenaiClient client = new OpenaiClient("not an absolute URL", "test-key");
        assertFalse(client.complete(new OpenAiRequest("model", "hi")).isSuccess());
        List<String> chunks = new ArrayList<>();
        assertFalse(client.complete(new OpenAiRequest("model", "hi"), chunks::add).isSuccess());
        assertTrue(chunks.isEmpty());
    }

    @Test
    void aNewProtocolWorksThroughTheUnmodifiedHttpClient() throws Exception {
        List<String> bodies = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/custom", exchange -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "custom answer".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            ModelProtocol custom = new ModelProtocol() {
                @Override public boolean supportsImages() { return false; }
                @Override public String url(String base, String model, boolean stream) { return base + "/custom"; }
                @Override public String encode(OpenAiRequest request, boolean stream) {
                    return request.getModel() + ":" + stream;
                }
                @Override public OpenAiResponse decode(String body) { return OpenAiResponse.success(body); }
                @Override public OpenAiResponse decodeStream(BufferedReader reader, OpenAiStreamListener listener)
                        throws IOException {
                    String text = reader.readLine();
                    listener.onChunk(text);
                    return OpenAiResponse.success(text);
                }
            };
            ModelProtocol fallback = new OpenAiProtocol();
            ModelProtocolResolver resolver = new ModelProtocolRegistry(
                    Map.of("new-", fallback, "new-provider-", custom), fallback);
            assertSame(custom, resolver.resolve("new-provider-test"));
            assertSame(fallback, resolver.resolve("unknown-model"));
            OpenaiClient client = new OpenaiClient("http://127.0.0.1:" + server.getAddress().getPort(),
                    "test-key", HttpClient.newHttpClient(), resolver);
            assertFalse(client.supportsImages("new-provider-test"));
            assertEquals("custom answer",
                    client.complete(new OpenAiRequest("new-provider-test", "hello")).getContent());
            List<String> chunks = new ArrayList<>();
            assertTrue(client.complete(new OpenAiRequest("new-provider-test", "hello"), chunks::add).isSuccess());
            assertEquals(List.of("custom answer"), chunks);
            assertEquals(List.of("new-provider-test:false", "new-provider-test:true"), bodies);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void defaultModelImageCapabilitiesAreAvailableWithoutCredentialsOrNetwork() {
        OpenaiClient client = new OpenaiClient("not a URL", "");
        assertFalse(client.supportsImages("deepseek-chat"));
        assertFalse(client.supportsImages(" deepseek-reasoner "));
        for (String model : List.of("gpt-6.1-sol", "gemini-3.8-flash", "claude-opus-5-5", "custom-model")) {
            assertTrue(client.supportsImages(model), model);
        }
    }

    @Test
    void registeredImageCapabilitiesAreIndependentOfModelNameAndReasoningSupport() {
        ModelProtocolResolver resolver = new ModelProtocolRegistry(Map.of(
                "custom-", new OpenAiProtocol(true, false),
                "custom-vision-", new OpenAiProtocol(false, true),
                "deepseek-", new OpenAiProtocol(false, false),
                "deepseek-future-vision-", new OpenAiProtocol()), new OpenAiProtocol());
        OpenaiClient client = new OpenaiClient("not a URL", "", HttpClient.newHttpClient(), resolver);
        assertFalse(client.supportsImages("custom-text"));
        assertTrue(client.supportsImages("custom-vision-model"));
        assertFalse(client.supportsImages("deepseek-chat"));
        assertTrue(client.supportsImages("deepseek-future-vision-model"));
        assertTrue(client.supportsImages("unknown-model"));
    }

    @Test
    void deepseekRetainsItsCompatibleFormatWithoutReasoningEffort() {
        ModelProtocol protocol = ModelProtocolRegistry.defaults().resolve("deepseek-chat");
        String json = protocol.encode(new OpenAiRequest("deepseek-chat", "hello", "high"), true);
        assertTrue(json.contains("\"stream\":true"));
        assertFalse(json.contains("reasoning_effort"));
    }
}
