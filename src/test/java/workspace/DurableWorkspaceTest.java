package workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import data_access.SqliteDatabase;
import data_access.SqliteFolderDAO;
import data_access.SqliteNoteDAO;
import data_access.SqlitePreferenceDAO;
import data_access.SqliteProfileDAO;
import data_access.SqliteTaskDAO;

import entity.Note;
import entity.Task;

import interface_adapter.notes.FolderController;
import interface_adapter.profile.ProfileController;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import use_case.notes.folders.FolderInteractor;
import use_case.preferences.PreferenceInteractor;
import use_case.preferences.WorkspacePreference;
import use_case.profile.ProfileInteractor;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

class DurableWorkspaceTest {
    @TempDir Path directory;
    private final Instant now = Instant.parse("2026-11-30T04:00:00Z");
    private SqliteDatabase database() {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("workspace.db"));
        database.initializeSchema();
        return database;
    }
    private Note note(String id) {
        return new Note(id, "Study", "# Original text", List.of("course"), now, now);
    }

    private FolderController folders(SqliteDatabase db) {
        return new FolderController(new FolderInteractor(new SqliteFolderDAO(db)));
    }

    @Test void restoresProfileAndPreferencesAndClearsOnlyProfile() {
        SqliteDatabase db = database();
        ProfileController first = new ProfileController(new ProfileInteractor(new SqliteProfileDAO(db)));
        first.save("  Student  ", "Toronto", "ON", "CA");
        PreferenceInteractor preferences = new PreferenceInteractor(new SqlitePreferenceDAO(db));
        preferences.set(WorkspacePreference.TASK_SORT, "DUE");
        preferences.set(WorkspacePreference.NOTE_SORT, "TITLE");
        preferences.set(WorkspacePreference.LAST_PAGE, "Notes");
        preferences.set(WorkspacePreference.ONBOARDING, "DISMISSED");
        new SqliteNoteDAO(db).save(note("n"));
        ProfileController restored = new ProfileController(new ProfileInteractor(new SqliteProfileDAO(database())));
        assertEquals("Student", restored.current().getName());
        assertEquals("Toronto", restored.current().getCity());
        assertEquals("ON", restored.current().getRegion());
        assertEquals("CA", restored.current().getCountry());
        PreferenceInteractor reread = new PreferenceInteractor(new SqlitePreferenceDAO(database()));
        assertEquals("DUE", reread.get(WorkspacePreference.TASK_SORT));
        assertEquals("TITLE", reread.get(WorkspacePreference.NOTE_SORT));
        assertEquals("Notes", reread.get(WorkspacePreference.LAST_PAGE));
        assertEquals("DISMISSED", reread.get(WorkspacePreference.ONBOARDING));
        restored.clear();
        assertTrue(new SqliteProfileDAO(database()).load().isEmpty());
        assertTrue(new SqliteNoteDAO(db).findById("n").isPresent());
        assertEquals("DUE", reread.get(WorkspacePreference.TASK_SORT));
    }

    @Test void taskDatesCompletionAndOrderSurviveRestartWithoutChangingOnRename() {
        SqliteDatabase db = database();
        SqliteTaskDAO tasks = new SqliteTaskDAO(db);
        tasks.save(new Task("old", "Old task", false));
        tasks.save(new Task("new", "New task", false, now, now.plusSeconds(3600), null));
        Instant completed = now.plusSeconds(1800);
        tasks.markCompleted("new", completed);
        tasks.markCompleted("new", completed.plusSeconds(9000));
        tasks.rename("new", "Renamed task");
        List<Task> restored = new SqliteTaskDAO(database()).findAll();
        assertEquals(
                List.of("old", "new"),
                restored.stream().map(Task::getId).collect(java.util.stream.Collectors.toList()));
        Task task = restored.get(1);
        assertEquals(now, task.getCreatedAt());
        assertEquals(now.plusSeconds(3600), task.getDueAt());
        assertEquals(completed, task.getCompletedAt());
        assertEquals(Task.CompletionTiming.ON_TIME, task.completionTiming());
        assertNull(restored.get(0).getCreatedAt());
        tasks.setCompletion("new", false, now);
        tasks.setDueAt("new", null);
        task = new SqliteTaskDAO(database()).findAll().get(1);
        assertFalse(task.isCompleted());
        assertNull(task.getCompletedAt());
        assertNull(task.getDueAt());
        assertEquals(now, task.getCreatedAt());
    }

    @Test void folderHierarchyMembershipAndSubtreeDeletionSurviveRestart() {
        SqliteDatabase db = database();
        FolderController first = folders(db);
        String parent = first.createFolder("School");
        String child = first.createFolder(parent, "Lectures");
        SqliteNoteDAO notes = new SqliteNoteDAO(db);
        notes.saveInFolder(note("n"), child);
        FolderController restored = folders(database());
        assertTrue(restored.includes(child, "n"));
        restored.renameFolder(parent, "University");
        restored = folders(database());
        assertEquals("University / Lectures", restored.folderPath(child));
        assertTrue(restored.includes(child, "n"));
        restored.deleteFolder(parent);
        restored = folders(database());
        assertEquals(List.of(FolderController.ALL, FolderController.INBOX), restored.folders());
        assertTrue(restored.includes(FolderController.INBOX, "n"));
        assertEquals("# Original text", notes.findById("n").orElseThrow().getMarkdown());
        assertEquals(List.of("course"), notes.findById("n").orElseThrow().getTags());
    }

    @Test void movingFolderPersistsItsSubtreeAndRejectsCyclesWithoutChangingContent() {
        SqliteDatabase db = database();
        FolderController first = folders(db);
        String school = first.createFolder("School");
        String course = first.createFolder(school, "Course");
        String target = first.createFolder("Archive");
        new SqliteNoteDAO(db).saveInFolder(note("n"), course);
        first.moveFolder(school, target);
        FolderController reopened = folders(database());
        assertEquals("Archive / School / Course", reopened.folderPath(course));
        assertEquals(course, reopened.noteFolder("n"));
        assertEquals(
                "# Original text", new SqliteNoteDAO(db).findById("n").orElseThrow().getMarkdown());
        assertThrows(IllegalArgumentException.class, () -> reopened.moveFolder(target, course));
        assertEquals(FolderController.ALL, folders(database()).parentFolder(target));
        reopened.moveFolder(school, FolderController.ALL);
        assertEquals("School / Course", folders(database()).folderPath(course));
    }

    @Test void failedFolderAssignmentRollsBackNewNoteAndKeepsExistingMembership() {
        SqliteDatabase db = database();
        FolderController folders = folders(db);
        String parent = folders.createFolder("School");
        SqliteNoteDAO notes = new SqliteNoteDAO(db);
        notes.saveInFolder(note("existing"), parent);
        assertThrows(
                IllegalStateException.class,
                () -> notes.saveInFolder(note("new"), "missing-folder"));
        assertTrue(notes.findById("new").isEmpty());
        assertThrows(
                IllegalStateException.class,
                () -> new SqliteFolderDAO(db).moveNote("existing", "missing-folder"));
        assertTrue(folders(db).includes(parent, "existing"));
        assertThrows(
                IllegalStateException.class,
                () -> new SqliteFolderDAO(db).moveNote("missing-note", parent));
        new SqliteFolderDAO(db).moveNote("existing", FolderController.INBOX);
        assertTrue(folders(db).includes(FolderController.INBOX, "existing"));
    }

    @Test void upgradesPopulatedVersionTwoDatabaseRepeatedlyAndPreservesUnknownDates() throws Exception {
        SqliteDatabase db = new SqliteDatabase(directory.resolve("workspace.db"));
        try (Connection connection = db.connect(); Statement sql = connection.createStatement()) {
            sql.execute(
                    "CREATE TABLE task (creation_order INTEGER PRIMARY KEY, id TEXT NOT NULL"
                        + " UNIQUE, title TEXT NOT NULL, completed INTEGER NOT NULL)");
            sql.execute(
                    "INSERT INTO task VALUES (9, 'pending', 'Legacy pending', 0), (12, 'done',"
                        + " 'Legacy done', 1)");
            sql.execute("PRAGMA user_version = 2");
        }
        db.initializeSchema();
        db.initializeSchema();
        List<Task> tasks = new SqliteTaskDAO(db).findAll();
        assertEquals(2, tasks.size());
        assertEquals("pending", tasks.get(0).getId());
        assertTrue(tasks.get(1).isCompleted());
        assertNull(tasks.get(0).getCreatedAt());
        assertNull(tasks.get(1).getCompletedAt());
        try (Connection connection = db.connect();
                Statement sql = connection.createStatement();
                ResultSet rows =
                        sql.executeQuery(
                                "SELECT creation_order FROM task ORDER BY creation_order")) {
            assertTrue(rows.next());
            assertEquals(9, rows.getInt(1));
            assertTrue(rows.next());
            assertEquals(12, rows.getInt(1));
        }
    }

    @Test void refusesNewerSchemaInsteadOfDowngradingIt() throws Exception {
        SqliteDatabase db = new SqliteDatabase(directory.resolve("workspace.db"));
        try (Connection connection = db.connect();
                Statement sql = connection.createStatement()) {
            sql.execute("PRAGMA user_version = 99");
        }
        assertThrows(IllegalStateException.class, db::initializeSchema);
        try (Connection connection = db.connect(); Statement sql = connection.createStatement();
             ResultSet rows = sql.executeQuery("PRAGMA user_version")) {
            assertTrue(rows.next());
            assertEquals(99, rows.getInt(1));
        }
    }
}
