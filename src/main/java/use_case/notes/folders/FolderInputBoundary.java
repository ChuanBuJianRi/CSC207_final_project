package use_case.notes.folders;

import entity.FolderSnapshot;

public interface FolderInputBoundary {
    FolderSnapshot load();
    String create(String parent, String name);
    void rename(String id, String name);
    void delete(String id);
    void moveNote(String noteId, String folderId);
    void moveFolder(String id, String parent);
}
