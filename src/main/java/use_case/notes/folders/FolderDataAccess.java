package use_case.notes.folders;

import entity.FolderSnapshot;
import entity.NoteFolder;

public interface FolderDataAccess {
    FolderSnapshot load();
    void create(NoteFolder folder);
    void rename(String id, String name);
    void delete(String id);
    void moveNote(String noteId, String folderId);
    void moveFolder(String id, String parent);
}
