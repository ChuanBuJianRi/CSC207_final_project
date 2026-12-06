package view;

import interface_adapter.notes.FolderController;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

/** One scrolling library for the current folder's subfolders and notes. */
final class NoteFolders extends JPanel {
    private final FolderController session;
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> list = new JList<>(model);
    private final JButton back = new JButton("←");
    private final JLabel location = WorkspaceTheme.label("All notes", 13, WorkspaceTheme.INK);
    private final JLabel path = WorkspaceTheme.label("All notes", 11, WorkspaceTheme.MUTED);
    private final JLabel empty = WorkspaceTheme.label("No subfolders", 12, WorkspaceTheme.MUTED);
    private final Consumer<String> selected;
    private final Runnable moved;
    private final java.util.function.BooleanSupplier mayLeave;
    private final JList<?> notes;
    private String current = FolderController.ALL;

    NoteFolders(FolderController session, Consumer<String> selected, Runnable moved) {
        this(session, selected, moved, () -> true);
    }

    NoteFolders(FolderController session, Consumer<String> selected, Runnable moved,
                java.util.function.BooleanSupplier mayLeave) {
        this(session, selected, moved, mayLeave, null, null);
    }

    NoteFolders(FolderController session, Consumer<String> selected, Runnable moved,
                java.util.function.BooleanSupplier mayLeave, JList<?> notes, JButton newNote) {
        super(new BorderLayout(0, 8));
        this.notes = notes;
        this.mayLeave = mayLeave;
        this.session = session;
        this.selected = selected;
        this.moved = moved;
        setOpaque(false);
        JPanel top = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        JPanel heading = WorkspaceTheme.transparent(new BorderLayout());
        heading.add(WorkspaceTheme.label("LIBRARY", 11, WorkspaceTheme.MUTED), BorderLayout.WEST);
        JButton add = new JButton("New folder");
        add.setToolTipText("New folder in the current location");
        add.setIcon(new WorkspaceIcon("folder", 16, WorkspaceTheme.ACCENT));
        add.getAccessibleContext().setAccessibleName("New folder");
        add.addActionListener(e -> create());
        JButton options = new JButton("…");
        options.setToolTipText("Folder actions");
        options.getAccessibleContext().setAccessibleName("Folder actions");
        options.addActionListener(e -> folderMenu(current).show(options, 0, options.getHeight()));
        JPanel controls = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        controls.add(options);
        heading.add(controls, BorderLayout.EAST);
        JPanel creation = WorkspaceTheme.transparent(new GridLayout(1, 0, 6, 0));
        creation.add(add);
        if (newNote != null) {
            creation.add(newNote);
        }
        JPanel navigation = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        back.setMargin(new Insets(3, 8, 3, 8));
        back.setToolTipText("Back to parent folder");
        back.getAccessibleContext().setAccessibleName("Back to parent folder");
        back.addActionListener(e -> openFolder(session.parentFolder(current)));
        location.setFont(location.getFont().deriveFont(Font.BOLD));
        JPanel address = WorkspaceTheme.transparent(new BorderLayout(0, 3));
        location.getAccessibleContext().setAccessibleName("Current folder");
        path.getAccessibleContext().setAccessibleName("Current folder path");
        address.add(location, BorderLayout.NORTH);
        address.add(path, BorderLayout.SOUTH);
        navigation.add(back, BorderLayout.WEST);
        navigation.add(address, BorderLayout.CENTER);
        top.add(heading, BorderLayout.NORTH);
        top.add(creation, BorderLayout.CENTER);
        top.add(navigation, BorderLayout.SOUTH);
        list.setFixedCellHeight(34);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.getAccessibleContext().setAccessibleName("Note folders");
        list.setToolTipText("Click a folder to open it, or select it and press Enter");
        list.setCellRenderer(
                new DefaultListCellRenderer() {
                    @Override
                    public Component getListCellRendererComponent(
                            JList<?> l, Object value, int i, boolean select, boolean focus) {
                        super.getListCellRendererComponent(
                                l, session.folderName((String) value), i, select, focus);
                        setIcon(new WorkspaceIcon("folder", 18, WorkspaceTheme.ACCENT));
                        setToolTipText(session.folderPath((String) value));
                        setIconTextGap(8);
                        setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
                        return this;
                    }
                });
        list.addMouseListener(
                new MouseAdapter() {
                    @Override
                    public void mousePressed(MouseEvent event) {
                        showContextMenu(event);
                    }

                    @Override
                    public void mouseReleased(MouseEvent event) {
                        showContextMenu(event);
                    }

                    private void showContextMenu(MouseEvent event) {
                        if (!event.isPopupTrigger()) {
                            return;
                        }
                        int index = list.locationToIndex(event.getPoint());
                        if (index < 0
                                || !list.getCellBounds(index, index).contains(event.getPoint())) {
                            return;
                        }
                        list.setSelectedIndex(index);
                        folderMenu(model.get(index)).show(list, event.getX(), event.getY());
                    }

                    @Override
                    public void mouseClicked(MouseEvent event) {
                        int index = list.locationToIndex(event.getPoint());
                        // Navigate on release, after Swing has finished selecting the clicked row.
                        // Ignore the second click of a double-click so it cannot enter a child at
                        // the same position.
                        if (SwingUtilities.isLeftMouseButton(event)
                                && event.getClickCount() == 1
                                && index >= 0
                                && list.getCellBounds(index, index).contains(event.getPoint())) {
                            openFolder(model.get(index));
                        }
                    }
                });
        list.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "openFolder");
        list.getActionMap()
                .put(
                        "openFolder",
                        new AbstractAction() {
                            @Override
                            public void actionPerformed(ActionEvent event) {
                                if (list.getSelectedValue() != null) {
                                    openFolder(list.getSelectedValue());
                                }
                            }
                        });
        list.setDropMode(DropMode.ON);
        list.setTransferHandler(
                new FolderTransferHandler(
                        list,
                        session,
                        mayLeave,
                        () -> {
                            rebuild(null);
                            moved.run();
                        },
                        message -> JOptionPane.showMessageDialog(NoteFolders.this, message)));
        if (!GraphicsEnvironment.isHeadless()) {
            list.setDragEnabled(true);
        }
        list.setVisibleRowCount(0);
        JPanel entries = new LibraryContents();
        entries.setBackground(WorkspaceTheme.SURFACE);
        entries.add(list, BorderLayout.NORTH);
        if (notes != null) {
            notes.setVisibleRowCount(0);
            entries.add(notes, BorderLayout.CENTER);
            notes.getModel().addListDataListener(new javax.swing.event.ListDataListener() {
                public void intervalAdded(javax.swing.event.ListDataEvent event) { updateEmpty(); }
                public void intervalRemoved(javax.swing.event.ListDataEvent event) { updateEmpty(); }
                public void contentsChanged(javax.swing.event.ListDataEvent event) { updateEmpty(); }
            });
        }
        JScrollPane scroll = new JScrollPane(entries);
        scroll.getAccessibleContext().setAccessibleName("Folder contents");
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(34);
        JPanel contents = WorkspaceTheme.transparent(new BorderLayout());
        empty.setHorizontalAlignment(SwingConstants.CENTER);
        contents.add(scroll, BorderLayout.CENTER);
        contents.add(empty, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(contents, BorderLayout.CENTER);
        setPreferredSize(new Dimension(270, 320));
        rebuild(null);
    }
    private static boolean isCustom(String id) {
        return id != null && !FolderController.ALL.equals(id) && !FolderController.INBOX.equals(id);
    }
    JPopupMenu folderMenu(String id) {
        JPopupMenu menu = new JPopupMenu();
        JMenuItem rename = new JMenuItem("Rename folder…");
        rename.setEnabled(isCustom(id));
        rename.addActionListener(event -> rename(id));
        JMenuItem up = new JMenuItem("Move up one level");
        up.setEnabled(isCustom(id) && !FolderController.ALL.equals(session.parentFolder(id)));
        up.addActionListener(event -> {
            try {
                session.moveFolder(id, session.parentFolder(session.parentFolder(id)));
                rebuild(null);
            } catch (IllegalArgumentException | IllegalStateException error) {
                JOptionPane.showMessageDialog(this, error.getMessage());
            }
        });
        JMenuItem remove = new JMenuItem("Delete folder…");
        remove.setEnabled(isCustom(id));
        remove.addActionListener(event -> delete(id));
        menu.add(rename);
        menu.add(up);
        menu.addSeparator();
        menu.add(remove);
        return menu;
    }
    private void openFolder(String id) {
        if (!current.equals(id) && !mayLeave.getAsBoolean()) {
            list.clearSelection();
            return;
        }
        current = id;
        rebuild(null);
    }
    private void create() {
        String name =
                JOptionPane.showInputDialog(
                        this, "Folder name", "New folder", JOptionPane.PLAIN_MESSAGE);
        if (name == null) {
            return;
        }
        try {
            String parent = FolderController.INBOX.equals(current) ? FolderController.ALL : current;
            String id = session.createFolder(parent, name);
            current = parent;
            rebuild(id);
        } catch (IllegalArgumentException | IllegalStateException error) {
            JOptionPane.showMessageDialog(this, error.getMessage());
        }
    }
    private void rename(String id) {
        if (!isCustom(id)) {
            return;
        }
        String name = JOptionPane.showInputDialog(this, "New folder name", session.folderName(id));
        if (name == null) {
            return;
        }
        try {
            session.renameFolder(id, name);
            rebuild(id.equals(current) ? null : id);
        } catch (IllegalArgumentException | IllegalStateException error) {
            JOptionPane.showMessageDialog(this, error.getMessage());
        }
    }
    private void delete(String id) {
        if (!isCustom(id)) {
            return;
        }
        if (JOptionPane.showConfirmDialog(
                        this,
                        "Delete folder \""
                                + session.folderName(id)
                                + "\" and all its subfolders?\n"
                                + "Their notes will move to Unfiled. No notes will be deleted.",
                        "Delete folder",
                        JOptionPane.OK_CANCEL_OPTION)
                != JOptionPane.OK_OPTION) {
            return; }
        try {
            String parent = session.parentFolder(id);
            session.deleteFolder(id);
            if (id.equals(current)) {
                current = parent;
            }
            rebuild(null);
        } catch (IllegalArgumentException | IllegalStateException error) {
            JOptionPane.showMessageDialog(this, error.getMessage());
        }
    }
    private void rebuild(String selection) {
        model.clear();
        if (!FolderController.INBOX.equals(current)) {
            session.children(current).forEach(model::addElement);
        }
        if (selection != null) {
            list.setSelectedValue(selection, true);
        }
        location.setText(
                FolderController.ALL.equals(current) ? "Notes" : session.folderName(current));
        location.setToolTipText(session.folderPath(current));
        String fullPath = FolderController.ALL.equals(current) ? "Notes"
                : "Notes / " + session.folderPath(current);
        path.setText(fullPath);
        path.setToolTipText(fullPath);
        back.setEnabled(!FolderController.ALL.equals(current));
        updateEmpty();
        selected.accept(current);
    }
    private void updateEmpty() {
        empty.setText(notes == null ? "No subfolders" : "This folder is empty");
        empty.setVisible(model.isEmpty() && (notes == null || notes.getModel().getSize() == 0));
        revalidate();
        repaint();
    }

    private static final class LibraryContents extends JPanel implements Scrollable {
        LibraryContents() { super(new BorderLayout()); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 34; }
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(34, visible.height - 34);
        }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height;
        }
    }
}
