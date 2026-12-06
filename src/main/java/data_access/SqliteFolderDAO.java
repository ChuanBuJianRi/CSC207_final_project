package data_access;

import entity.FolderSnapshot;
import entity.NoteFolder;
import use_case.notes.folders.FolderDataAccess;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Foreign keys remove folder memberships on subtree deletion, never the notes themselves. */
public final class SqliteFolderDAO implements FolderDataAccess {
    private final SqliteDatabase database;
    public SqliteFolderDAO(SqliteDatabase database) { this.database = database; }
    @Override public FolderSnapshot load() {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            List<NoteFolder> folders = new ArrayList<>();
            Map<String, String> memberships = new LinkedHashMap<>();
            try (PreparedStatement query =
                            connection.prepareStatement(
                                    "SELECT id, name, parent_id FROM note_folder ORDER BY name_key,"
                                        + " id");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    folders.add(
                            new NoteFolder(
                                    rows.getString(1),
                                    rows.getString(2),
                                    rows.getString(3) == null
                                            ? FolderSnapshot.ALL
                                            : rows.getString(3)));
                }
            }
            try (PreparedStatement query =
                            connection.prepareStatement(
                                    "SELECT note_id, folder_id FROM note_folder_member");
                    ResultSet rows = query.executeQuery()) {
                while (rows.next()) {
                    memberships.put(rows.getString(1), rows.getString(2));
                }
            }
            connection.commit();
            return new FolderSnapshot(folders, memberships);
        } catch (SQLException error) {
            throw new IllegalStateException("Could not load note folders.", error);
        }
    }
    @Override public void create(NoteFolder folder) {
        update(
                "INSERT INTO note_folder (id, name, name_key, parent_id) VALUES (?, ?, ?, ?)",
                folder.getId(),
                folder.getName(),
                folder.getName().toLowerCase(Locale.ROOT),
                FolderSnapshot.ALL.equals(folder.getParent()) ? null : folder.getParent());
    }
    @Override public void rename(String id, String name) {
        update(
                "UPDATE note_folder SET name = ?, name_key = ? WHERE id = ?",
                name,
                name.toLowerCase(Locale.ROOT),
                id);
    }
    @Override public void delete(String id) {
        update("DELETE FROM note_folder WHERE id = ?", id);
    }
    @Override public void moveFolder(String id, String parent) {
        update(
                "UPDATE note_folder SET parent_id = ? WHERE id = ?",
                FolderSnapshot.ALL.equals(parent) ? null : parent,
                id);
    }
    @Override public void moveNote(String noteId, String folderId) {
        try (Connection connection = database.connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement query =
                    connection.prepareStatement("SELECT id FROM note WHERE id = ?")) {
                query.setString(1, noteId);
                try (ResultSet rows = query.executeQuery()) {
                    if (!rows.next()) {
                        throw new IllegalStateException("The note no longer exists.");
                    }
                }
            }
            if (FolderSnapshot.INBOX.equals(folderId)) {
                try (PreparedStatement query =
                        connection.prepareStatement(
                                "DELETE FROM note_folder_member WHERE note_id = ?")) {
                    query.setString(1, noteId);
                    query.executeUpdate();
                }
            } else {
                try (PreparedStatement query =
                        connection.prepareStatement(
                                "INSERT INTO note_folder_member (note_id, folder_id) VALUES (?, ?)"
                                    + " ON CONFLICT(note_id) DO UPDATE SET folder_id ="
                                    + " excluded.folder_id")) {
                    query.setString(1, noteId);
                    query.setString(2, folderId);
                    query.executeUpdate();
                }
            }
            connection.commit();
        } catch (SQLException error) {
            throw new IllegalStateException(
                    "Could not move the note. Its original folder was kept.", error);
        }
    }
    private void update(String sql, String... values) {
        try (Connection connection = database.connect(); PreparedStatement query = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.length; index++) {
                query.setString(index + 1, values[index]);
            }
            if (query.executeUpdate() == 0) {
                throw new IllegalStateException(
                        "The folder no longer exists. Reopen Notes to refresh.");
            }
        } catch (SQLException error) {
            throw new IllegalStateException(
                    "Could not save the folder change. Check its name and parent, then retry.",
                    error);
        }
    }
}
