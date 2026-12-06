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
    // Unicode escapes keep the exact bilingual fixtures in ASCII source.
    private static final String DINNER_PLAN =
            "\u5468\u4e94\u665a\u4e0a\u4e03\u70b9\u548c"
                    + "\u670b\u53cb\u53bb\u5403\u706b\u9505\u3002";
    private static final String RAIN_FORECAST =
            "\u4eca\u5929\u591a\u4e91\uff0c\u4e0b"
                    + "\u5348\u53ef\u80fd\u4f1a\u4e0b\u96e8\u3002";
    private static final String FINAL_EXAM_QUERY =
            "CSC207\u671f\u672b\u8003"
                    + "\u8bd5\u4ec0\u4e48\u65f6\u5019\uff0c\u5728\u54ea\u91cc\uff1f";
    private static final String GROCERY_QUERY = "\u6211\u53bb\u8d85\u5e02\u5e94\u8be5\u4e70\u4ec0\u4e48\uff1f";
    private static final String FOOD_QUERY = "\u6211\u9700\u8981\u4e70\u54ea\u4e9b\u98df\u54c1\uff1f";
    private static final String MIXED_LANGUAGE_TEXT = "\u4e2d\u6587 English";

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
            store.save(new Memory("dinner", DINNER_PLAN, "note"));
            store.save(new Memory("shopping", "Buy milk, bread and apples at the supermarket.", "note"));
            store.save(new Memory("weather", RAIN_FORECAST, "note"));

            assertEquals("exam", store.findRelevant(FINAL_EXAM_QUERY).get(0).getId());
            assertEquals("dinner", store.findRelevant("When am I having hot pot with my friends?").get(0).getId());
            // Food queries can rank dinner above groceries across languages; preserve recall in top-K.
            assertTrue(store.findRelevant(GROCERY_QUERY).stream()
                    .anyMatch(memory -> memory.getId().equals("shopping")));
            assertTrue(store.findRelevant(FOOD_QUERY).stream()
                    .anyMatch(memory -> memory.getId().equals("shopping")));
            assertEquals("weather", store.findRelevant("Will it rain this afternoon?").get(0).getId());

            float[] vector = model.embedQuery(MIXED_LANGUAGE_TEXT);
            assertEquals(384, vector.length);
            double norm = 0;
            for (float value : vector) {
                assertTrue(Float.isFinite(value));
                norm += value * value;
            }
            assertEquals(1.0, norm, 0.0001);
            // A long input must be truncated safely to the model's token limit.
            assertEquals(384, model.embedPassage((MIXED_LANGUAGE_TEXT + " ").repeat(600)).length);
        }
        try (SqliteVectorDataAccess reopened = new SqliteVectorDataAccess(database,
                SqliteVectorDataAccess.extensionIn(assets), new LocalE5Embedding(assets), 1)) {
            List<Memory> matches = reopened.findRelevant("Where is my final exam?");
            assertEquals(1, matches.size());
            assertEquals("exam", matches.get(0).getId());
        }
    }
}
