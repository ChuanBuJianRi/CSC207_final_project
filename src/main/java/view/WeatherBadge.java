package view;

import entity.WeatherReport.ConditionCode;
import interface_adapter.weather.WeatherSummary;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.Timer;
import java.awt.Dimension;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.awt.image.BufferedImage;
import java.awt.event.HierarchyEvent;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Sidebar forecast with bundled looping GIFs; never substitutes sunshine for unavailable data. */
final class WeatherBadge extends JButton {
    private static final Map<ConditionCode, List<ImageIcon>> ICONS = loadIcons();
    private int frame;
    private final Timer animation = new Timer(90, event -> advanceFrame());
    private final Timer refresh;
    private WeatherSummary summary;
    private ConditionCode condition = ConditionCode.UNKNOWN;

    WeatherBadge(Runnable refreshForecast) {
        refresh =
                new Timer(
                        30 * 60 * 1000,
                        event -> {
                            if (summary != null && !summary.isToday()) {
                                showStatus("Updating weather…", "Refreshing today's forecast");
                            }
                            refreshForecast.run();
                        });
        addHierarchyListener(
                event -> {
                    if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                        if (isShowing()) {
                            animation.start();
                        } else {
                            animation.stop();
                        }
                    }
                });
        setOpaque(false);
        setContentAreaFilled(false);
        setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        setVerticalTextPosition(BOTTOM);
        setHorizontalTextPosition(CENTER);
        setIconTextGap(8);
        setPreferredSize(new Dimension(160, 195));
        getAccessibleContext().setAccessibleName("Today's weather. Open forecast");
        showStatus("Set location", "Choose your location in User settings");
    }

    void showForecast(WeatherSummary forecast) {
        if (forecast == null || !forecast.isToday()) {
            showStatus("No forecast today", "Open Weather to check available forecast dates");
            return;
        }
        summary = forecast;
        condition = forecast.conditionCode == null ? ConditionCode.UNKNOWN : forecast.conditionCode;
        frame = 0;
        setIcon(ICONS.get(condition).get(0));
        String location = forecast.location;
        String shortLocation = location.length() > 22 ? location.substring(0, 21) + "…" : location;
        setText(
                "<html><center><b>"
                        + String.format(Locale.ROOT, "%.1f °C", forecast.temperatureC)
                        + "</b><br>"
                        + escape(shortLocation)
                        + "<br><font color='#64748b'>Today's forecast</font></center></html>");
        setToolTipText(location + " · " + forecast.forecastDate + " · " + forecast.conditionText
                + " · daily average forecast");
        getAccessibleContext().setAccessibleDescription(getToolTipText());
    }

    void showStatus(String text, String hint) {
        summary = null;
        condition = ConditionCode.UNKNOWN;
        frame = 0;
        setIcon(ICONS.get(condition).get(0));
        setText(text);
        setToolTipText(hint);
        getAccessibleContext().setAccessibleDescription(hint);
    }

    ConditionCode condition() { return condition; }
    WeatherSummary summary() { return summary; }

    @Override
    public void addNotify() {
        super.addNotify();
        refresh.start();
    }

    @Override
    public void removeNotify() {
        refresh.stop();
        animation.stop();
        super.removeNotify();
    }

    void advanceFrame() {
        List<ImageIcon> frames = ICONS.get(condition);
        frame = (frame + 1) % frames.size();
        setIcon(frames.get(frame));
    }

    private static Map<ConditionCode, List<ImageIcon>> loadIcons() {
        Map<ConditionCode, List<ImageIcon>> icons = new EnumMap<>(ConditionCode.class);
        for (ConditionCode code : ConditionCode.values()) {
            String path = "/view/weather/" + code.name().toLowerCase(Locale.ROOT) + ".gif";
            java.net.URL resource = WeatherBadge.class.getResource(path);
            if (resource == null) {
                throw new IllegalStateException("Missing weather artwork: " + path);
            }
            try (java.io.InputStream stream = resource.openStream();
                    ImageInputStream input = ImageIO.createImageInputStream(stream)) {
                ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
                try {
                    reader.setInput(input);
                    List<ImageIcon> frames = new ArrayList<>();
                    for (int index = 0; index < reader.getNumImages(true); index++) {
                        BufferedImage canvas = new BufferedImage(160, 108, BufferedImage.TYPE_INT_RGB);
                        java.awt.Graphics2D graphics = canvas.createGraphics();
                        org.w3c.dom.Node descriptor = reader.getImageMetadata(index)
                                .getAsTree("javax_imageio_gif_image_1.0").getFirstChild();
                        while (!"ImageDescriptor".equals(descriptor.getNodeName())) {
                            descriptor = descriptor.getNextSibling();
                        }
                        int x =
                                Integer.parseInt(
                                        descriptor
                                                .getAttributes()
                                                .getNamedItem("imageLeftPosition")
                                                .getNodeValue());
                        int y =
                                Integer.parseInt(
                                        descriptor
                                                .getAttributes()
                                                .getNamedItem("imageTopPosition")
                                                .getNodeValue());
                        try {
                            graphics.setColor(new java.awt.Color(237, 243, 253));
                            graphics.fillRect(0, 0, 160, 108);
                            graphics.drawImage(reader.read(index), x, y, null);
                        } finally { graphics.dispose(); }
                        frames.add(new ImageIcon(canvas, code.name()));
                    }
                    icons.put(code, List.copyOf(frames));
                } finally { reader.dispose(); }
            } catch (java.io.IOException exception) {
                throw new IllegalStateException(
                        "Could not load weather artwork: " + path, exception);
            }
        }
        return icons;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
