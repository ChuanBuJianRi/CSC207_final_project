package interface_adapter.notes;

import entity.FolderSnapshot;
import use_case.notes.folders.FolderInputBoundary;
import java.util.List;

/** Cached presentation snapshot changes only after a successful use-case call. */
public final class FolderController {
    public static final String ALL = FolderSnapshot.ALL;
    public static final String INBOX = FolderSnapshot.INBOX;
    private final FolderInputBoundary folders;
    private FolderSnapshot state;

    public FolderController(FolderInputBoundary folders) {
        this.folders = folders;
        refresh();
    }

    public void refresh() { state = folders.load(); }
    public List<String> folders() { return state.folders(); }
    public List<String> children(String id) { return state.children(id); }
    public String folderName(String id) { return state.folderName(id); }
    public String folderPath(String id) { return state.folderPath(id); }
    public String parentFolder(String id) { return state.parentFolder(id); }
    public boolean includes(String folder, String noteId) { return state.includes(folder, noteId); }
    public String noteFolder(String noteId) { return state.noteFolder(noteId); }
    public void validateMove(String id, String parent) { state.validateMove(id, parent); }
    public String createFolder(String name) { return createFolder(ALL, name); }
    public String createFolder(String parent, String name) {
        String id = folders.create(parent, name);
        refresh();
        return id;
    }

    public void renameFolder(String id, String name) {
        folders.rename(id, name);
        refresh();
    }

    public void deleteFolder(String id) {
        folders.delete(id);
        refresh();
    }

    public void moveNote(String noteId, String folder) {
        folders.moveNote(noteId, folder);
        refresh();
    }

    public void moveFolder(String id, String parent) {
        folders.moveFolder(id, parent);
        refresh();
    }
}
