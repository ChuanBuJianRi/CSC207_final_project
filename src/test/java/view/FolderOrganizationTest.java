package view;

import org.junit.jupiter.api.Test;
import interface_adapter.notes.FolderController;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class FolderOrganizationTest {
    @Test void nestedFoldersKeepStableMembershipAndAllowNamesInDifferentParents() {
        FolderController s = new FolderController(new use_case.notes.folders.FolderInteractor(new data_access.InMemoryFolderDAO()));
        String school = s.createFolder("School");
        String personal = s.createFolder("Personal");
        String course = s.createFolder(school, "CSC236");
        String lectures = s.createFolder(course, "Lectures");
        String other = s.createFolder(personal, "Lectures");
        s.moveNote("note", lectures);
        assertEquals(java.util.List.of(course), s.children(school));
        assertEquals(course, s.parentFolder(lectures));
        assertThrows(IllegalArgumentException.class, () -> s.createFolder(course, " lectures "));
        s.renameFolder(school, "University");
        assertEquals("University / CSC236 / Lectures", s.folderPath(lectures));
        assertTrue(s.includes(lectures, "note"));
        assertFalse(s.includes(course, "note"));
        s.deleteFolder(school);
        assertTrue(s.includes(FolderController.INBOX, "note"));
        assertFalse(s.folders().contains(lectures));
        assertTrue(s.folders().contains(other));
    }
    @Test void folderRenameAndDeletePreserveNoteMembershipWithoutDeletingNotes() {
        FolderController s = new FolderController(new use_case.notes.folders.FolderInteractor(new data_access.InMemoryFolderDAO()));
        String folder = s.createFolder("Class"); s.moveNote("note-1", folder);
        s.renameFolder(folder, "University");
        assertEquals("University", s.folderName(folder));
        assertTrue(s.includes(folder, "note-1"));
        assertFalse(s.includes(FolderController.INBOX, "note-1"));
        s.deleteFolder(folder);
        assertTrue(s.includes(FolderController.INBOX, "note-1"));
        assertTrue(s.includes(FolderController.ALL, "note-1"));
        assertThrows(IllegalArgumentException.class, () -> s.deleteFolder(FolderController.INBOX));
        assertThrows(IllegalArgumentException.class, () -> s.createFolder("  "));
        assertThrows(IllegalArgumentException.class, () -> s.createFolder(FolderController.ALL));
    }
    @Test void separateInMemoryAdaptersAreIsolated() {
        FolderController first = new FolderController(new use_case.notes.folders.FolderInteractor(new data_access.InMemoryFolderDAO())); String id = first.createFolder("Temporary");
        assertFalse(new FolderController(new use_case.notes.folders.FolderInteractor(new data_access.InMemoryFolderDAO())).folders().contains(id));
    }
}
