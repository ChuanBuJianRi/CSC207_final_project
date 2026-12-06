package view;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import use_case.agent.AgentImage;

/** Decodes bounded local images and strips file metadata before sending. */
final class ChatImages {
    private ChatImages() { }

    static AgentImage read(File file) throws IOException {
        if (!file.isFile() || file.length() > 10L * 1024 * 1024) {
            throw new IllegalArgumentException("Choose a PNG or JPEG file smaller than 10 MB.");
        }
        try (ImageInputStream stream = ImageIO.createImageInputStream(file)) {
            Iterator<ImageReader> readers = stream == null ? java.util.Collections.emptyIterator()
                    : ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Choose a PNG or JPEG image.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                String format = reader.getFormatName();
                if (!"png".equalsIgnoreCase(format) && !"jpeg".equalsIgnoreCase(format)) {
                    throw new IllegalArgumentException("Choose a PNG or JPEG image.");
                }
                checkDimensions(reader.getWidth(0), reader.getHeight(0));
                return encode(reader.read(0), file.getName());
            } finally { reader.dispose(); }
        }
    }

    static AgentImage encode(Image image, String name) throws IOException {
        checkDimensions(image.getWidth(null), image.getHeight(null));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        for (int bound : new int[]{2048, 1536, 1024}) {
            bytes.reset();
            ImageIO.write(scale(image, bound, bound), "png", bytes);
            if (bytes.size() <= AgentImage.MAX_TOTAL_BYTES) {
                break;
            }
        }
        return new AgentImage(name, "image/png", bytes.toByteArray());
    }

    static BufferedImage thumbnail(AgentImage image, int width, int height) {
        try {
            BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(image.getBytes()));
            return decoded == null ? null : scale(decoded, width, height);
        } catch (IOException exception) { return null; }
    }

    static BufferedImage scale(Image image, int maxWidth, int maxHeight) {
        double factor = Math.min(1, Math.min((double) maxWidth / image.getWidth(null),
                (double) maxHeight / image.getHeight(null)));
        int width = Math.max(1, (int) Math.round(image.getWidth(null) * factor));
        int height = Math.max(1, (int) Math.round(image.getHeight(null) * factor));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(image, 0, 0, width, height, null);
        graphics.dispose();
        return result;
    }

    private static void checkDimensions(int width, int height) {
        if (width <= 0 || height <= 0 || (long) width * height > 32_000_000) {
            throw new IllegalArgumentException(
                    "Choose an image with fewer than 32 million pixels.");
        }
    }
}
