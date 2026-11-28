package use_case.agent;

/**
 * Receives incremental text from a model response.
 */
@FunctionalInterface
public interface OpenAiStreamListener {
    void onChunk(String chunk);
}
