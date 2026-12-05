package data_access;

import entity.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteEventDAOTest {
    @TempDir Path directory;

    private SqliteDatabase database() {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("calendar.db"));
        database.initializeSchema();
        return database;
    }

    @Test
    void reopensInChronologicalOrderAndDeletesOnlySelectedEvent() {
        SqliteEventDAO store = new SqliteEventDAO(database());
        store.save(new Event("late", "Same name", "2026-12-31T23:59"));
        store.save(new Event("early", "Same name", "2026-01-01T00:00"));
        store.save(new Event("quote", "O'Brien's exam", "2026-12-01T10:00"));
        SqliteEventDAO reopened = new SqliteEventDAO(database());
        List<Event> events = reopened.findAll();
        assertEquals(List.of("early", "quote", "late"),
                events.stream().map(Event::getId).collect(java.util.stream.Collectors.toList()));
        assertEquals("O'Brien's exam", events.get(1).getTitle());
        assertThrows(UnsupportedOperationException.class, events::clear);
        assertFalse(reopened.delete("' OR 1=1 --"));
        assertTrue(reopened.delete("early"));
        assertFalse(reopened.delete("early"));
        assertEquals(2, new SqliteEventDAO(database()).findAll().size());
    }

    @Test
    void duplicateIdsDoNotOverwriteExistingRecords() {
        SqliteEventDAO store = new SqliteEventDAO(database());
        store.save(new Event("id", "Original", "2026-12-01T09:00"));
        assertThrows(IllegalStateException.class,
                () -> store.save(new Event("id", "Replacement", "2026-12-02T09:00")));
        assertEquals("Original", store.findAll().get(0).getTitle());
    }

    @Test
    void upgradesVersionFourWithoutChangingNotesTasksOrRerunningDeadlineMigration() throws Exception {
        SqliteDatabase database = database();
        try (Connection connection = database.connect(); Statement sql = connection.createStatement()) {
            sql.execute("DROP TABLE calendar_event");
            sql.execute("PRAGMA user_version = 4");
            sql.execute("INSERT INTO note VALUES ('note', 'Saved note', 'Body',"
                    + " '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')");
            sql.execute("ALTER TABLE task ADD COLUMN deadline TEXT");
            sql.execute("INSERT INTO task (id, title, completed, deadline)"
                    + " VALUES ('task', 'Saved task', 0, 'old value')");
            sql.execute("INSERT INTO workspace_preference VALUES ('LAST_PAGE', 'Notes')");
        }
        database.initializeSchema();
        database.initializeSchema();
        SqliteEventDAO store = new SqliteEventDAO(database);
        store.save(new Event("event", "New event", "2026-12-01T09:00"));
        assertEquals(1, store.findAll().size());
        assertEquals("Saved note", new SqliteNoteDAO(database).findById("note").orElseThrow().getTitle());
        assertEquals("Saved task", new SqliteTaskDAO(database).findAll().get(0).getTitle());
        assertNull(new SqliteTaskDAO(database).findAll().get(0).getDueAt());
        assertEquals("Notes", new SqlitePreferenceDAO(database).get("LAST_PAGE"));
        try (Connection connection = database.connect(); Statement sql = connection.createStatement();
             ResultSet rows = sql.executeQuery("PRAGMA user_version")) {
            assertTrue(rows.next());
            assertEquals(SqliteDatabase.SCHEMA_VERSION, rows.getInt(1));
        }
    }

    @Test
    void databaseFailuresAreExposedThroughTheStorageContract() throws Exception {
        SqliteDatabase database = database();
        SqliteEventDAO store = new SqliteEventDAO(database);
        try (Connection connection = database.connect(); Statement sql = connection.createStatement()) {
            sql.execute("DROP TABLE calendar_event");
        }
        assertThrows(IllegalStateException.class, store::findAll);
        assertThrows(IllegalStateException.class, () -> store.delete("id"));
        assertThrows(IllegalStateException.class,
                () -> store.save(new Event("id", "Study", "2026-12-01T09:00")));
    }
}
