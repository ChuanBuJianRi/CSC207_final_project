package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import use_case.agent.AgentImage;
import use_case.agent.AgentMessage;
import use_case.agent.OpenAiRequest;
import use_case.agent.OpenAiResponse;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

class FastModeTransportTest {
    @Test void fallbackRetainsImagesAndAuthenticationForBothProviders() throws Exception {
        for (String model : List.of("gpt-6.1-sol", "claude-opus-5-5")) {
            try (Fixture fixture = new Fixture()) {
                boolean claude = model.startsWith("claude");
                String speedKey = claude ? "speed" : "service_tier";
                fixture.statuses = new int[]{422, 200};
                fixture.responses =
                        new String[] {
                            "{\"error\":{\"message\":\"Unsupported " + speedKey + "\"}}",
                            claude
                                    ? "{\"content\":[{\"type\":\"text\",\"text\":\"OK\"}]}"
                                    : "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}"
                        };
                AgentImage image = new AgentImage("diagram.png", "image/png", new byte[]{1, 2, 3});
                OpenAiResponse response =
                        fixture.client()
                                .complete(
                                        new OpenAiRequest(
                                                model,
                                                List.of(
                                                        AgentMessage.user(
                                                                "Explain", List.of(image))),
                                                "medium",
                                                List.of()));
                assertTrue(response.isSuccess());
                assertEquals(2, fixture.bodies.size());
                JSONObject first = fixture.bodies.get(0);
                JSONObject second = fixture.bodies.get(1);
                assertTrue(first.has(speedKey));
                assertFalse(second.has(speedKey));
                first.remove(speedKey);
                assertTrue(first.similar(second), "Only the rejected Fast setting may change");
                assertTrue(second.toString().contains("AQID"));
                assertEquals(List.of("Bearer test", "Bearer test"), fixture.authorization);
                assertEquals(fixture.paths.get(0), fixture.paths.get(1));
            }
        }
    }

    @Test void authenticationRateLimitAndServerFailuresAreNotRetried() throws Exception {
        for (int status : new int[]{401, 429, 500, 503}) {
            try (Fixture fixture = new Fixture()) {
                fixture.statuses = new int[]{status};
                fixture.responses =
                        new String[] {"{\"error\":{\"message\":\"service_tier unavailable\"}}"};
                assertFalse(
                        fixture.client()
                                .complete(new OpenAiRequest("gpt-6.1-sol", "Hi", "medium"))
                                .isSuccess());
                assertEquals(1, fixture.bodies.size(), "Unexpected retry for HTTP " + status);
            }
        }
    }

    @Test void unrelatedValidationErrorsAreNotRetried() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.responses = new String[]{"{\"error\":{\"message\":\"Invalid image format\"}}"};
            assertFalse(
                    fixture.client()
                            .complete(new OpenAiRequest("gpt-6.1-sol", "Hi", "medium"))
                            .isSuccess());
            assertEquals(1, fixture.bodies.size());
        }
    }

    @Test void standardSpeedFailureStopsAfterOneRetry() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.responses = new String[]{"{\"error\":{\"message\":\"Unknown service_tier\"}}"};
            assertFalse(
                    fixture.client()
                            .complete(new OpenAiRequest("gpt-6.1-sol", "Hi", "medium"))
                            .isSuccess());
            assertEquals(2, fixture.bodies.size());
            assertFalse(fixture.bodies.get(1).has("service_tier"));
        }
    }

    @Test void aStreamWithOutputIsNeverReplayedAsAStandardSpeedRequest() throws Exception {
        try (Fixture fixture = new Fixture()) {
            fixture.statuses = new int[]{200};
            fixture.responses =
                    new String[] {
                        "data: {\"choices\":[{\"delta\":{\"content\":\"Partial\"}}]}\n\n"
                                + "data: {\"error\":{\"message\":\"service_tier unavailable\"}}\n\n"
                    };
            List<String> chunks = new ArrayList<>();
            fixture.client()
                    .complete(new OpenAiRequest("gpt-6.1-sol", "Hi", "medium"), chunks::add);
            assertEquals(List.of("Partial"), chunks);
            assertEquals(1, fixture.bodies.size());
        }
    }

    private static final class Fixture implements AutoCloseable {
        private final HttpServer server;
        private final List<JSONObject> bodies = new ArrayList<>();
        private final List<String> authorization = new ArrayList<>();
        private final List<String> paths = new ArrayList<>();
        private int[] statuses = {400};
        private String[] responses = {"{}"};

        private Fixture() throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext(
                    "/",
                    exchange -> {
                        int index = bodies.size();
                        bodies.add(
                                new JSONObject(
                                        new String(
                                                exchange.getRequestBody().readAllBytes(),
                                                StandardCharsets.UTF_8)));
                        authorization.add(exchange.getRequestHeaders().getFirst("Authorization"));
                        paths.add(exchange.getRequestURI().getPath());
                        byte[] bytes =
                                responses[Math.min(index, responses.length - 1)].getBytes(
                                        StandardCharsets.UTF_8);
                        exchange.sendResponseHeaders(
                                statuses[Math.min(index, statuses.length - 1)], bytes.length);
                        exchange.getResponseBody().write(bytes);
                        exchange.close();
                    });
            server.start();
        }

        private OpenaiClient client() {
            return new OpenaiClient("http://127.0.0.1:" + server.getAddress().getPort(), "test");
        }

        @Override public void close() { server.stop(0); }
    }

    @Test void rejectedFastParameterRetriesOnceAndStreamsOnlyTheSuccessfulReply() throws Exception {
        List<JSONObject> bodies = new ArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/v1/chat/completions",
                exchange -> {
                    JSONObject body =
                            new JSONObject(
                                    new String(
                                            exchange.getRequestBody().readAllBytes(),
                                            StandardCharsets.UTF_8));
                    bodies.add(body);
                    boolean fast = body.has("service_tier");
                    byte[] reply =
                            (fast
                                            ? "{\"error\":{\"message\":\"Unknown parameter:"
                                                  + " service_tier\"}}"
                                            : "data:"
                                                  + " {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\n"
                                                  + "data: [DONE]\n")
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(fast ? 400 : 200, reply.length);
                    exchange.getResponseBody().write(reply);
                    exchange.close();
                });
        server.start();
        try {
            OpenaiClient client =
                    new OpenaiClient("http://127.0.0.1:" + server.getAddress().getPort(), "test");
            List<String> chunks = new ArrayList<>();
            OpenAiResponse response =
                    client.complete(new OpenAiRequest("gpt-6.1-sol", "hi", "medium"), chunks::add);
            assertTrue(response.isSuccess());
            assertEquals(List.of("Hello"), chunks);
            assertEquals(2, bodies.size());
            assertEquals("priority", bodies.get(0).getString("service_tier"));
            assertFalse(bodies.get(1).has("service_tier"));
            assertEquals("medium", bodies.get(1).getString("reasoning_effort"));
        } finally { server.stop(0); }
    }
}
