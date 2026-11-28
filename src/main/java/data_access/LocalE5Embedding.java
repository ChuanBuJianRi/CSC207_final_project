package data_access;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import use_case.agent.MemoryEmbedding;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Local multilingual E5 inference. No network requests or remote model APIs. */
public final class LocalE5Embedding implements MemoryEmbedding {
    private final Path directory;
    private HuggingFaceTokenizer tokenizer;
    private OrtSession session;
    private boolean closed;

    public LocalE5Embedding(Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
    }

    @Override
    public int dimensions() {
        return 384;
    }

    @Override
    public String modelId() {
        return "intfloat/multilingual-e5-small@614241f622f53c4eeff9890bdc4f31cfecc418b3"
                + "/qint8/mean-pooling/l2/query-passage/512";
    }

    @Override
    public float[] embedQuery(String text) {
        return embed("query: " + text);
    }

    @Override
    public float[] embedPassage(String text) {
        return embed("passage: " + text);
    }

    private synchronized float[] embed(String text) {
        initialize();
        Encoding encoded = tokenizer.encode(text);
        long[] mask = encoded.getAttentionMask();
        OrtEnvironment environment = OrtEnvironment.getEnvironment();
        Map<String, OnnxTensor> inputs = new HashMap<>();
        try {
            inputs.put("input_ids", OnnxTensor.createTensor(environment, new long[][]{encoded.getIds()}));
            inputs.put("attention_mask", OnnxTensor.createTensor(environment, new long[][]{mask}));
            if (session.getInputNames().contains("token_type_ids")) {
                inputs.put("token_type_ids", OnnxTensor.createTensor(environment,
                        new long[][]{encoded.getTypeIds()}));
            }
            try (OrtSession.Result result = session.run(inputs)) {
                float[][][] hidden = (float[][][]) result.get("last_hidden_state")
                        .orElseThrow(() -> new IllegalStateException("Embedding model output is incompatible."))
                        .getValue();
                return meanPoolAndNormalize(hidden[0], mask);
            }
        } catch (OrtException exception) {
            throw new IllegalStateException("Could not compute the local embedding.", exception);
        } finally {
            inputs.values().forEach(OnnxTensor::close);
        }
    }

    private void initialize() {
        if (closed) {
            throw new IllegalStateException("The embedding model is closed.");
        }
        if (session != null) {
            return;
        }
        if (!Files.isRegularFile(directory.resolve("model.onnx"))
                || !Files.isRegularFile(directory.resolve("tokenizer.json"))) {
            throw new IllegalStateException("Local search model files are missing. "
                    + "Run python3 database/setup_local_search.py first (see database/README.md).");
        }
        // Keep DJL's extracted native tokenizer library alongside the local assets.
        if (System.getProperty("DJL_CACHE_DIR") == null && System.getenv("DJL_CACHE_DIR") == null) {
            System.setProperty("DJL_CACHE_DIR", directory.resolve("cache").toString());
        }
        HuggingFaceTokenizer loadedTokenizer = null;
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(Math.min(4, Runtime.getRuntime().availableProcessors()));
            options.setInterOpNumThreads(1);
            loadedTokenizer = HuggingFaceTokenizer.builder()
                    .optTokenizerPath(directory.resolve("tokenizer.json"))
                    .optTruncation(true).optMaxLength(512).optPadding(false).build();
            session = OrtEnvironment.getEnvironment().createSession(
                    directory.resolve("model.onnx").toString(), options);
            tokenizer = loadedTokenizer;
        } catch (IOException | OrtException | RuntimeException | LinkageError exception) {
            if (loadedTokenizer != null) {
                loadedTokenizer.close();
            }
            throw new IllegalStateException("Could not load the local embedding model.", exception);
        }
    }

    static float[] meanPoolAndNormalize(float[][] tokens, long[] mask) {
        if (tokens.length == 0 || tokens.length != mask.length) {
            throw new IllegalArgumentException("Token output and attention mask must have equal nonzero length.");
        }
        float[] vector = new float[tokens[0].length];
        int count = 0;
        for (int token = 0; token < tokens.length; token++) {
            if (mask[token] != 0) {
                count++;
                for (int dimension = 0; dimension < vector.length; dimension++) {
                    vector[dimension] += tokens[token][dimension];
                }
            }
        }
        if (count == 0) {
            throw new IllegalArgumentException("The attention mask has no active tokens.");
        }
        double norm = 0;
        for (int index = 0; index < vector.length; index++) {
            vector[index] /= count;
            norm += (double) vector[index] * vector[index];
        }
        if (!Double.isFinite(norm) || norm == 0) {
            throw new IllegalStateException("The embedding model returned an invalid vector.");
        }
        double scale = Math.sqrt(norm);
        for (int index = 0; index < vector.length; index++) {
            vector[index] /= scale;
        }
        return vector;
    }

    @Override
    public synchronized void close() {
        closed = true;
        if (tokenizer != null) {
            tokenizer.close();
            tokenizer = null;
        }
        if (session != null) {
            try {
                session.close();
            } catch (OrtException exception) {
                throw new IllegalStateException("Could not close the embedding model.", exception);
            } finally {
                session = null;
            }
        }
    }
}
