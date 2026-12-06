package view;

import entity.Event;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.LocalDate;
import java.util.List;
import javax.swing.JButton;

/** Compact month cell: real to-do titles, a count, and full details on hover. */
final class CalendarDayButton extends JButton {
    private final LocalDate date;
    private final List<Event> items;

    CalendarDayButton(LocalDate date, List<Event> items) {
        this.date = date;
        this.items = List.copyOf(items);
        setMargin(new java.awt.Insets(3, 3, 3, 3));
        setHorizontalAlignment(LEFT);
        StringBuilder tip = new StringBuilder("<html>").append(date);
        for (Event item : items) {
            tip.append("<br>").append(item.isCompleted() ? "✓ " : "")
                    .append(item.isDateOnly() ? "Date only" : item.getDateTime().toLocalTime())
                    .append(" · ").append(escape(item.getTitle()));
        }
        setToolTipText(tip.append("</html>").toString());
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D canvas = (Graphics2D) graphics.create();
        canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        boolean active = Color.WHITE.equals(getForeground());
        canvas.setColor(getForeground());
        canvas.setFont(getFont().deriveFont(Font.BOLD, 13f));
        canvas.drawString(Integer.toString(date.getDayOfMonth()), 8, 18);
        if (!items.isEmpty()) {
            canvas.setFont(getFont().deriveFont(Font.PLAIN, 10f));
            String count = Integer.toString(items.size());
            canvas.drawString(count, Math.max(30, getWidth() - canvas.getFontMetrics().stringWidth(count) - 8), 18);
            int availableLines = Math.max(0, (getHeight() - 24) / 15);
            int visible = Math.min(items.size(), availableLines);
            if (visible < items.size() && visible > 1) {
                visible--;
            }
            for (int index = 0; index < visible; index++) {
                Event item = items.get(index);
                canvas.setColor(
                        active
                                ? Color.WHITE
                                : item.isCompleted()
                                        ? WorkspaceTheme.MUTED
                                        : WorkspaceTheme.ACCENT);
                String text = (item.isCompleted() ? "✓ " : "") + item.getTitle();
                canvas.drawString(fit(text, canvas.getFontMetrics(), getWidth() - 14), 7, 35 + index * 15);
            }
            if (visible < items.size() && availableLines > visible) {
                canvas.setColor(active ? Color.WHITE : WorkspaceTheme.MUTED);
                canvas.drawString("+" + (items.size() - visible) + " more", 7, 35 + visible * 15);
            }
        }
        canvas.dispose();
    }

    private static String fit(String value, FontMetrics metrics, int width) {
        if (metrics.stringWidth(value) <= width) {
            return value;
        }
        int end = value.length();
        while (end > 0 && metrics.stringWidth(value.substring(0, end) + "…") > width) {
            end--;
        }
        return value.substring(0, end) + "…";
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
