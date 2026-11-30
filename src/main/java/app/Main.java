package app;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", view.AppBranding.NAME);
        SwingUtilities.invokeLater(() -> {
            view.WorkspaceTheme.install();
            try {
                view.AppBranding.installDesktopIcon();
                new AppBuilder().build().setVisible(true);
            } catch (RuntimeException exception) {
                JOptionPane.showMessageDialog(null,
                        "Could not start the application:\n" + exception.getMessage(),
                        view.AppBranding.NAME, JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
