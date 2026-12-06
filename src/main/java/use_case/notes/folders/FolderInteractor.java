package use_case.notes.folders;

import entity.FolderSnapshot;
import entity.NoteFolder;
import java.util.UUID;

public final class FolderInteractor implements FolderInputBoundary {
    private final FolderDataAccess folders;
    public FolderInteractor(FolderDataAccess folders) { this.folders = folders; }
    @Override public FolderSnapshot load() { return folders.load(); }
    @Override public String create(String parent, String name) {
        String clean = load().validateName(parent, name, null);
        String id = UUID.randomUUID().toString();
        folders.create(new NoteFolder(id, clean, parent));
        return id;
    }
    @Override public void rename(String id, String name) {
        FolderSnapshot state = load();
        String parent = state.requireFolder(id).getParent();
        folders.rename(id, state.validateName(parent, name, id));
    }
    @Override public void delete(String id) {
        load().requireFolder(id);
        folders.delete(id);
    }
    @Override public void moveNote(String noteId, String folderId) {
        if (noteId == null || noteId.isBlank()) {
            throw new IllegalArgumentException("Select a saved note first.");
        }
        if (!FolderSnapshot.INBOX.equals(folderId)) {
            load().requireFolder(folderId);
        }
        folders.moveNote(noteId, folderId);
    }
    @Override public void moveFolder(String id, String parent) {
        load().validateMove(id, parent);
        folders.moveFolder(id, parent);
    }
}
