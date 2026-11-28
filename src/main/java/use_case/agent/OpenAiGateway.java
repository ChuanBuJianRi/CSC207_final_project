package use_case.agent;

public interface OpenAiGateway {
    OpenAiResponse complete(OpenAiRequest request);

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
