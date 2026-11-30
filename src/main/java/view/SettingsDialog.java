package view;

import interface_adapter.settings.SettingsController;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;

/**
 * Lets the user enter the model API key and base URL without editing files.
 */
public final class SettingsDialog extends JDialog {
    private static final Color MUTED = new Color(100, 116, 139);

    final JPasswordField apiKeyField = new JPasswordField(34);
    final JTextField baseUrlField = new JTextField(34);
    final JCheckBox showKey = new JCheckBox("Show key");
    final JButton saveButton = new JButton("Save");
    final JButton cancelButton = new JButton("Cancel");
    private final char hiddenEcho;

    public SettingsDialog(Window owner, SettingsController controller) {
        super(owner, "API settings", ModalityType.APPLICATION_MODAL);
        this.hiddenEcho = apiKeyField.getEchoChar();
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        WorkspaceTheme.styleDialog(this);
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(WorkspaceTheme.SURFACE);
        root.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(WorkspaceTheme.LINE),
                BorderFactory.createEmptyBorder(16, 18, 14, 18)));

        JLabel title = WorkspaceTheme.label("Model API settings", 17, WorkspaceTheme.INK);
        root.add(title, BorderLayout.NORTH);
        root.add(buildForm(), BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.SOUTH);

        apiKeyField.setText(controller.getApiKey());
        baseUrlField.setText(controller.getBaseUrl());
        apiKeyField.getAccessibleContext().setAccessibleName("API key");
        baseUrlField.getAccessibleContext().setAccessibleName("Base URL");

        showKey.setOpaque(false);
        showKey.setForeground(WorkspaceTheme.INK);
        showKey.addActionListener(event -> apiKeyField.setEchoChar(
                showKey.isSelected() ? (char) 0 : hiddenEcho));
        WorkspaceTheme.primary(saveButton);
        saveButton.addActionListener(event -> save(controller));
        cancelButton.addActionListener(event -> dispose());
        getRootPane().setDefaultButton(saveButton);

        setContentPane(root);
        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(4, 2, 4, 2);
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1.0;
        constraints.gridx = 0;

        constraints.gridy = 0;
        form.add(label("API key"), constraints);
        constraints.gridy = 1;
        form.add(apiKeyField, constraints);
        constraints.gridy = 2;
        form.add(showKey, constraints);
        constraints.gridy = 3;
        form.add(label("Base URL"), constraints);
        constraints.gridy = 4;
        form.add(baseUrlField, constraints);

        JLabel hint = new JLabel("Stored locally in data/settings.properties "
                + "(gitignored).");
        hint.setForeground(MUTED);
        hint.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        constraints.gridy = 5;
        constraints.insets = new Insets(10, 2, 0, 2);
        form.add(hint, constraints);

        JLabel baseHint = new JLabel("For a proxy or DeepSeek-compatible gateway, "
                + "use its base URL.");
        baseHint.setForeground(MUTED);
        baseHint.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        constraints.gridy = 6;
        constraints.insets = new Insets(2, 2, 0, 2);
        form.add(baseHint, constraints);
        return form;
    }

    private JPanel buildButtons() {
        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.add(cancelButton);
        buttons.add(saveButton);
        return buttons;
    }

    private void save(SettingsController controller) {
        try {
            controller.save(new String(apiKeyField.getPassword()), baseUrlField.getText());
            dispose();
        } catch (RuntimeException exception) {
            JOptionPane.showMessageDialog(this,
                    "Could not save the API settings:\n" + exception.getMessage(),
                    "API settings", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        return label;
    }
}
