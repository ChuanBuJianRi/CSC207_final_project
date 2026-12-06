package data_access;

import entity.FolderSnapshot;
import entity.NoteFolder;
import use_case.notes.folders.FolderDataAccess;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Folder-only adapter for isolated tests and previews; production uses SQLite. */
public final class InMemoryFolderDAO implements FolderDataAccess {
    private final Map<String, NoteFolder> folders = new LinkedHashMap<>();
    private final Map<String, String> memberships = new HashMap<>();

    @Override
    public synchronized FolderSnapshot load() {
        return new FolderSnapshot(new ArrayList<>(folders.values()), memberships);
    }

    @Override public synchronized void create(NoteFolder folder) { folders.put(folder.getId(), folder); }
    @Override public synchronized void rename(String id, String name) {
        NoteFolder old = load().requireFolder(id);
        folders.put(id, new NoteFolder(id, name, old.getParent()));
    }
    @Override public synchronized void delete(String id) {
        for (String child : load().children(id)) {
            delete(child);
        }
        folders.remove(id);
        memberships.values().removeIf(id::equals);
    }
    @Override public synchronized void moveNote(String noteId, String folder) {
        if (FolderSnapshot.INBOX.equals(folder)) {
            memberships.remove(noteId);
        } else {
            memberships.put(noteId, folder);
        }
    }
    @Override public synchronized void moveFolder(String id, String parent) {
        NoteFolder old = load().requireFolder(id);
        folders.put(id, new NoteFolder(id, old.getName(), parent));
    }
}
