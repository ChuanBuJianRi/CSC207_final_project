package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import data_access.SqliteDatabase;
import data_access.SqliteFolderDAO;
import data_access.SqliteNoteDAO;
import data_access.SqlitePreferenceDAO;
import data_access.SqliteTaskDAO;

import entity.Task;

import interface_adapter.notes.FolderController;
import interface_adapter.notes.NoteSort;
import interface_adapter.notes.NotesController;
import interface_adapter.notes.NotesPresenter;
import interface_adapter.notes.NotesViewModel;
import interface_adapter.preferences.PreferencesController;
import interface_adapter.todo.TaskSort;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import use_case.notes.create_note.CreateNoteInteractor;
import use_case.notes.delete_note.DeleteNoteInteractor;
import use_case.notes.folders.FolderInteractor;
import use_case.notes.list_notes.ListNotesInteractor;
import use_case.notes.update_note.UpdateNoteInteractor;
import use_case.preferences.PreferenceInteractor;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.details.TaskDetailsInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.time.Instant;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JList;
import javax.swing.SwingUtilities;

class WorkspaceFlowTest {
    @TempDir Path directory;
    private boolean discard;
    private boolean saveBeforeLeaving;
    private SqliteDatabase database() {
        SqliteDatabase db = new SqliteDatabase(directory.resolve("state.db"));
        db.initializeSchema();
        return db;
    }
    private PreferencesController preferences(SqliteDatabase db) {
        return new PreferencesController(new PreferenceInteractor(new SqlitePreferenceDAO(db)));
    }
    private NotesPanel notes(SqliteDatabase db) {
        SqliteNoteDAO store = new SqliteNoteDAO(db);
        NotesViewModel vm = new NotesViewModel();
        NotesPresenter presenter = new NotesPresenter(vm);
        NotesController controller =
                new NotesController(
                        new CreateNoteInteractor(store, presenter),
                        new ListNotesInteractor(store, presenter),
                        new UpdateNoteInteractor(store, presenter),
                        new DeleteNoteInteractor(store, presenter));
        NotesPanel panel = new NotesPanel(controller, vm, null, null, null, new NotesPanel.ConfirmAction() {
                    public boolean confirm(String message) { return discard; }
                    public NotesPanel.UnsavedDecision unsavedChanges() {
                        return saveBeforeLeaving ? NotesPanel.UnsavedDecision.SAVE
                                : discard ? NotesPanel.UnsavedDecision.DISCARD : NotesPanel.UnsavedDecision.CANCEL;
                    }
                },
                new FolderController(new FolderInteractor(new SqliteFolderDAO(db))));
        panel.setPreferences(preferences(db));
        panel.refresh();
        return panel;
    }
    @Test void folderCreationSaveRestartAndCancelledNavigationKeepTheCorrectNote() throws Exception {
        SqliteDatabase db = database();
        FolderController folders = new FolderController(new FolderInteractor(new SqliteFolderDAO(db)));
        String school = folders.createFolder("School");
        SwingUtilities.invokeAndWait(
                () -> {
                    NotesPanel panel = notes(db);
                    JList<?> navigation = (JList<?>) find(panel, "Note folders");
                    click(navigation, 0);
                    panel.newButton.doClick(0);
                    panel.titleField.setText("In school");
                    panel.markdownArea.setText("Saved text");
                    panel.saveButton.doClick(0);
                    assertEquals(1, panel.listModel.size());
                    String id = panel.listModel.get(0).getId();
                    folders.refresh();
                    assertTrue(folders.includes(school, id));
                    panel.markdownArea.setText("Unsaved text");
                    JButton back = (JButton) find(panel, "Back to parent folder");
                    back.doClick(0);
                    assertEquals("Unsaved text", panel.markdownArea.getText());
                    assertEquals(0, navigation.getModel().getSize());
                    assertTrue(panel.saveButton.isEnabled());
                    panel.saveButton.doClick(0);
                    back.doClick(0);
                    assertEquals(1, navigation.getModel().getSize());
                    assertEquals("", panel.titleField.getText());
                    NotesPanel reopened = notes(database());
                    click((JList<?>) find(reopened, "Note folders"), 0);
                    assertEquals(id, reopened.listModel.get(0).getId());
                    reopened.noteList.setSelectedIndex(0);
                    assertEquals("Unsaved text", reopened.markdownArea.getText());
                });
    }

    @Test void notesSortRestoresAfterRestartAndKeepsSelectionWhileSorting() throws Exception {
        SqliteDatabase db = database();
        SwingUtilities.invokeAndWait(
                () -> {
                    NotesPanel panel = notes(db);
                    panel.newButton.doClick(0);
                    panel.titleField.setText("Zulu");
                    panel.saveButton.doClick(0);
                    panel.newButton.doClick(0);
                    panel.titleField.setText("Alpha");
                    panel.saveButton.doClick(0);
                    String selected = panel.noteList.getSelectedValue().getId();
                    ((JComboBox<?>) find(panel, "Note sort order")).setSelectedItem(NoteSort.TITLE);
                    assertEquals("Alpha", panel.listModel.get(0).getTitle());
                    assertEquals(selected, panel.noteList.getSelectedValue().getId());
                    NotesPanel reopened = notes(database());
                    assertEquals(
                            NoteSort.TITLE,
                            ((JComboBox<?>) find(reopened, "Note sort order")).getSelectedItem());
                    assertEquals("Alpha", reopened.listModel.get(0).getTitle());
                });
    }

    @Test void leftLibraryCreatesInsideNestedFolderAndRestoresMultipleTags() throws Exception {
        SqliteDatabase db = database();
        FolderController folders = new FolderController(new FolderInteractor(new SqliteFolderDAO(db)));
        String school = folders.createFolder("School");
        String course = folders.createFolder(school, "Course");
        new SqliteNoteDAO(db)
                .save(
                        new entity.Note(
                                "existing",
                                "Existing",
                                "",
                                java.util.List.of("Study", "Project"),
                                Instant.now(),
                                Instant.now()));
        SwingUtilities.invokeAndWait(
                () -> {
                    NotesPanel panel = notes(db);
                    JList<?> navigation = (JList<?>) find(panel, "Note folders");
                    click(navigation, 0);
                    click(navigation, 0);
                    panel.searchField.setText("no matches");
                    panel.refresh();
                    panel.tagFilter.setSelectedItem("Study");
                    panel.newButton.doClick(0);
                    String id = panel.noteList.getSelectedValue().getId();
                    assertEquals("Untitled note", panel.titleField.getText());
                    assertEquals("", panel.searchField.getText());
                    assertEquals(NotesPanel.ALL_TAGS, panel.tagFilter.getSelectedItem());
                    folders.refresh();
                    assertTrue(folders.includes(course, id));
                    assertEquals(
                            SwingUtilities.getAncestorOfClass(
                                    javax.swing.JScrollPane.class, navigation),
                            SwingUtilities.getAncestorOfClass(
                                    javax.swing.JScrollPane.class, panel.noteList));
                    panel.tagPicker.choices.setSelectedIndex(0);
                    panel.tagPicker.choices.getActionMap().get("toggleTag").actionPerformed(null);
                    panel.tagPicker.choices.setSelectedIndex(1);
                    panel.tagPicker.choices.getActionMap().get("toggleTag").actionPerformed(null);
                    panel.markdownArea.setText("Ready to write");
                    panel.saveButton.doClick(0);
                    assertEquals(
                            java.util.List.of("Project", "Study"),
                            new SqliteNoteDAO(db).findById(id).orElseThrow().getTags());
                    NotesPanel reopened = notes(database());
                    JList<?> reopenedNavigation = (JList<?>) find(reopened, "Note folders");
                    click(reopenedNavigation, 0);
                    click(reopenedNavigation, 0);
                    reopened.noteList.setSelectedIndex(0);
                    assertEquals(id, reopened.noteList.getSelectedValue().getId());
                    assertEquals(
                            java.util.List.of("Project", "Study"),
                            reopened.tagPicker.getSelectedTags());
                    assertEquals("Ready to write", reopened.markdownArea.getText());
                });
    }

    @Test void cancellingNewNotePreservesExistingChangesWithoutCreatingAnotherNote() throws Exception {
        SqliteDatabase db = database();
        SwingUtilities.invokeAndWait(() -> {
            NotesPanel panel = notes(db);
            panel.newButton.doClick(0);
            String id = panel.noteList.getSelectedValue().getId();
            panel.markdownArea.setText("Keep this draft");
            panel.newButton.doClick(0);
            assertEquals(id, panel.noteList.getSelectedValue().getId());
            assertEquals("Keep this draft", panel.markdownArea.getText());
            assertEquals(1, new SqliteNoteDAO(db).search(null, null).size());
        });
    }

    @Test void notesStayAtTheirOwnLevelAndContextActionsRenameAndMoveOutward() throws Exception {
        SqliteDatabase db = database();
        FolderController folders = new FolderController(new FolderInteractor(new SqliteFolderDAO(db)));
        String school = folders.createFolder("School");
        String course = folders.createFolder(school, "Course");
        SwingUtilities.invokeAndWait(
                () -> {
                    NotesPanel panel = notes(db);
                    JList<?> navigation = (JList<?>) find(panel, "Note folders");
                    click(navigation, 0);
                    click(navigation, 0);
                    panel.newButton.doClick(0);
                    String id = panel.noteList.getSelectedValue().getId();
                    panel.renameSelectedNote("Lecture notes");
                    assertEquals(
                            "Lecture notes",
                            new SqliteNoteDAO(db).findById(id).orElseThrow().getTitle());
                    JButton back = (JButton) find(panel, "Back to parent folder");
                    back.doClick(0);
                    assertTrue(panel.listModel.isEmpty());
                    back.doClick(0);
                    assertTrue(panel.listModel.isEmpty());
                    click(navigation, 0);
                    click(navigation, 0);
                    panel.noteList.setSelectedIndex(0);
                    javax.swing.JMenuItem moveUp =
                            (javax.swing.JMenuItem) panel.noteContextMenu().getComponent(1);
                    assertTrue(moveUp.isEnabled());
                    moveUp.doClick(0);
                    assertTrue(panel.listModel.isEmpty());
                    folders.refresh();
                    assertEquals(school, folders.noteFolder(id));
                    back.doClick(0);
                    panel.noteList.setSelectedIndex(0);
                    ((javax.swing.JMenuItem) panel.noteContextMenu().getComponent(1)).doClick(0);
                    assertTrue(panel.listModel.isEmpty());
                    back.doClick(0);
                    assertEquals(id, panel.listModel.get(0).getId());
                    panel.noteList.setSelectedIndex(0);
                    assertFalse(
                            ((javax.swing.JMenuItem) panel.noteContextMenu().getComponent(1))
                                    .isEnabled());
                    NotesPanel reopened = notes(database());
                    assertEquals("Lecture notes", reopened.listModel.get(0).getTitle());
                });
    }


    @Test void savingWhenSwitchingNotesKeepsSelectionAlignedWithTheEditor() throws Exception {
        SqliteDatabase db = database();
        SwingUtilities.invokeAndWait(
                () -> {
                    NotesPanel panel = notes(db);
                    panel.newButton.doClick(0);
                    panel.titleField.setText("First");
                    panel.saveButton.doClick(0);
                    String first = panel.noteList.getSelectedValue().getId();
                    panel.newButton.doClick(0);
                    panel.titleField.setText("Second");
                    panel.saveButton.doClick(0);
                    String second = panel.noteList.getSelectedValue().getId();
                    panel.markdownArea.setText("Save before switching");
                    saveBeforeLeaving = true;
                    panel.noteList.setSelectedIndex(1);
                    assertEquals(first, panel.noteList.getSelectedValue().getId());
                    assertEquals("First", panel.titleField.getText());
                    assertEquals(
                            "Save before switching",
                            new SqliteNoteDAO(db).findById(second).orElseThrow().getMarkdown());
                });
    }


    @Test void aFolderRefreshFailureAfterCommitDoesNotReportAnUnsavedNote() throws Exception {
        SqliteDatabase db = database();
        SqliteNoteDAO store = new SqliteNoteDAO(db);
        java.util.concurrent.atomic.AtomicInteger loads = new java.util.concurrent.atomic.AtomicInteger();
        use_case.notes.folders.FolderInputBoundary unavailableAfterLoad =
                new use_case.notes.folders.FolderInputBoundary() {
                    public entity.FolderSnapshot load() {
                        if (loads.getAndIncrement() > 0) {
                            throw new IllegalStateException("Read failed");
                        }
                        return new entity.FolderSnapshot(java.util.List.of(), java.util.Map.of());
                    }

                    public String create(String parent, String name) {
                        throw new UnsupportedOperationException();
                    }

                    public void rename(String id, String name) {
                        throw new UnsupportedOperationException();
                    }

                    public void delete(String id) {
                        throw new UnsupportedOperationException();
                    }

                    public void moveNote(String id, String folder) {
                        throw new UnsupportedOperationException();
                    }

                    public void moveFolder(String id, String parent) {
                        throw new UnsupportedOperationException();
                    }
                };
        SwingUtilities.invokeAndWait(
                () -> {
                    NotesViewModel vm = new NotesViewModel();
                    NotesPresenter presenter = new NotesPresenter(vm);
                    NotesController controller =
                            new NotesController(
                                    new CreateNoteInteractor(store, presenter),
                                    new ListNotesInteractor(store, presenter),
                                    new UpdateNoteInteractor(store, presenter),
                                    new DeleteNoteInteractor(store, presenter));
                    NotesPanel panel =
                            new NotesPanel(
                                    controller,
                                    vm,
                                    null,
                                    null,
                                    null,
                                    message -> false,
                                    new FolderController(unavailableAfterLoad));
                    panel.newButton.doClick(0);
                    panel.titleField.setText("Committed");
                    panel.saveButton.doClick(0);
                    assertEquals(1, store.search(null, null).size());
                    assertFalse(panel.saveButton.isEnabled());
                    assertTrue(panel.statusLabel.getText().startsWith("Note saved, but folders"));
                    assertTrue(panel.confirmLeaveWorkspace());
                });
    }

    private TodoPanel tasks(SqliteDatabase db) {
        SqliteTaskDAO store = new SqliteTaskDAO(db);
        TodoViewModel vm = new TodoViewModel();
        TodoPresenter presenter = new TodoPresenter(vm);
        TodoController controller =
                new TodoController(
                        new AddTaskInteractor(store, presenter),
                        new ListTasksInteractor(store, presenter),
                        new CompleteTaskInteractor(store, presenter),
                        new EditTaskInteractor(store, presenter),
                        new DeleteTaskInteractor(store, presenter),
                        new TaskDetailsInteractor(store, presenter));
        TodoPanel panel = new TodoPanel(controller, vm);
        panel.setPreferences(preferences(db));
        return panel;
    }
    @Test void tasksRestoreSortAndSupportCompleteThenReopenWithoutLosingDates() throws Exception {
        SqliteDatabase db = database();
        SqliteTaskDAO store = new SqliteTaskDAO(db);
        Instant now = Instant.parse("2026-11-30T04:00:00Z");
        store.save(new Task("z", "Zulu", false, now, now.plusSeconds(600), null));
        store.save(new Task("a", "Alpha", false, now.plusSeconds(1), null, null));
        SwingUtilities.invokeAndWait(
                () -> {
                    TodoPanel panel = tasks(db);
                    JList<?> list = (JList<?>) find(panel, "Tasks");
                    list.setSelectedIndex(0);
                    ((JComboBox<?>) find(panel, "Task sort order")).setSelectedItem(TaskSort.DUE);
                    assertEquals("z", ((Task) list.getModel().getElementAt(0)).getId());
                    assertEquals("a", ((Task) list.getSelectedValue()).getId());
                    click(list, 0);
                    assertTrue(store.findAll().get(0).isCompleted());
                    assertEquals("a", ((Task) list.getModel().getElementAt(0)).getId());
                    assertEquals("z", ((Task) list.getModel().getElementAt(1)).getId());
                    assertEquals("z", ((Task) list.getSelectedValue()).getId());
                    click(list, 1);
                    assertFalse(store.findAll().get(0).isCompleted());
                    assertEquals("z", ((Task) list.getModel().getElementAt(0)).getId());
                    assertEquals("z", ((Task) list.getSelectedValue()).getId());
                    assertNull(store.findAll().get(0).getCompletedAt());
                    assertEquals(now.plusSeconds(600), store.findAll().get(0).getDueAt());
                    TodoPanel reopened = tasks(database());
                    assertEquals(
                            TaskSort.DUE,
                            ((JComboBox<?>) find(reopened, "Task sort order")).getSelectedItem());
                });
    }
    private static void click(JList<?> list, int row) {
        list.setSize(700, 300);
        list.setSelectedIndex(row);
        int height = list.getFixedCellHeight();
        list.dispatchEvent(
                new MouseEvent(
                        list,
                        MouseEvent.MOUSE_CLICKED,
                        0,
                        0,
                        12,
                        row * height + 12,
                        1,
                        false,
                        MouseEvent.BUTTON1));
    }
    private static Component find(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (child.getAccessibleContext() != null
                    && name.equals(child.getAccessibleContext().getAccessibleName())) {
                return child;
            }
            if (child instanceof Container) {
                Component found = find((Container) child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
