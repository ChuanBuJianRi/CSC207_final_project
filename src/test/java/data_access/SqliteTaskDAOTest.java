package data_access;

import entity.Memory;
import entity.Note;
import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

class SqliteTaskDAOTest {
    @TempDir
    Path tempDir;

    @Test
    void reloadsSameTitleTasksInCreationOrderWithOnlyTheSelectedTaskCompleted() {
        Path file = tempDir.resolve("notes.db");
        SqliteDatabase database = new SqliteDatabase(file);
        database.initializeSchema();
        SqliteTaskDAO tasks = new SqliteTaskDAO(database);

        tasks.save(new Task("z", "Review CSC207", false));
        tasks.save(new Task("a", "Review CSC207", false));
        assertTrue(tasks.markCompleted("a").orElseThrow().isCompleted());
        assertTrue(tasks.markCompleted("a").orElseThrow().isCompleted());

        SqliteDatabase reopened = new SqliteDatabase(file);
        reopened.initializeSchema();
        List<Task> loaded = new SqliteTaskDAO(reopened).findAll();

        assertEquals(2, loaded.size());
        assertEquals("z", loaded.get(0).getId());
        assertEquals("Review CSC207", loaded.get(0).getTitle());
        assertFalse(loaded.get(0).isCompleted());
        assertEquals("a", loaded.get(1).getId());
        assertEquals("Review CSC207", loaded.get(1).getTitle());
        assertTrue(loaded.get(1).isCompleted());
    }

    @Test
    void returnsEmptyForNoTasksAndUnknownIds() {
        SqliteDatabase database = new SqliteDatabase(tempDir.resolve("notes.db"));
        database.initializeSchema();
        SqliteTaskDAO tasks = new SqliteTaskDAO(database);

        assertTrue(tasks.findAll().isEmpty());
        assertTrue(tasks.markCompleted("missing").isEmpty());
        assertTrue(tasks.findAll().isEmpty());
    }

    @Test
    void rejectsDuplicateIdsWithoutChangingTheStoredTask() {
        SqliteDatabase database = new SqliteDatabase(tempDir.resolve("notes.db"));
        database.initializeSchema();
        SqliteTaskDAO tasks = new SqliteTaskDAO(database);
        tasks.save(new Task("1", "Original title", false));

        assertThrows(
                IllegalStateException.class, () -> tasks.save(new Task("1", "Replacement", true)));

        List<Task> loaded = tasks.findAll();
        assertEquals(1, loaded.size());
        assertEquals("Original title", loaded.get(0).getTitle());
        assertFalse(loaded.get(0).isCompleted());
    }

    @Test
    void upgradesBothVersionThreeLayoutsAndKeepsARemovedDeadlineCleared() throws Exception {
        SqliteDatabase database = new SqliteDatabase(tempDir.resolve("planning.db"));
        try (Connection connection = database.connect(); Statement sql = connection.createStatement()) {
            sql.execute(
                    "CREATE TABLE task (creation_order INTEGER PRIMARY KEY, id TEXT NOT NULL"
                        + " UNIQUE, title TEXT NOT NULL, completed INTEGER NOT NULL, due_at TEXT,"
                        + " deadline TEXT)");
            sql.execute(
                    "INSERT INTO task (id, title, completed, deadline) VALUES ('planning',"
                        + " 'Existing plan', 0, '2026-12-04')");
            sql.execute(
                    "INSERT INTO task (id, title, completed, due_at, deadline) VALUES ('main',"
                        + " 'Existing deadline', 1, '2026-12-05T16:00:00Z', '2026-12-04')");
            sql.execute("PRAGMA user_version = 3");
        }
        database.initializeSchema();
        SqliteTaskDAO tasks = new SqliteTaskDAO(database);
        Instant migrated = TaskDate.parse("2026-12-04").toDeadline(ZoneId.systemDefault());
        assertEquals(migrated, tasks.findAll().get(0).getDueAt());
        assertEquals(Instant.parse("2026-12-05T16:00:00Z"), tasks.findAll().get(1).getDueAt());
        assertNull(tasks.findAll().get(1).getCompletedAt());

        TaskDetails details = new TaskDetails(TaskDate.parse("2026-12-01 10:00"), null,
                90, TaskDetails.Priority.HIGH, "CSC207, Report", "Draft first");
        tasks.updateDetails("planning", details.withEstimatedEnd(), null, "Submit the report");
        Instant started = tasks.markStarted("planning").orElseThrow().getStartedAt();
        assertEquals(started, tasks.markStarted("planning").orElseThrow().getStartedAt());
        Task completed = tasks.markCompleted("planning").orElseThrow();

        SqliteDatabase reopened = new SqliteDatabase(database.getPath());
        reopened.initializeSchema();
        Task loaded = new SqliteTaskDAO(reopened).findAll().get(0);
        assertNull(loaded.getDueAt());
        assertEquals("Submit the report", loaded.getTitle());
        assertEquals("2026-12-01T11:30", loaded.getDetails().getPlannedEnd().toString());
        assertEquals(90, loaded.getDetails().getEstimateMinutes());
        assertEquals(TaskDetails.Priority.HIGH, loaded.getDetails().getPriority());
        assertTrue(loaded.getDetails().hasTag("csc207"));
        assertEquals("Draft first", loaded.getDetails().getNotes());
        assertEquals(started, loaded.getStartedAt());
        assertEquals(completed.getCompletedAt(), loaded.getCompletedAt());
    }

    @Test
    void upgradesVersionOneDatabaseAndPreservesNotesTagsAndMemories() throws Exception {
        SqliteDatabase database = new SqliteDatabase(tempDir.resolve("notes.db"));
        try (Connection connection = database.connect(); Statement statement = connection.createStatement()) {
            statement.execute(
                    "CREATE TABLE note (id TEXT PRIMARY KEY, title TEXT NOT NULL, markdown TEXT NOT"
                        + " NULL, created_at TEXT NOT NULL, updated_at TEXT NOT NULL)");
            statement.execute(
                    "CREATE TABLE note_tag (note_id TEXT NOT NULL REFERENCES note(id) ON DELETE"
                        + " CASCADE, tag TEXT COLLATE NOCASE NOT NULL, PRIMARY KEY (note_id,"
                        + " tag))");
            statement.execute(
                    "CREATE TABLE memory (id TEXT PRIMARY KEY, content TEXT NOT NULL, source"
                        + " TEXT)");
            statement.execute("PRAGMA user_version = 1");
        }
        SqliteNoteDAO notes = new SqliteNoteDAO(database);
        Instant timestamp = Instant.parse("2026-11-28T15:00:00Z");
        notes.save(
                new Note("n", "Course notes", "# CSC207", List.of("study"), timestamp, timestamp));
        SqliteMemoryDAO memories = new SqliteMemoryDAO(database);
        memories.save(new Memory("m", "Review CSC207", "user"));

        database.initializeSchema();

        try (Connection connection = database.connect();
             Statement statement = connection.createStatement();
             ResultSet version = statement.executeQuery("PRAGMA user_version")) {
            assertTrue(version.next());
            assertEquals(SqliteDatabase.SCHEMA_VERSION, version.getInt(1));
        }

        Note loaded = notes.findById("n").orElseThrow();
        assertEquals("# CSC207", loaded.getMarkdown());
        assertEquals(List.of("study"), loaded.getTags());
        assertEquals("m", memories.findRelevant("CSC207").get(0).getId());

        SqliteTaskDAO tasks = new SqliteTaskDAO(database);
        tasks.save(new Task("t", "Prepare demo", false));
        assertEquals("t", tasks.findAll().get(0).getId());
    }
}
