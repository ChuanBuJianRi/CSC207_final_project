package view;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import java.util.function.Consumer;

/** Session-only folder navigation; moves never edit note text or tags. */
final class NoteFolders extends JPanel {
    private final WorkspaceSession session;
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> list = new JList<>(model);
    private final JButton back = new JButton("←");
    private final JLabel location = WorkspaceTheme.label("All notes", 13, WorkspaceTheme.INK);
    private final JLabel path = WorkspaceTheme.label("All notes", 11, WorkspaceTheme.MUTED);
    private final JLabel empty = WorkspaceTheme.label("No subfolders", 12, WorkspaceTheme.MUTED);
    private final Consumer<String> selected;
    private final Runnable moved;
    private String current = WorkspaceSession.ALL;

    NoteFolders(WorkspaceSession session, Consumer<String> selected, Runnable moved) {
        super(new BorderLayout(0, 8));
        this.session = session; this.selected = selected; this.moved = moved;
        setOpaque(false);
        JPanel top = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        JPanel heading = WorkspaceTheme.transparent(new BorderLayout());
        heading.add(WorkspaceTheme.label("FOLDERS", 11, WorkspaceTheme.MUTED), BorderLayout.WEST);
        JButton add = new JButton("+"); add.setToolTipText("New folder in the current location");
        add.getAccessibleContext().setAccessibleName("New folder");
        add.addActionListener(e -> create());
        JButton options = new JButton("…"); options.setToolTipText("Folder actions");
        options.getAccessibleContext().setAccessibleName("Folder actions");
        JPopupMenu menu = new JPopupMenu();
        JMenuItem rename = new JMenuItem("Rename folder…"); rename.addActionListener(e -> rename());
        JMenuItem remove = new JMenuItem("Delete folder…"); remove.addActionListener(e -> delete());
        menu.add(rename); menu.add(remove);
        options.addActionListener(e -> {
            boolean custom = isCustom(actionTarget());
            rename.setEnabled(custom); remove.setEnabled(custom); menu.show(options, 0, options.getHeight());
        });
        JPanel controls = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        controls.add(add); controls.add(options); heading.add(controls, BorderLayout.EAST);
        JPanel navigation = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        back.setMargin(new Insets(3, 8, 3, 8));
        back.setToolTipText("Back to parent folder");
        back.getAccessibleContext().setAccessibleName("Back to parent folder");
        back.addActionListener(e -> openFolder(session.parentFolder(current)));
        location.setFont(location.getFont().deriveFont(Font.BOLD));
        JPanel address = WorkspaceTheme.transparent(new BorderLayout(0, 3));
        location.getAccessibleContext().setAccessibleName("Current folder");
        path.getAccessibleContext().setAccessibleName("Current folder path");
        address.add(location, BorderLayout.NORTH); address.add(path, BorderLayout.SOUTH);
        navigation.add(back, BorderLayout.WEST); navigation.add(address, BorderLayout.CENTER);
        top.add(heading, BorderLayout.NORTH); top.add(navigation, BorderLayout.SOUTH);
        list.setFixedCellHeight(34); list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.getAccessibleContext().setAccessibleName("Note folders");
        list.setToolTipText("Click a folder to open it, or select it and press Enter");
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object value, int i, boolean select, boolean focus) {
                super.getListCellRendererComponent(l, session.folderName((String) value), i, select, focus);
                setIcon(new WorkspaceIcon("folder", 18, WorkspaceTheme.ACCENT));
                setToolTipText(session.folderPath((String) value));
                setIconTextGap(8); setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8)); return this;
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                int index = list.locationToIndex(event.getPoint());
                // Navigate on release, after Swing has finished selecting the clicked row.
                // Ignore the second click of a double-click so it cannot enter a child at the same position.
                if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 1 && index >= 0
                        && list.getCellBounds(index, index).contains(event.getPoint())) openFolder(model.get(index));
            }
        });
        list.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "openFolder");
        list.getActionMap().put("openFolder", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (list.getSelectedValue() != null) openFolder(list.getSelectedValue());
            }
        });
        list.setDropMode(DropMode.ON);
        list.setTransferHandler(new TransferHandler() {
            @Override public boolean canImport(TransferSupport support) {
                if (!support.isDrop() || !support.isDataFlavorSupported(DataFlavor.stringFlavor)) return false;
                int index = ((JList.DropLocation) support.getDropLocation()).getIndex();
                return index >= 0 && index < model.size() && !WorkspaceSession.ALL.equals(model.get(index));
            }
            @Override public boolean importData(TransferSupport support) {
                if (!canImport(support)) return false;
                try {
                    String data = (String) support.getTransferable().getTransferData(DataFlavor.stringFlavor);
                    if (!data.startsWith("desktop-note:")) return false;
                    String folder = model.get(((JList.DropLocation) support.getDropLocation()).getIndex());
                    session.moveNote(data.substring("desktop-note:".length()), folder);
                    moved.run(); return true;
                } catch (Exception error) { return false; }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        JPanel contents = WorkspaceTheme.transparent(new BorderLayout());
        empty.setHorizontalAlignment(SwingConstants.CENTER);
        contents.add(scroll, BorderLayout.CENTER); contents.add(empty, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH); add(contents, BorderLayout.CENTER);
        add(WorkspaceTheme.label("Folders are session-only", 10, WorkspaceTheme.MUTED), BorderLayout.SOUTH);
        setPreferredSize(new Dimension(225, 225)); rebuild(null);
    }
    private static boolean isCustom(String id) {
        return id != null && !WorkspaceSession.ALL.equals(id) && !WorkspaceSession.INBOX.equals(id);
    }
    private String actionTarget() { return list.getSelectedValue() == null ? current : list.getSelectedValue(); }
    private void openFolder(String id) {
        current = id;
        rebuild(null);
    }
    private void create() {
        String name = JOptionPane.showInputDialog(this, "Folder name", "New folder", JOptionPane.PLAIN_MESSAGE);
        if (name == null) return;
        try {
            String parent = WorkspaceSession.INBOX.equals(current) ? WorkspaceSession.ALL : current;
            String id = session.createFolder(parent, name);
            current = parent; rebuild(id);
        } catch (IllegalArgumentException error) { JOptionPane.showMessageDialog(this, error.getMessage()); }
    }
    private void rename() {
        String id = actionTarget();
        if (!isCustom(id)) return;
        String name = JOptionPane.showInputDialog(this, "New folder name", session.folderName(id));
        if (name == null) return;
        try { session.renameFolder(id, name); rebuild(id.equals(current) ? null : id); }
        catch (IllegalArgumentException error) { JOptionPane.showMessageDialog(this, error.getMessage()); }
    }
    private void delete() {
        String id = actionTarget();
        if (!isCustom(id)) return;
        if (JOptionPane.showConfirmDialog(this, "Delete folder \"" + session.folderName(id)
                + "\" and all its subfolders?\nTheir notes will move to Unfiled. No notes will be deleted.",
                "Delete folder", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        if (id.equals(current)) current = session.parentFolder(id);
        session.deleteFolder(id); rebuild(null);
    }
    private void rebuild(String selection) {
        model.clear();
        if (WorkspaceSession.ALL.equals(current)) {
            model.addElement(WorkspaceSession.ALL); model.addElement(WorkspaceSession.INBOX);
            session.children(WorkspaceSession.ALL).forEach(model::addElement);
        } else if (isCustom(current)) session.children(current).forEach(model::addElement);
        if (selection != null) list.setSelectedValue(selection, true);
        else if (!isCustom(current)) list.setSelectedValue(current, true);
        location.setText(session.folderName(current));
        location.setToolTipText(session.folderPath(current));
        String fullPath = WorkspaceSession.ALL.equals(current) ? WorkspaceSession.ALL
                : WorkspaceSession.ALL + " / " + session.folderPath(current);
        path.setText(fullPath); path.setToolTipText(fullPath);
        back.setEnabled(!WorkspaceSession.ALL.equals(current));
        empty.setVisible(model.isEmpty());
        selected.accept(current);
    }
}
