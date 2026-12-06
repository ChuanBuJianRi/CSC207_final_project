package data_access;

import entity.TaskDate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Opens the single local SQLite database used by the app and creates its schema.
 */
public final class SqliteDatabase {
    public static final int SCHEMA_VERSION = 6;
    public static final String DEFAULT_PATH = "data/notes.db";
    public static final String PATH_ENV = "NOTES_DB_PATH";

    private final Path path;

    public SqliteDatabase(Path path) {
        this.path = path.toAbsolutePath().normalize();
    }

    public static SqliteDatabase fromEnvironment() {
        String value = DatabaseSettings.get("SQLITE_DB_PATH",
                DatabaseSettings.get(PATH_ENV, DEFAULT_PATH));
        return new SqliteDatabase(Path.of(value));
    }

    public Path getPath() {
        return path;
    }

    /**
     * Opens a connection with the settings every DAO needs.
     */
    public Connection connect() {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Connection connection = DriverManager.getConnection("jdbc:sqlite:" + path);
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys = ON");
                statement.execute("PRAGMA busy_timeout = 5000");
            }
            return connection;
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not create the local database folder.", exception);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not open the local database.", exception);
        }
    }

    /**
     * Creates missing tables and upgrades legacy task columns without changing saved records.
     * Safe to call more than once.
     */
    public void initializeSchema() {
        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode = WAL");
            int schemaVersion;
            try (ResultSet version = statement.executeQuery("PRAGMA user_version")) {
                schemaVersion = version.next() ? version.getInt(1) : 0;
                if (schemaVersion > SCHEMA_VERSION) {
                    throw new IllegalStateException(
                            "This database was created by a newer app version.");
                }
            }
            connection.setAutoCommit(false);
            statement.execute("CREATE TABLE IF NOT EXISTS note ("
                    + "id TEXT PRIMARY KEY,"
                    + "title TEXT NOT NULL,"
                    + "markdown TEXT NOT NULL,"
                    + "created_at TEXT NOT NULL,"
                    + "updated_at TEXT NOT NULL)");
            statement.execute("CREATE TABLE IF NOT EXISTS note_tag ("
                    + "note_id TEXT NOT NULL REFERENCES note(id) ON DELETE CASCADE,"
                    + "tag TEXT COLLATE NOCASE NOT NULL,"
                    + "PRIMARY KEY (note_id, tag))");
            statement.execute("CREATE TABLE IF NOT EXISTS memory ("
                    + "id TEXT PRIMARY KEY,"
                    + "content TEXT NOT NULL,"
                    + "source TEXT)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_note_updated"
                    + " ON note(updated_at DESC)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_note_tag_tag"
                    + " ON note_tag(tag)");
            statement.execute("CREATE TABLE IF NOT EXISTS task ("
                    + "creation_order INTEGER PRIMARY KEY,"
                    + "id TEXT NOT NULL UNIQUE,"
                    + "title TEXT NOT NULL,"
                    + "completed INTEGER NOT NULL CHECK (completed IN (0, 1)))");
            addColumn(connection, "task", "created_at", "TEXT");
            addColumn(connection, "task", "due_at", "TEXT");
            addColumn(connection, "task", "completed_at", "TEXT");
            addColumn(connection, "task", "planned_start", "TEXT");
            addColumn(connection, "task", "planned_end", "TEXT");
            addColumn(
                    connection, "task", "estimate_minutes", "INTEGER CHECK (estimate_minutes > 0)");
            addColumn(
                    connection,
                    "task",
                    "priority",
                    "TEXT NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('HIGH', 'NORMAL', 'LOW'))");
            addColumn(connection, "task", "tags", "TEXT NOT NULL DEFAULT ''");
            addColumn(connection, "task", "notes", "TEXT NOT NULL DEFAULT ''");
            addColumn(connection, "task", "started_at", "TEXT");
            if (schemaVersion < 4 && hasColumn(connection, "task", "deadline")) {
                migratePlanningDeadlines(connection);
            }
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS user_profile (id INTEGER PRIMARY KEY CHECK (id ="
                        + " 1),name TEXT NOT NULL, city TEXT NOT NULL, region TEXT NOT NULL,"
                        + " country TEXT NOT NULL)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS workspace_preference (key TEXT PRIMARY KEY, value"
                        + " TEXT NOT NULL)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS note_folder (id TEXT PRIMARY KEY, name TEXT NOT"
                        + " NULL, name_key TEXT NOT NULL, parent_id TEXT REFERENCES note_folder(id)"
                        + " ON DELETE CASCADE)");
            statement.execute(
                    "CREATE UNIQUE INDEX IF NOT EXISTS idx_folder_sibling_name ON"
                        + " note_folder(COALESCE(parent_id, ''), name_key)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS note_folder_member (note_id TEXT PRIMARY KEY"
                        + " REFERENCES note(id) ON DELETE CASCADE, folder_id TEXT NOT NULL"
                        + " REFERENCES note_folder(id) ON DELETE CASCADE)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS calendar_event (id TEXT PRIMARY KEY NOT NULL, title"
                        + " TEXT NOT NULL CHECK (length(trim(title)) > 0),local_time TEXT NOT"
                        + " NULL)");
            statement.execute(
                    "CREATE INDEX IF NOT EXISTS idx_calendar_event_time ON"
                        + " calendar_event(local_time, id)");
            if (schemaVersion < 6) {
                migrateCalendarTodos(connection);
            }
            statement.execute("PRAGMA user_version = " + SCHEMA_VERSION);
            connection.commit();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not initialize the local database.", exception);
        }
    }

    /** Imports legacy calendar records once; the original table remains as an archive. */
    private static void migrateCalendarTodos(Connection connection) throws SQLException {
        java.util.List<entity.Event> legacy = new java.util.ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery(
                                "SELECT id, title, local_time FROM calendar_event")) {
            while (rows.next()) {
                legacy.add(
                        new entity.Event(
                                rows.getString("id"),
                                rows.getString("title"),
                                rows.getString("local_time")));
            }
        }
        java.util.Set<String> usedIds = new java.util.HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT id FROM task")) {
            while (rows.next()) {
                usedIds.add(rows.getString(1));
            }
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO task (id, title, completed, due_at) VALUES (?, ?, 0, ?)")) {
            for (entity.Event event : legacy) {
                String id = event.getId();
                while (usedIds.contains(id)) {
                    id = "calendar:" + id;
                }
                usedIds.add(id);
                insert.setString(1, id);
                insert.setString(2, event.getTitle());
                insert.setString(3, event.getDateTime().atZone(ZoneId.systemDefault()).toInstant().toString());
                insert.executeUpdate();
            }
        }
    }

    private static void addColumn(Connection connection, String table, String column, String type) throws SQLException {
        if (hasColumn(connection, table, column)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    private static boolean hasColumn(Connection connection, String table, String column) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) {
                if (column.equals(columns.getString("name"))) {
                    return true;
                }
            }
            return false;
        }
    }

    private static void migratePlanningDeadlines(Connection connection) throws SQLException {
        ZoneId localZone = ZoneId.systemDefault();
        try (Statement statement = connection.createStatement();
                ResultSet rows =
                        statement.executeQuery(
                                "SELECT id, deadline FROM task WHERE due_at IS NULL AND"
                                    + " NULLIF(TRIM(deadline), '') IS NOT NULL");
                PreparedStatement update =
                        connection.prepareStatement("UPDATE task SET due_at = ? WHERE id = ?")) {
            while (rows.next()) {
                TaskDate deadline = TaskDate.parse(rows.getString("deadline"));
                LocalDateTime local = deadline.hasTime() ? deadline.asStart() : deadline.getDate().atTime(23, 59);
                update.setString(1, local.atZone(localZone).toInstant().toString());
                update.setString(2, rows.getString("id"));
                update.addBatch();
            }
            update.executeBatch();
        }
    }
}
