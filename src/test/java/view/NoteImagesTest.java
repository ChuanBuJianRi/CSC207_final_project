package view;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

class NoteImagesTest {
    @TempDir Path directory;
    @Test void imagesWithSpacesAndBracketsHaveValidMarkdownAndPreview() throws Exception {
        Path file = directory.resolve("my [diagram].png");
        ImageIO.write(new BufferedImage(20, 12, BufferedImage.TYPE_INT_RGB), "png", file.toFile());
        String markdown = NoteImages.markup(file.toFile(), "My [diagram]");
        assertTrue(markdown.startsWith("![My diagram](<file:"));
        assertTrue(markdown.contains("%20"));
        assertTrue(MarkdownRenderer.toHtml(markdown).contains("<img"));
    }
    @Test void invalidImagesDoNotProduceBrokenImageMarkup() throws Exception {
        Path file = directory.resolve("not-an-image.png");
        Files.writeString(file, "text");
        assertThrows(
                IllegalArgumentException.class, () -> NoteImages.markup(file.toFile(), "test"));
    }
}
