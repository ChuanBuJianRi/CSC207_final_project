package data_access;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LocalE5EmbeddingTest {
    @Test
    void meanPoolingIgnoresPaddingAndNormalizes() {
        float[][] tokens = {{3, 0}, {0, 4}, {100, 100}};
        assertArrayEquals(new float[]{0.6f, 0.8f},
                LocalE5Embedding.meanPoolAndNormalize(tokens, new long[]{1, 1, 0}), 0.00001f);
    }

    @Test
    void rejectsEmptyOrInvalidEmbeddings() {
        assertThrows(IllegalArgumentException.class,
                () -> LocalE5Embedding.meanPoolAndNormalize(new float[][]{{1}}, new long[]{0}));
        assertThrows(IllegalStateException.class,
                () -> LocalE5Embedding.meanPoolAndNormalize(new float[][]{{Float.NaN}}, new long[]{1}));
        assertThrows(IllegalStateException.class,
                () -> LocalE5Embedding.meanPoolAndNormalize(new float[][]{{0}}, new long[]{1}));
    }
}
