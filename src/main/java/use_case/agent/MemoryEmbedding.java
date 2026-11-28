package use_case.agent;

/** Produces compatible query and passage vectors in the same embedding space. */
public interface MemoryEmbedding extends AutoCloseable {
    int dimensions();

    String modelId();

    float[] embedQuery(String text);

    float[] embedPassage(String text);

    @Override
    default void close() {
    }
}
