package view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;

import javax.swing.Icon;

/** Small scalable line icons, independent of platform emoji fonts. */
public final class WorkspaceIcon implements Icon {
    private final String kind;
    private final int size;
    private final Color color;
    public WorkspaceIcon(String kind, int size, Color color) {
        this.kind = kind;
        this.size = size;
        this.color = color;
    }
    public int getIconWidth() { return size; }
    public int getIconHeight() { return size; }
    public void paintIcon(Component c, Graphics graphics, int x, int y) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.translate(x, y);
        g.scale(size / 24.0, size / 24.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(color);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (kind) {
            case "calendar":
                g.drawRoundRect(3, 5, 18, 16, 3, 3);
                g.drawLine(3, 10, 21, 10);
                g.drawLine(8, 2, 8, 7);
                g.drawLine(16, 2, 16, 7);
                g.fillRect(7, 13, 3, 3);
                g.fillRect(14, 13, 3, 3);
                break;
            case "sparkles":
                sparkle(g, 9, 13, 7);
                sparkle(g, 19, 5, 3.5);
                sparkle(g, 20, 20, 2.5);
                break;
            case "robot":
                g.drawRoundRect(3, 7, 18, 14, 6, 6);
                g.drawLine(12, 3, 12, 7);
                g.fillOval(10, 1, 4, 4);
                g.fillOval(7, 11, 3, 3);
                g.fillOval(14, 11, 3, 3);
                g.drawLine(9, 17, 15, 17);
                break;
            case "user":
                g.drawOval(8, 3, 8, 8);
                g.drawArc(3, 13, 18, 16, 0, 180);
                break;
            case "folder":
                Path2D p = new Path2D.Double();
                p.moveTo(3, 6);
                p.lineTo(10, 6);
                p.lineTo(12, 9);
                p.lineTo(21, 9);
                p.lineTo(21, 20);
                p.lineTo(3, 20);
                p.closePath();
                g.draw(p);
                break;
            case "notes":
                g.drawRoundRect(5, 3, 15, 19, 3, 3);
                g.drawLine(9, 8, 16, 8);
                g.drawLine(9, 12, 16, 12);
                g.drawLine(9, 16, 14, 16);
                break;
            case "clear": case "sun":
                g.drawOval(7, 7, 10, 10);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    g.draw(
                            new Line2D.Double(
                                    12 + 8 * Math.cos(a),
                                    12 + 8 * Math.sin(a),
                                    12 + 11 * Math.cos(a),
                                    12 + 11 * Math.sin(a)));
                }
                break;
            case "rain":
                g.drawArc(4, 4, 16, 14, 0, 180);
                g.drawLine(4, 11, 20, 11);
                for (int i = 7; i <= 18; i += 5) {
                    g.drawLine(i, 15, i - 2, 20);
                }
                break;
            case "snow":
                g.drawLine(12, 3, 12, 21);
                g.drawLine(4, 7, 20, 17);
                g.drawLine(4, 17, 20, 7);
                g.drawPolyline(new int[]{9, 12, 15}, new int[]{5, 8, 5}, 3);
                g.drawPolyline(new int[]{9, 12, 15}, new int[]{19, 16, 19}, 3);
                break;
            case "storm":
                g.drawPolygon(new int[]{14, 5, 11, 9, 20, 14}, new int[]{2, 13, 13, 22, 9, 9}, 6);
                break;
            case "unknown":
                g.drawOval(3, 3, 18, 18);
                g.drawArc(9, 7, 6, 6, -90, 215);
                g.drawLine(12, 13, 12, 14);
                g.fillOval(11, 16, 2, 2);
                break;
            case "cloudy": case "cloud":
                g.drawArc(3, 11, 10, 10, 90, 180);
                g.drawArc(7, 6, 11, 12, 0, 180);
                g.drawArc(15, 11, 7, 10, -90, 180);
                g.drawLine(8, 21, 18, 21);
                break;
            case "happy": case "neutral": case "sad":
                g.drawOval(3, 3, 18, 18);
                g.fillOval(7, 8, 2, 2);
                g.fillOval(15, 8, 2, 2);
                if (kind.equals("happy")) {
                    g.drawArc(7, 10, 10, 7, 180, 180);
                } else if (kind.equals("sad")) {
                    g.drawArc(7, 14, 10, 7, 0, 180);
                } else {
                    g.drawLine(8, 16, 16, 16);
                }
                break;
            case "check":
                g.setColor(WorkspaceTheme.ACCENT);
                g.fillRoundRect(2, 2, 20, 20, 7, 7);
                g.setColor(Color.WHITE);
                g.drawLine(7, 12, 10, 15);
                g.drawLine(10, 15, 17, 8);
                break;
            case "todo":
                g.drawRoundRect(3, 3, 18, 18, 5, 5);
                g.drawLine(7, 12, 10, 15);
                g.drawLine(10, 15, 17, 8);
                break;
            case "circle":
                g.drawRoundRect(3, 3, 18, 18, 7, 7);
                break;
            default:
                g.drawLine(5, 12, 19, 12);
                g.drawLine(12, 5, 12, 19);
        }
        g.dispose();
    }
    private static void sparkle(Graphics2D g, double x, double y, double radius) {
        double inset = radius * 0.22;
        Path2D star = new Path2D.Double();
        star.moveTo(x, y - radius);
        star.quadTo(x + inset, y - inset, x + radius, y);
        star.quadTo(x + inset, y + inset, x, y + radius);
        star.quadTo(x - inset, y + inset, x - radius, y);
        star.quadTo(x - inset, y - inset, x, y - radius);
        star.closePath();
        g.fill(star);
    }
}
