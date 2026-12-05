package use_case.agent;

public interface OpenAiGateway {
    OpenAiResponse complete(OpenAiRequest request);

    /**
     * Whether this model accepts image attachments. The default preserves image support
     * for existing gateways; gateways serving text-only models must override it.
     */
    default boolean supportsImages(String model) {
        return true;
    }

    /**
     * Streaming variant. Implementations that do not support streaming fall
     * back to a single chunk containing the full response.
     */
    default OpenAiResponse complete(OpenAiRequest request, OpenAiStreamListener listener) {
        OpenAiResponse response = complete(request);
        if (listener != null && response != null
                && response.isSuccess() && !response.getContent().isEmpty()) {
            listener.onChunk(response.getContent());
        }
        return response;
    }
}
