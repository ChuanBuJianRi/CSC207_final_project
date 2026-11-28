package data_access;

import entity.Memory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real CPU model + native extension. Run after setup with -DlocalSearchTests=true. */
@EnabledIfSystemProperty(named = "localSearchTests", matches = "true")
class LocalSearchIntegrationTest {
    @TempDir
    Path directory;

    @Test
    void retrievesChineseAndEnglishMemoriesAcrossLanguagesAndReopens() {
        Path assets = Path.of(System.getProperty("localSearchDir", "database/local-search"));
        Path database = directory.resolve("bilingual.db");
        // Exercise migration of previously stored text-only memories.
        new SqliteDataAccess(database).save(new Memory("exam",
                "The CSC207 final exam is on December 10 at 9 AM in Bahen Centre.", "note"));
        try (LocalE5Embedding model = new LocalE5Embedding(assets);
             SqliteVectorDataAccess store = new SqliteVectorDataAccess(
                     database, SqliteVectorDataAccess.extensionIn(assets), model, 3)) {
            store.save(new Memory("dinner", "周五晚上七点和朋友去吃火锅。", "note"));
            store.save(new Memory("shopping", "Buy milk, bread and apples at the supermarket.", "note"));
            store.save(new Memory("weather", "今天多云，下午可能会下雨。", "note"));

            assertEquals("exam", store.findRelevant("CSC207期末考试什么时候，在哪里？").get(0).getId());
            assertEquals("dinner", store.findRelevant("When am I having hot pot with my friends?").get(0).getId());
            // Food queries can rank dinner above groceries across languages; preserve recall in top-K.
            assertTrue(store.findRelevant("我去超市应该买什么？").stream()
                    .anyMatch(memory -> memory.getId().equals("shopping")));
            assertTrue(store.findRelevant("我需要买哪些食品？").stream()
                    .anyMatch(memory -> memory.getId().equals("shopping")));
            assertEquals("weather", store.findRelevant("Will it rain this afternoon?").get(0).getId());

            float[] vector = model.embedQuery("中文 English");
            assertEquals(384, vector.length);
            double norm = 0;
            for (float value : vector) {
                assertTrue(Float.isFinite(value));
                norm += value * value;
            }
            assertEquals(1.0, norm, 0.0001);
            // A long input must be truncated safely to the model's token limit.
            assertEquals(384, model.embedPassage("中文 English ".repeat(600)).length);
        }
        try (SqliteVectorDataAccess reopened = new SqliteVectorDataAccess(database,
                SqliteVectorDataAccess.extensionIn(assets), new LocalE5Embedding(assets), 1)) {
            List<Memory> matches = reopened.findRelevant("Where is my final exam?");
            assertEquals(1, matches.size());
            assertEquals("exam", matches.get(0).getId());
        }
    }
}
