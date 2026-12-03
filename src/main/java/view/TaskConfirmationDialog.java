package view;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Insets;
import java.awt.Window;

final class TaskConfirmationDialog extends JDialog {
    enum Choice { CONFIRM, DISCARD, CANCEL }

    private static final int TASK_NAME_WIDTH = 332;
    private static final Color DELETE_COLOR = new Color(171, 51, 56);
    private Choice choice = Choice.CANCEL;

    static Choice askToSave(Component parent) {
        JPanel message = message("Save changes before leaving?", "Discarding will remove your unsaved edits.");
        JButton save = WorkspaceTheme.primary("Save");
        return new TaskConfirmationDialog(parent, "Task details", message, save, true).showConfirmation();
    }

    static boolean askToDelete(Component parent, String taskTitle) {
        JPanel message = message("Delete this task?", "This action can’t be undone.");
        JTextArea title = new JTextArea(taskTitle);
        title.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        title.setForeground(WorkspaceTheme.INK);
        title.setBackground(WorkspaceTheme.SURFACE);
        title.setWrapStyleWord(true);
        title.setLineWrap(true);
        title.setEditable(false);
        title.setFocusable(false);
        title.setMargin(new Insets(0, 0, 0, 0));
        title.setCaretPosition(0);
        title.setSize(TASK_NAME_WIDTH, Short.MAX_VALUE);
        int maxTitleHeight = title.getFontMetrics(title.getFont()).getHeight() * 3;
        JScrollPane taskName = new JScrollPane(title);
        taskName.setBorder(BorderFactory.createEmptyBorder());
        taskName.setPreferredSize(new Dimension(TASK_NAME_WIDTH,
                Math.min(maxTitleHeight, title.getPreferredSize().height)));
        taskName.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        message.add(taskName, BorderLayout.CENTER);

        JButton delete = new JButton("Delete");
        delete.setBackground(DELETE_COLOR);
        delete.setForeground(Color.WHITE);
        return new TaskConfirmationDialog(parent, "Delete task", message, delete, false).showConfirmation()
                == Choice.CONFIRM;
    }

    private TaskConfirmationDialog(Component parent, String title, JPanel message, JButton accept, boolean canDiscard) {
        super(SwingUtilities.getWindowAncestor(parent), title, Dialog.ModalityType.DOCUMENT_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(event -> dispose());
        accept.addActionListener(event -> closeWith(Choice.CONFIRM));

        JPanel confirmation = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.TRAILING, 8, 0));
        confirmation.add(cancel);
        confirmation.add(accept);
        JPanel actions = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        if (canDiscard) {
            JButton discard = new JButton("Discard");
            discard.addActionListener(event -> closeWith(Choice.DISCARD));
            actions.add(discard, BorderLayout.WEST);
        }
        actions.add(confirmation, BorderLayout.EAST);

        JPanel body = new JPanel(new BorderLayout(0, 16));
        body.setBackground(WorkspaceTheme.BG);
        body.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        body.add(WorkspaceTheme.roundedCard(message), BorderLayout.CENTER);
        body.add(actions, BorderLayout.SOUTH);
        setContentPane(body);
        WorkspaceTheme.styleDialog(this);
        getRootPane().setDefaultButton(cancel);
        getRootPane().registerKeyboardAction(event -> dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        Window owner = getOwner();
        setLocationRelativeTo(owner == null ? parent : owner);
        SwingUtilities.invokeLater(cancel::requestFocusInWindow);
    }

    private Choice showConfirmation() {
        setVisible(true);
        return choice;
    }

    private void closeWith(Choice value) {
        choice = value;
        dispose();
    }

    private static JPanel message(String heading, String explanation) {
        JPanel message = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        message.add(WorkspaceTheme.label(heading, 22, WorkspaceTheme.INK), BorderLayout.NORTH);
        message.add(WorkspaceTheme.label(explanation, 13, WorkspaceTheme.MUTED), BorderLayout.SOUTH);
        return message;
    }
}
