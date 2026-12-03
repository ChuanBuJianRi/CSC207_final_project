package view;

import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import javax.swing.JDialog;

/** A roomy default that still fits the available display, including laptop screens. */
final class ChatWindowSize {
    private ChatWindowSize() { }
    static void apply(JDialog dialog, int width, int height) {
        Rectangle screen = dialog.getGraphicsConfiguration().getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(dialog.getGraphicsConfiguration());
        int availableWidth = Math.max(1, screen.width - insets.left - insets.right - 40);
        int availableHeight = Math.max(1, screen.height - insets.top - insets.bottom - 40);
        dialog.setSize(Math.min(width, availableWidth), Math.min(height, availableHeight));
        dialog.setMinimumSize(new Dimension(Math.min(760, availableWidth), Math.min(620, availableHeight)));
    }
}
