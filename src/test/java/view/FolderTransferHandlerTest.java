package view;

import data_access.InMemoryFolderDAO;
import interface_adapter.notes.FolderController;
import use_case.notes.folders.FolderInteractor;
import org.junit.jupiter.api.Test;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class FolderTransferHandlerTest {
    @Test void draggingFolderMovesItsSubtreeAndRejectsCyclesAndConflicts() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FolderController folders = new FolderController(new FolderInteractor(new InMemoryFolderDAO()));
            String source = folders.createFolder("Source");
            String child = folders.createFolder(source, "Child");
            String target = folders.createFolder("Target");
            String duplicate = folders.createFolder(target, "Source");
            folders.moveNote("note", child);
            AtomicInteger changes = new AtomicInteger();
            FolderTransferHandler handler = new FolderTransferHandler(new JList<>(), folders, () -> true,
                    changes::incrementAndGet, message -> fail(message));
            assertFalse(handler.accepts("desktop-folder:" + source, source));
            assertFalse(handler.accepts("desktop-folder:" + source, child));
            assertFalse(handler.accepts("desktop-folder:" + source, target));
            assertFalse(handler.accepts("plain text", target));
            folders.renameFolder(duplicate, "Other");
            assertTrue(handler.move("desktop-folder:" + source, target));
            assertEquals(target, folders.parentFolder(source));
            assertEquals("Target / Source / Child", folders.folderPath(child));
            assertTrue(folders.includes(child, "note"));
            assertEquals(1, changes.get());
            assertTrue(handler.move("desktop-folder:" + source, FolderController.ALL));
            assertEquals(FolderController.ALL, folders.parentFolder(source));
        });
    }
    @Test void cancellingNoteDropLeavesMembershipUntouched() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            FolderController folders = new FolderController(new FolderInteractor(new InMemoryFolderDAO()));
            String target = folders.createFolder("Target");
            FolderTransferHandler handler = new FolderTransferHandler(new JList<>(), folders, () -> false,
                    () -> fail("No refresh expected"), message -> fail(message));
            assertFalse(handler.move("desktop-note:note", target));
            assertEquals(FolderController.ALL, folders.noteFolder("note"));
        });
    }
}
