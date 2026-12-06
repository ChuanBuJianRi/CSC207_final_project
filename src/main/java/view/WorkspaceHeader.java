package view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.Timer;

/** Compact calendar and workspace identity, independent of profile persistence. */
final class WorkspaceHeader extends JPanel {
    private final JLabel title = WorkspaceTheme.label("My workspace", 22, WorkspaceTheme.INK);
    private final JLabel month = WorkspaceTheme.label("", 10, Color.WHITE);
    private final JLabel day = WorkspaceTheme.label("", 26, WorkspaceTheme.INK);
    private final JLabel date = WorkspaceTheme.label("", 12, WorkspaceTheme.MUTED);
    private final JLabel clock = WorkspaceTheme.label("", 13, WorkspaceTheme.ACCENT);
    private final Timer timer = new Timer(1000, event -> updateTime());

    WorkspaceHeader(JComponent utilities) {
        super(new BorderLayout(20, 0));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(18, 24, 16, 24));
        JPanel calendar = calendar();
        month.setFont(month.getFont().deriveFont(Font.BOLD));
        day.setFont(day.getFont().deriveFont(Font.BOLD));
        month.setHorizontalAlignment(SwingConstants.CENTER);
        day.setHorizontalAlignment(SwingConstants.CENTER);
        month.setPreferredSize(new Dimension(60, 23));
        day.setBorder(BorderFactory.createEmptyBorder(0, 0, 3, 0));
        calendar.add(month, BorderLayout.NORTH);
        calendar.add(day, BorderLayout.CENTER);
        JPanel identity = WorkspaceTheme.transparent(new BorderLayout(14, 0));
        JPanel text = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 3));
        text.setBorder(BorderFactory.createEmptyBorder(3, 0, 3, 0));
        text.add(title);
        text.add(date);
        identity.add(calendar, BorderLayout.WEST);
        identity.add(text, BorderLayout.CENTER);
        JPanel right = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        JPanel time = rounded(WorkspaceTheme.TINT);
        time.setLayout(new BorderLayout());
        time.setBorder(BorderFactory.createEmptyBorder(9, 12, 9, 12));
        clock.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
        clock.setToolTipText("Local time");
        time.add(clock);
        right.add(time);
        right.add(utilities);
        add(identity, BorderLayout.CENTER);
        add(right, BorderLayout.EAST);
        updateTime();
    }
    void setDisplayName(String name) {
        title.setText(name == null || name.isBlank() ? "My workspace" : "Hello, " + name);
        title.setToolTipText(title.getText());
    }
    private void updateTime() {
        LocalDateTime now = LocalDateTime.now();
        month.setText(
                now.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH))
                        .toUpperCase(Locale.ENGLISH));
        day.setText(now.format(DateTimeFormatter.ofPattern("dd")));
        date.setText(now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH)));
        clock.setText(now.format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    @Override
    public void addNotify() {
        super.addNotify();
        updateTime();
        timer.start();
    }

    @Override
    public void removeNotify() {
        timer.stop();
        super.removeNotify();
    }

    private static JPanel calendar() {
        JPanel panel = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Shape outline = new java.awt.geom.RoundRectangle2D.Double(
                        0.5, 0.5, getWidth() - 1, getHeight() - 1, 12, 12);
                g.setColor(Color.WHITE);
                g.fill(outline);
                Shape originalClip = g.getClip();
                g.clip(outline);
                g.setColor(WorkspaceTheme.ACCENT);
                g.fillRect(0, 0, getWidth(), 23);
                g.setClip(originalClip);
                g.setColor(WorkspaceTheme.LINE);
                g.draw(outline);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setPreferredSize(new Dimension(60, 64));
        return panel;
    }
    private static JPanel rounded(Color color) {
        JPanel panel =
                new JPanel() {
                    @Override
                    protected void paintComponent(Graphics graphics) {
                        super.paintComponent(graphics);
                        Graphics2D g = (Graphics2D) graphics.create();
                        g.setRenderingHint(
                                RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g.setColor(color);
                        g.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                        g.dispose();
                    }
                };
        panel.setOpaque(false);
        return panel;
    }
}
