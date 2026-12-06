package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Task;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

class CalendarTodoMigrationTest {
    @TempDir Path directory;

    @Test void failedImportRollsBackEarlierRowsAndSchemaVersionThenCanBeRetried() throws Exception {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("rollback.db"));
        database.initializeSchema();
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO task (id,title,completed) VALUES ('keep','Keep',1)");
            statement.execute(
                    "INSERT INTO calendar_event VALUES ('first','First','2026-12-04T09:17')");
            statement.execute(
                    "INSERT INTO calendar_event VALUES ('second','Second','2026-12-04T10:42')");
            statement.execute(
                    "CREATE TRIGGER reject_second BEFORE INSERT ON task WHEN NEW.id = 'second' "
                            + "BEGIN SELECT RAISE(ABORT, 'Simulated write failure'); END");
            statement.execute("PRAGMA user_version = 5");
        }
        assertThrows(IllegalStateException.class, database::initializeSchema);
        assertEquals(List.of("keep"), new SqliteTaskDAO(database).findAll().stream()
                .map(Task::getId).collect(java.util.stream.Collectors.toList()));
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            try (java.sql.ResultSet version = statement.executeQuery("PRAGMA user_version")) {
                assertTrue(version.next());
                assertEquals(5, version.getInt(1));
            }
            statement.execute("DROP TRIGGER reject_second");
        }
        database.initializeSchema();
        database.initializeSchema();
        assertEquals(3, new SqliteTaskDAO(database).findAll().size());
    }

    @Test void repeatedIdCollisionsPreserveEveryExistingTaskAndLegacyRecord() throws Exception {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("collisions.db"));
        database.initializeSchema();
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO task (id,title,completed) VALUES ('x','Original',0),"
                    + "('calendar:x','First prefix',1),('calendar:calendar:x','Second prefix',0)");
            statement.execute(
                    "INSERT INTO calendar_event VALUES ('x','Imported','2026-12-04T23:59')");
            statement.execute("PRAGMA user_version = 5");
        }
        database.initializeSchema();
        List<Task> tasks = new SqliteTaskDAO(database).findAll();
        assertEquals(4, tasks.size());
        Task imported =
                tasks.stream()
                        .filter(task -> task.getTitle().equals("Imported"))
                        .findFirst()
                        .orElseThrow();
        assertEquals("calendar:calendar:calendar:x", imported.getId());
        assertEquals(LocalDateTime.of(2026, 12, 4, 23, 0),
                imported.getDueAt().atZone(ZoneId.systemDefault()).toLocalDateTime());
        assertFalse(imported.isCompleted());
    }

    @Test void importsLegacyEventsOnceAtWholeHoursWithoutOverwritingExistingTasks() throws Exception {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("migration.db"));
        database.initializeSchema();
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            statement.execute(
                    "INSERT INTO task (id,title,completed) VALUES ('same-id','Existing task',1)");
            statement.execute(
                    "INSERT INTO calendar_event VALUES ('same-id','Legacy"
                        + " meeting','2026-12-04T14:37')");
            statement.execute(
                    "INSERT INTO calendar_event VALUES ('other','Legacy exam','2026-12-05T09:59')");
            statement.execute("PRAGMA user_version = 5");
        }
        database.initializeSchema();
        database.initializeSchema();
        SqliteTaskDAO store = new SqliteTaskDAO(database);
        List<Task> tasks = store.findAll();
        assertEquals(3, tasks.size());
        Task existing =
                tasks.stream()
                        .filter(task -> task.getId().equals("same-id"))
                        .findFirst()
                        .orElseThrow();
        assertEquals("Existing task", existing.getTitle());
        assertTrue(existing.isCompleted());
        Task migrated =
                tasks.stream()
                        .filter(task -> task.getTitle().equals("Legacy meeting"))
                        .findFirst()
                        .orElseThrow();
        assertNotEquals(existing.getId(), migrated.getId());
        assertEquals(
                LocalDateTime.of(2026, 12, 4, 14, 0),
                migrated.getDueAt().atZone(ZoneId.systemDefault()).toLocalDateTime());
        assertTrue(store.delete(migrated.getId()));
        database.initializeSchema();
        assertEquals(
                2, store.findAll().size(), "Deleted migrated to dos must not reappear on startup");
        try (Connection connection = database.connect();
                Statement statement = connection.createStatement();
                java.sql.ResultSet rows =
                        statement.executeQuery("SELECT COUNT(*) FROM calendar_event")) {
            assertTrue(rows.next());
            assertEquals(2, rows.getInt(1), "The original legacy records remain archived");
        }
    }
}
