package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Memory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import use_case.agent.MemoryEmbedding;

import java.nio.file.Path;
import java.util.List;

/** Uses real sqlite-vec with deterministic vectors to test database behavior. */
@EnabledIfSystemProperty(named = "localSearchTests", matches = "true")
class SqliteVectorDataAccessTest {
    @TempDir
    Path directory;
    private Path database;
    private Path extension;

    @BeforeEach
    void paths() {
        database = directory.resolve("memories.db");
        extension = SqliteVectorDataAccess.extensionIn(
                Path.of(System.getProperty("localSearchDir", "database/local-search")));
    }

    @Test
    void upsertReplacesBothTextAndVectorAndHonorsTopK() {
        try (SqliteVectorDataAccess store = store(new TestEmbedding(), 1)) {
            store.save(new Memory("one", "east", "note"));
            store.save(new Memory("two", "west", "note"));
            assertEquals("one", store.findRelevant("east").get(0).getId());
            store.save(new Memory("one", "west", "assistant"));
            store.save(new Memory("three", "east", "user"));
            List<Memory> result = store.findRelevant("east");
            assertEquals(1, result.size());
            assertEquals("three", result.get(0).getId());
            assertEquals("west", new SqliteDataAccess(database).findById("one").getContent());
            assertEquals("assistant", new SqliteDataAccess(database).findById("one").getSource());
        }
    }

    @Test
    void backfillsOldRowsWithoutReplacingTextAndCanReopen() {
        new SqliteDataAccess(database).save(new Memory("old", "east", "note"));
        TestEmbedding first = new TestEmbedding();
        try (SqliteVectorDataAccess store = store(first, 5)) {
            assertEquals("old", store.findRelevant("east").get(0).getId());
            assertEquals(1, first.passages);
            assertEquals(1, first.queries);
        }
        TestEmbedding second = new TestEmbedding();
        try (SqliteVectorDataAccess store = store(second, 5)) {
            assertEquals("old", store.findRelevant("east").get(0).getId());
            assertEquals(0, second.passages);
        }
    }

    @Test
    void invalidEmbeddingDoesNotOverwriteExistingMemory() {
        TestEmbedding model = new TestEmbedding();
        try (SqliteVectorDataAccess store = store(model, 5)) {
            store.save(new Memory("one", "east", "note"));
            for (float[] invalid : List.of(new float[]{1}, new float[]{Float.NaN, 0}, new float[]{0, 0})) {
                model.override = invalid;
                assertThrows(IllegalArgumentException.class,
                        () -> store.save(new Memory("one", "west", "assistant")));
                assertEquals("east", new SqliteDataAccess(database).findById("one").getContent());
            }
        }
    }

    @Test
    void failedSqlWriteKeepsTextAndVectorConsistent() {
        try (SqliteVectorDataAccess store = store(new TestEmbedding(), 5)) {
            store.save(new Memory("one", "east", "note"));
            assertThrows(
                    IllegalStateException.class,
                    () -> store.save(new Memory("one", null, "assistant")));
            assertEquals("east", store.findRelevant("east").get(0).getContent());
        }
    }

    @Test
    void refusesMixingModelsInAnExistingIndex() {
        try (SqliteVectorDataAccess store = store(new TestEmbedding(), 5)) {
            store.save(new Memory("one", "east", "note"));
        }
        TestEmbedding incompatible = new TestEmbedding();
        incompatible.id = "another-model";
        try (SqliteVectorDataAccess store = store(incompatible, 5)) {
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> store.findRelevant("east"));
            assertTrue(failure.getMessage().contains("another model"));
        }
        assertEquals("east", new SqliteDataAccess(database).findById("one").getContent());
    }

    @Test
    void handlesBlankQueriesAndQuotedIdsAndClosesModelOnce() {
        TestEmbedding model = new TestEmbedding();
        SqliteVectorDataAccess store = store(model, 5);
        store.save(new Memory("id'; DROP TABLE memory;--", "east", "user"));
        assertTrue(store.findRelevant(" ").isEmpty());
        assertEquals(0, model.queries);
        assertEquals("id'; DROP TABLE memory;--", store.findRelevant("east").get(0).getId());
        store.close();
        store.close();
        assertEquals(1, model.closes);
        assertThrows(IllegalStateException.class, () -> store.findRelevant("east"));
    }

    private SqliteVectorDataAccess store(TestEmbedding embedding, int topK) {
        return new SqliteVectorDataAccess(database, extension, embedding, topK);
    }

    private static class TestEmbedding implements MemoryEmbedding {
        private int queries;
        private int passages;
        private int closes;
        private String id = "test-model";
        private float[] override;

        public int dimensions() { return 2; }
        public String modelId() { return id; }

        public float[] embedQuery(String text) {
            queries++;
            return vector(text);
        }

        public float[] embedPassage(String text) {
            passages++;
            return vector(text);
        }

        private float[] vector(String text) {
            return override != null ? override : "east".equals(text) ? new float[]{1, 0} : new float[]{0, 1};
        }
        public void close() { closes++; }
    }
}
