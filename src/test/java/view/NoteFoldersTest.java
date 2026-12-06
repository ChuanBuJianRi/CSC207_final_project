package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import interface_adapter.notes.FolderController;

import org.junit.jupiter.api.Test;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.SwingUtilities;

class NoteFoldersTest {
    @Test void singleClickEntersChildrenAndBackReturnsOneLevelAtATime() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    FolderController session =
                            new FolderController(
                                    new use_case.notes.folders.FolderInteractor(
                                            new data_access.InMemoryFolderDAO()));
                    String school = session.createFolder("School");
                    String course = session.createFolder(school, "CSC236");
                    String lectures = session.createFolder(course, "Lectures");
                    AtomicReference<String> current = new AtomicReference<>();
                    NoteFolders panel = new NoteFolders(session, current::set, () -> {});
                    JList<?> list = find(panel, JList.class);
                    JButton back = findBack(panel);
                    assertFalse(back.isEnabled());
                    list.setSelectedValue(school, true);
                    assertEquals(FolderController.ALL, current.get());
                    click(list, 0);
                    assertEquals(school, current.get());
                    assertEquals(1, list.getModel().getSize());
                    assertEquals(course, list.getModel().getElementAt(0));
                    assertEquals("Notes / School", findPath(panel).getText());
                    click(list, 0);
                    assertEquals(course, current.get());
                    assertEquals("Notes / School / CSC236", findPath(panel).getText());
                    list.setSelectedIndex(0);
                    list.getActionMap().get("openFolder").actionPerformed(null);
                    assertEquals(lectures, current.get());
                    assertEquals(0, list.getModel().getSize());
                    assertEquals("Notes / School / CSC236 / Lectures", findPath(panel).getText());
                    back.doClick(0);
                    assertEquals(course, current.get());
                    back.doClick(0);
                    assertEquals(school, current.get());
                    back.doClick(0);
                    assertEquals(FolderController.ALL, current.get());
                    assertFalse(back.isEnabled());
                });
    }

    @Test void secondClickDoesNotAccidentallyEnterAChildAtTheSamePosition() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    FolderController session =
                            new FolderController(
                                    new use_case.notes.folders.FolderInteractor(
                                            new data_access.InMemoryFolderDAO()));
                    String school = session.createFolder("School");
                    String course = session.createFolder(school, "Course");
                    String lectures = session.createFolder(course, "Lectures");
                    AtomicReference<String> current = new AtomicReference<>();
                    NoteFolders panel = new NoteFolders(session, current::set, () -> {});
                    JList<?> list = find(panel, JList.class);
                    click(list, 0);
                    click(list, 0);
                    list.dispatchEvent(
                            new MouseEvent(
                                    list,
                                    MouseEvent.MOUSE_CLICKED,
                                    0,
                                    0,
                                    12,
                                    12,
                                    2,
                                    false,
                                    MouseEvent.BUTTON1));
                    assertEquals(course, current.get());
                    assertEquals(lectures, list.getModel().getElementAt(0));
                });
    }

    @Test void rootShowsOnlyChildFoldersAndBackRestoresRoot() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    FolderController session =
                            new FolderController(
                                    new use_case.notes.folders.FolderInteractor(
                                            new data_access.InMemoryFolderDAO()));
                    String school = session.createFolder("School");
                    AtomicReference<String> current = new AtomicReference<>();
                    NoteFolders panel = new NoteFolders(session, current::set, () -> {});
                    JList<?> list = find(panel, JList.class);
                    assertEquals(1, list.getModel().getSize());
                    assertEquals(school, list.getModel().getElementAt(0));
                    click(list, 0);
                    assertEquals(school, current.get());
                    assertEquals(0, list.getModel().getSize());
                    assertEquals("Notes / School", findPath(panel).getText());
                    findBack(panel).doClick(0);
                    assertEquals(FolderController.ALL, current.get());
                    assertEquals(school, list.getModel().getElementAt(0));
                });
    }

    @Test void navigationUpdatesNoteFilterAndIgnoresClicksBelowFolderRows() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    FolderController session =
                            new FolderController(
                                    new use_case.notes.folders.FolderInteractor(
                                            new data_access.InMemoryFolderDAO()));
                    String school = session.createFolder("School");
                    String course = session.createFolder(school, "Course");
                    session.moveNote("school-note", school);
                    session.moveNote("course-note", course);
                    java.util.List<String> notes =
                            java.util.List.of("school-note", "course-note", "unfiled-note");
                    AtomicReference<java.util.List<String>> visible = new AtomicReference<>();
                    NoteFolders panel =
                            new NoteFolders(
                                    session,
                                    folder ->
                                            visible.set(
                                                    notes.stream()
                                                            .filter(
                                                                    id ->
                                                                            session.includes(
                                                                                    folder, id))
                                                            .collect(
                                                                    java.util.stream.Collectors
                                                                            .toList())),
                                    () -> {});
                    JList<?> list = find(panel, JList.class);
                    assertEquals(notes, visible.get());
                    click(list, 0);
                    assertEquals(java.util.List.of("school-note"), visible.get());
                    list.dispatchEvent(
                            new MouseEvent(
                                    list,
                                    MouseEvent.MOUSE_CLICKED,
                                    0,
                                    0,
                                    12,
                                    150,
                                    1,
                                    false,
                                    MouseEvent.BUTTON1));
                    assertEquals(java.util.List.of("school-note"), visible.get());
                    click(list, 0);
                    assertEquals(java.util.List.of("course-note"), visible.get());
                    findBack(panel).doClick(0);
                    assertEquals(java.util.List.of("school-note"), visible.get());
                    findBack(panel).doClick(0);
                    assertEquals(notes, visible.get());
                });
    }

    private static void click(JList<?> list, int row) {
        list.setSize(220, 200);
        list.setSelectedIndex(row);
        list.dispatchEvent(new MouseEvent(list, MouseEvent.MOUSE_CLICKED, 0, 0,
                12, row * 34 + 12, 1, false, MouseEvent.BUTTON1));
    }
    private static JLabel findPath(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JLabel
                    && "Current folder path"
                            .equals(child.getAccessibleContext().getAccessibleName())) {
                return (JLabel) child; }
            if (child instanceof Container) {
                JLabel result = findPath((Container) child);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
    private static JButton findBack(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JButton
                    && "Back to parent folder"
                            .equals(child.getAccessibleContext().getAccessibleName())) {
                return (JButton) child; }
            if (child instanceof Container) {
                JButton result = findBack((Container) child);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
    private static <T> T find(Container parent, Class<T> type) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T result = find((Container) child, type);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
}
