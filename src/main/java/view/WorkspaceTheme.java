package view;

import com.formdev.flatlaf.FlatLightLaf;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

/** Shared presentation tokens. No domain or persistence behavior. */
public final class WorkspaceTheme {
    public static final Color BG = new Color(246, 248, 253);
    public static final Color SURFACE = Color.WHITE;
    public static final Color INK = new Color(28, 44, 70);
    public static final Color MUTED = new Color(108, 124, 148);
    public static final Color ACCENT = new Color(49, 100, 205);
    public static final Color TINT = new Color(232, 240, 255);
    public static final Color LINE = new Color(218, 228, 242);
    private WorkspaceTheme() { }

    public static void install() {
        FlatLightLaf.setup();
        UIManager.put("defaultFont", new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        UIManager.put("Panel.background", BG);
        UIManager.put("SplitPane.background", BG);
        UIManager.put("TextField.foreground", INK);
        UIManager.put("TextArea.foreground", INK);
        UIManager.put("List.foreground", INK);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Component.arc", 14);
        UIManager.put("Button.arc", 14);
        UIManager.put("TextComponent.arc", 12);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Component.borderColor", LINE);
        UIManager.put("Button.background", SURFACE);
        UIManager.put("Button.foreground", INK);
        UIManager.put("Button.margin", new Insets(9, 15, 9, 15));
        UIManager.put("TextField.margin", new Insets(9, 12, 9, 12));
        UIManager.put("List.selectionBackground", TINT);
        UIManager.put("List.selectionForeground", INK);
        UIManager.put("List.selectionInactiveBackground", TINT);
        UIManager.put("List.selectionInactiveForeground", INK);
        UIManager.put("ToggleButton.selectedBackground", TINT);
        UIManager.put("ToggleButton.selectedForeground", ACCENT);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollPane.border", BorderFactory.createLineBorder(LINE));
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("OptionPane.foreground", INK);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("OptionPane.messageFont", new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        UIManager.put("OptionPane.buttonFont", new Font(Font.SANS_SERIF, Font.BOLD, 12));
        UIManager.put("OptionPane.border", BorderFactory.createEmptyBorder(18, 22, 16, 22));
        UIManager.put("OptionPane.padding", new Insets(18, 22, 16, 22));
        UIManager.put("OptionPane.messageAreaBorder", BorderFactory.createEmptyBorder());
        UIManager.put("OptionPane.buttonAreaBorder", BorderFactory.createEmptyBorder(16, 0, 0, 0));
        UIManager.put("OptionPane.sameSizeButtons", Boolean.TRUE);
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", Color.WHITE);
        UIManager.put("Button.default.hoverBackground", ACCENT.darker());
        UIManager.put("Button.default.pressedBackground", ACCENT.darker().darker());
        UIManager.put("Button.default.focusedBackground", ACCENT);
        UIManager.put("Button.default.focusedForeground", Color.WHITE);
        UIManager.put("CheckBox.foreground", INK);
        UIManager.put("RadioButton.foreground", INK);
        UIManager.put("ComboBox.background", SURFACE);
        UIManager.put("ComboBox.foreground", INK);
        UIManager.put("List.background", SURFACE);
        UIManager.put("TextField.background", SURFACE);
        UIManager.put("TextArea.background", SURFACE);
        UIManager.put("Separator.foreground", LINE);
    }

    /** Gives custom dialogs the same page background and spacing as the workspace. */
    public static void styleDialog(javax.swing.JDialog dialog) {
        if (dialog == null) {
            return;
        }
        if (dialog.getContentPane() instanceof javax.swing.JComponent) {
            ((javax.swing.JComponent) dialog.getContentPane()).setBackground(BG);
        }
        dialog.getRootPane().setBorder(BorderFactory.createEmptyBorder());
    }

    public static JLabel label(String text, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font(Font.SANS_SERIF, size >= 20 ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }

    public static JButton primary(String text) {
        JButton button = new JButton(text);
        primary(button);
        return button;
    }

    public static void primary(AbstractButton button) {
        button.setBackground(ACCENT);
        button.setForeground(Color.WHITE);
    }

    public static JPanel transparent(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    static JPanel roundedCard(JPanel content) {
        return new RoundedCard(content);
    }

    private static final class RoundedCard extends JPanel {
        private RoundedCard(JPanel content) {
            super(new BorderLayout());
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
            add(content, BorderLayout.NORTH);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D canvas = (Graphics2D) graphics.create();
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D outline =
                    new RoundRectangle2D.Float(
                            0.5f, 0.5f, getWidth() - 1f, getHeight() - 1f, 16, 16);
            canvas.setColor(SURFACE);
            canvas.fill(outline);
            canvas.setColor(LINE);
            canvas.draw(outline);
            canvas.dispose();
        }
    }

}
