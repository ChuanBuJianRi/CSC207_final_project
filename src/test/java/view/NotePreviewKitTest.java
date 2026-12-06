package view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import javax.swing.JEditorPane;
import javax.swing.SwingUtilities;
import javax.swing.text.View;
import javax.swing.text.html.ImageView;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotePreviewKitTest {
    @TempDir Path directory;
    @Test void localImageLoadsWithEncodedFilenameAndFitsNarrowPreviewWithoutCropping() throws Exception {
        BufferedImage original = new BufferedImage(1600, 800, BufferedImage.TYPE_INT_RGB);
        Graphics2D originalGraphics = original.createGraphics();
        originalGraphics.setColor(Color.BLUE);
        originalGraphics.fillRect(0, 0, 1600, 800);
        originalGraphics.setColor(Color.RED);
        originalGraphics.fillRect(1200, 0, 400, 800);
        originalGraphics.dispose();
        Path file = directory.resolve("\u684c\u9762\u622a\u56fe [1] space.png");
        ImageIO.write(original, "png", file.toFile());
        SwingUtilities.invokeAndWait(() -> {
            JEditorPane preview = new JEditorPane();
            preview.setEditorKit(new NotePreviewKit());
            preview.setSize(320, 400);
            preview.setText(MarkdownRenderer.toHtml(NoteImages.markup(file.toFile(), "Desktop screenshot")));
            preview.getPreferredSize();
            ImageView image = findImage(preview.getUI().getRootView(preview));
            assertNotNull(image);
            assertEquals(1600, new ImageIcon(image.getImage()).getIconWidth());
            assertTrue(image.getPreferredSpan(View.X_AXIS) <= 320);
            assertEquals(0.5, image.getPreferredSpan(View.Y_AXIS) / image.getPreferredSpan(View.X_AXIS), 0.01);
            BufferedImage rendered = new BufferedImage(320, 200, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = rendered.createGraphics();
            image.paint(graphics, new java.awt.Rectangle(0, 0, 320, 200));
            graphics.dispose();
            assertEquals(Color.BLUE.getRGB(), rendered.getRGB(10, 10));
            assertEquals(Color.RED.getRGB(), rendered.getRGB(280, 10));
            preview.setSize(180, 400);
            assertTrue(image.getPreferredSpan(View.X_AXIS) <= 180);
            assertEquals(0.5, image.getPreferredSpan(View.Y_AXIS) / image.getPreferredSpan(View.X_AXIS), 0.01);
        });
    }
    private static ImageView findImage(View view) {
        if (view instanceof ImageView) {
            return (ImageView) view;
        }
        for (int index = 0; index < view.getViewCount(); index++) {
            ImageView image = findImage(view.getView(index));
            if (image != null) {
                return image;
            }
        }
        return null;
    }
}
