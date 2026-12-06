package view;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.Taskbar;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

/** Presentation assets shared by the application shell and desktop integration. */
public final class AppBranding {
    public static final String NAME = "StudyDesk";
    private static final BufferedImage LOGO = loadLogo();

    private AppBranding() { }

    public static ImageIcon icon(int size) {
        return new ImageIcon(scaledLogo(size), NAME);
    }

    public static List<Image> windowIcons() {
        return List.of(scaledLogo(16), scaledLogo(32), scaledLogo(64),
                scaledLogo(128), scaledLogo(256));
    }

    public static void installDesktopIcon() {
        try {
            if (Taskbar.isTaskbarSupported()) {
                Taskbar taskbar = Taskbar.getTaskbar();
                if (taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) {
                    taskbar.setIconImage(scaledLogo(512));
                }
            }
        } catch (UnsupportedOperationException | SecurityException exception) {
            // Desktop integration is optional; the window still has its own icon.
        }
    }

    private static BufferedImage loadLogo() {
        try (InputStream input =
                AppBranding.class.getResourceAsStream("/view/branding/studydesk.png")) {
            if (input == null) {
                throw new IllegalStateException("Missing StudyDesk logo resource");
            }
            BufferedImage image = ImageIO.read(input);
            if (image == null) {
                throw new IllegalStateException("Invalid StudyDesk logo resource");
            }
            return image;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load StudyDesk logo", exception);
        }
    }

    private static BufferedImage scaledLogo(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double scale = (double) size / Math.max(LOGO.getWidth(), LOGO.getHeight());
        int width = Math.max(1, (int) Math.round(LOGO.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(LOGO.getHeight() * scale));
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(LOGO, (size - width) / 2, (size - height) / 2, width, height, null);
        } finally {
            graphics.dispose();
        }
        return image;
    }
}
