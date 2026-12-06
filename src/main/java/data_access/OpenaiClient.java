package data_access;

import data_access.agent.ModelProtocol;
import data_access.agent.ModelProtocolResolver;
import data_access.agent.ModelProtocolRegistry;
import data_access.agent.ModelServiceErrors;
import use_case.agent.OpenAiGateway;
import use_case.agent.OpenAiRequest;
import use_case.agent.OpenAiResponse;
import use_case.agent.OpenAiStreamListener;
import use_case.agent.settings.ModelConfiguration;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

/** Model HTTP transport. Provider formats are supplied through a protocol resolver. */
public class OpenaiClient implements OpenAiGateway, ModelConfiguration {
    public static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";
    private volatile String baseUrl;
    private volatile String apiKey;
    private final HttpClient httpClient;
    private final ModelProtocolResolver protocols;

    public OpenaiClient(String baseUrl, String apiKey) {
        this(baseUrl, apiKey, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build());
    }

    public OpenaiClient(String baseUrl, String apiKey, HttpClient httpClient) {
        this(baseUrl, apiKey, httpClient, ModelProtocolRegistry.defaults());
    }

    public OpenaiClient(String baseUrl, String apiKey, HttpClient httpClient, ModelProtocolResolver protocols) {
        this.baseUrl = trimTrailingSlash(baseUrl);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.httpClient = Objects.requireNonNull(httpClient);
        this.protocols = Objects.requireNonNull(protocols);
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public void setBaseUrl(String baseUrl) {
        String value = trimTrailingSlash(baseUrl);
        this.baseUrl = value.isEmpty() ? DEFAULT_BASE_URL : value;
    }

    public static OpenaiClient fromEnvironment() {
        Map<String, String> file = DotEnv.read(Path.of(".env"));
        String apiKey = setting(file, "OPENAI_ADAPTER_KEY", "OPENAI_API_KEY");
        String baseUrl = setting(file, "OPENAI_BASE_URL", "SOL_MODEL_URL",
                "OPUS_MODEL_URL", "GEMINI_MODEL_URL");
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = DEFAULT_BASE_URL;
        }
        return new OpenaiClient(baseUrl, apiKey);
    }

    @Override
    public boolean supportsImages(String model) {
        return protocols.resolve(model.trim()).supportsImages();
    }

    @Override
    public OpenAiResponse complete(OpenAiRequest request) {
        return complete(request, null);
    }

    @Override
    public OpenAiResponse complete(OpenAiRequest request, OpenAiStreamListener listener) {
        if (request.getModel() == null || request.getModel().isBlank()) {
            return OpenAiResponse.failure("Choose a model.");
        }
        String key = apiKey;
        if (key.isBlank()) {
            return OpenAiResponse.failure("OPENAI_ADAPTER_KEY is not set.");
        }
        String model = request.getModel().trim();
        boolean stream = listener != null;
        ModelProtocol protocol;
        HttpRequest httpRequest;
        String encodedBody;
        try {
            protocol = protocols.resolve(model);
            encodedBody = protocol.encode(request, stream);
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(protocol.url(baseUrl, model, stream)))
                    .timeout(Duration.ofSeconds(300))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(encodedBody));
            if (stream) {
                builder.header("Accept", "text/event-stream");
            }
            httpRequest = builder.build();
        } catch (IllegalArgumentException exception) {
            return OpenAiResponse.failure("The model connection settings or request are invalid.");
        }
        try {
            // Retry once only when the endpoint rejects the optional fast parameter.
            // A successful or partly streamed response is never replayed.
            for (int attempt = 0; attempt < 2; attempt++) {
                HttpResponse<InputStream> response = httpClient.send(httpRequest,
                        HttpResponse.BodyHandlers.ofInputStream());
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                    if (response.statusCode() >= 200 && response.statusCode() < 300) {
                        return stream ? protocol.decodeStream(reader, listener) : protocol.decode(readAll(reader, 0));
                    }
                    String error = readAll(reader, 200_000);
                    String fallback = attempt == 0
                            ? data_access.agent.FastMode.fallbackBody(encodedBody, response.statusCode(), error) : null;
                    if (fallback == null) {
                        return OpenAiResponse.failure(ModelServiceErrors.message(error, response.statusCode()));
                    }
                    HttpRequest.Builder retry = HttpRequest.newBuilder(httpRequest.uri())
                            .timeout(Duration.ofSeconds(300))
                            .POST(HttpRequest.BodyPublishers.ofString(fallback));
                    httpRequest
                            .headers()
                            .map()
                            .forEach(
                                    (name, values) ->
                                            values.forEach(value -> retry.header(name, value)));
                    httpRequest = retry.build();
                }
            }
            return OpenAiResponse.failure("The model service rejected the request.");
        } catch (IOException exception) {
            return OpenAiResponse.failure("Could not reach the model service.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return OpenAiResponse.failure("The model request was interrupted.");
        }
    }

    private static String readAll(BufferedReader reader, int limit) throws IOException {
        StringBuilder builder = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(line);
            if (limit > 0 && builder.length() > limit) {
                break;
            }
        }
        return builder.toString();
    }

    private static String trimTrailingSlash(String value) {
        String trimmed = value == null ? "" : value.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String setting(Map<String, String> file, String... keys) {
        for (String key : keys) {
            String fromEnv = System.getenv(key);
            if (fromEnv != null && !fromEnv.isBlank()) {
                return fromEnv.trim();
            }
            String fromFile = file.get(key);
            if (fromFile != null && !fromFile.isBlank()) {
                return fromFile.trim();
            }
        }
        return null;
    }

}
