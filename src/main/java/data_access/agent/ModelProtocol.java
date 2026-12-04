package data_access.agent;

import java.io.BufferedReader;
import java.io.IOException;
import use_case.agent.OpenAiRequest;
import use_case.agent.OpenAiResponse;
import use_case.agent.OpenAiStreamListener;

/** Wire format for one model API. Decoders return failures for malformed service responses.
 * Readers belong to the transport; implementations must not close them or retain request state.
 */
public interface ModelProtocol {
    /** Image capability for models registered with this protocol instance. */
    default boolean supportsImages() {
        return true;
    }

    String url(String baseUrl, String model, boolean stream);

    String encode(OpenAiRequest request, boolean stream);

    OpenAiResponse decode(String body);

    OpenAiResponse decodeStream(BufferedReader reader, OpenAiStreamListener listener) throws IOException;
}
