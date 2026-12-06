package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class SqliteDataAccessTest {
    @TempDir
    Path directory;

    @Test
    void createsDatabaseAndPersistsMemoriesAfterReopening() {
        Path database = directory.resolve("nested/app.db");
        SqliteDataAccess first = new SqliteDataAccess(database);
        assertTrue(Files.isRegularFile(database));
        assertTrue(first.findRelevant("exam").isEmpty());
        first.save(new Memory("one", "\u660e\u5929\u8003\u8bd5 'CSC207'\n9 AM", "user"));

        Memory loaded = new SqliteDataAccess(database).findById("one");
        assertNotNull(loaded);
        assertEquals("\u660e\u5929\u8003\u8bd5 'CSC207'\n9 AM", loaded.getContent());
        assertEquals("user", loaded.getSource());
        assertNull(first.findById("missing"));
    }

    @Test
    void savingAnExistingIdUpdatesOneRow() {
        SqliteDataAccess access = new SqliteDataAccess(directory.resolve("app.db"));
        access.save(new Memory("one", "old text", "user"));
        access.save(new Memory("one", "new text", "assistant"));

        List<Memory> memories = access.findRelevant("text");
        assertEquals(1, memories.size());
        assertEquals("new text", memories.get(0).getContent());
        assertEquals("assistant", memories.get(0).getSource());
        assertTrue(access.findRelevant("old text").isEmpty());
    }

    @Test
    void searchesExactIdsAndLiteralSubstringsWithoutSqlInjection() {
        SqliteDataAccess access = new SqliteDataAccess(directory.resolve("app.db"));
        access.save(new Memory("exam-id", "CSC207 exam at 9", "event"));
        access.save(new Memory("special", "100% complete_a!", "note"));

        assertEquals("exam-id", access.findRelevant("exam-id").get(0).getId());
        assertEquals("exam-id", access.findRelevant("exam at").get(0).getId());
        for (String query : List.of("%", "_", "!", "100% complete_a!")) {
            List<Memory> matches = access.findRelevant(query);
            assertEquals(1, matches.size());
            assertEquals("special", matches.get(0).getId());
        }
        assertTrue(access.findRelevant("' OR 1=1 --").isEmpty());
        assertNull(access.findById("' OR 1=1 --"));
    }

    @Test
    void invalidDatabasePathReportsInitializationFailure() throws Exception {
        Path file = directory.resolve("file");
        Files.writeString(file, "not a directory");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new SqliteDataAccess(file.resolve("app.db")));
        assertEquals("Could not initialize the SQLite database.", failure.getMessage());
        assertNotNull(failure.getCause());
    }

    @Test
    void failedWritePreservesExistingRowsAndReportsTheCause() {
        SqliteDataAccess access = new SqliteDataAccess(directory.resolve("app.db"));
        access.save(new Memory("one", "original", "user"));
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> access.save(new Memory("one", null, "assistant")));
        assertNotNull(failure.getCause());
        assertEquals("original", access.findById("one").getContent());
    }
}
