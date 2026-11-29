package view;

import org.junit.jupiter.api.Test;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class NoteFoldersTest {
    @Test void doubleClickEntersChildrenAndBackReturnsOneLevelAtATime() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            WorkspaceSession session = new WorkspaceSession();
            String school = session.createFolder("School");
            String course = session.createFolder(school, "CSC236");
            String lectures = session.createFolder(course, "Lectures");
            AtomicReference<String> current = new AtomicReference<>();
            NoteFolders panel = new NoteFolders(session, current::set, () -> {});
            JList<?> list = find(panel, JList.class);
            JButton back = findBack(panel);
            assertFalse(back.isEnabled());
            list.setSelectedValue(school, true);
            assertEquals(WorkspaceSession.ALL, current.get());
            doubleClick(list, 2);
            assertEquals(school, current.get());
            assertEquals(1, list.getModel().getSize());
            assertEquals(course, list.getModel().getElementAt(0));
            doubleClick(list, 0);
            assertEquals(course, current.get());
            list.setSelectedIndex(0);
            list.getActionMap().get("openFolder").actionPerformed(null);
            assertEquals(lectures, current.get());
            assertEquals(0, list.getModel().getSize());
            back.doClick(0); assertEquals(course, current.get());
            back.doClick(0); assertEquals(school, current.get());
            back.doClick(0); assertEquals(WorkspaceSession.ALL, current.get());
            assertFalse(back.isEnabled());
        });
    }
    private static void doubleClick(JList<?> list, int row) {
        list.setSize(220, 200);
        list.setSelectedIndex(row);
        list.dispatchEvent(new MouseEvent(list, MouseEvent.MOUSE_CLICKED, 0, 0,
                12, row * 34 + 12, 2, false, MouseEvent.BUTTON1));
    }
    private static JButton findBack(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JButton && "Back to parent folder".equals(
                    child.getAccessibleContext().getAccessibleName())) return (JButton) child;
            if (child instanceof Container) {
                JButton result = findBack((Container) child);
                if (result != null) return result;
            }
        }
        return null;
    }
    private static <T> T find(Container parent, Class<T> type) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) return type.cast(child);
            if (child instanceof Container) {
                T result = find((Container) child, type);
                if (result != null) return result;
            }
        }
        return null;
    }
}
