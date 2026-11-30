package view;

import interface_adapter.notes.FolderController;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.TransferHandler;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Translates library drag/drop gestures into folder controller operations. */
final class FolderTransferHandler extends TransferHandler {
    private static final String FOLDER = "desktop-folder:";
    private static final String NOTE = "desktop-note:";
    private final JList<String> list;
    private final FolderController controller;
    private final BooleanSupplier leaveNote;
    private final Runnable changed;
    private final Consumer<String> error;

    FolderTransferHandler(JList<String> list, FolderController controller, BooleanSupplier leaveNote,
                          Runnable changed, Consumer<String> error) {
        this.list = list;
        this.controller = controller;
        this.leaveNote = leaveNote;
        this.changed = changed;
        this.error = error;
    }
    @Override protected Transferable createTransferable(JComponent component) {
        String id = list.getSelectedValue();
        return id == null ? null : new StringSelection(FOLDER + id);
    }
    @Override public int getSourceActions(JComponent component) { return MOVE; }
    @Override public boolean canImport(TransferSupport support) {
        if (!support.isDrop() || !support.isDataFlavorSupported(DataFlavor.stringFlavor)) {
            return false;
        }
        int index = ((JList.DropLocation) support.getDropLocation()).getIndex();
        if (index < 0 || index >= list.getModel().getSize()) {
            return false;
        }
        try {
            return accepts((String) support.getTransferable().getTransferData(DataFlavor.stringFlavor),
                    list.getModel().getElementAt(index));
        } catch (Exception exception) { return false; }
    }
    boolean accepts(String data, String destination) {
        if (!controller.folders().contains(destination) || FolderController.INBOX.equals(destination)) {
            return false;
        }
        if (data.startsWith(FOLDER)) {
            try {
                controller.validateMove(data.substring(FOLDER.length()), destination);
                return true;
            } catch (IllegalArgumentException | IllegalStateException exception) { return false; }
        }
        return data.startsWith(NOTE) && data.length() > NOTE.length();
    }
    @Override public boolean importData(TransferSupport support) {
        if (!canImport(support)) {
            return false;
        }
        try {
            String data = (String) support.getTransferable().getTransferData(DataFlavor.stringFlavor);
            int index = ((JList.DropLocation) support.getDropLocation()).getIndex();
            String destination = list.getModel().getElementAt(index);
            return move(data, destination);
        } catch (Exception exception) {
            error.accept(exception.getMessage());
            return false;
        }
    }
    boolean move(String data, String destination) {
        if (!accepts(data, destination)) {
            return false;
        }
        if (data.startsWith(FOLDER)) {
            controller.moveFolder(data.substring(FOLDER.length()), destination);
        } else {
            if (!leaveNote.getAsBoolean()) {
                return false;
            }
            controller.moveNote(data.substring(NOTE.length()),
                    FolderController.ALL.equals(destination) ? FolderController.INBOX : destination);
        }
        changed.run();
        return true;
    }
}
