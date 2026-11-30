package view;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownRendererTest {
    @Test
    void rendersInlineMathAsAnImage() {
        String html = MarkdownRenderer.toHtml("Euler: $e^{i\\pi}+1=0$");

        assertTrue(html.contains("<img"));
        assertTrue(html.contains("src=\"file:"));
        assertTrue(html.contains("align=\"absmiddle\""));
        assertTrue(html.contains("alt=\"e^{i\\pi}+1=0\""));
        assertFalse(html.contains("$e^{i\\pi}"));
    }

    @Test
    void rendersDisplayMathCentered() {
        String html = MarkdownRenderer.toHtml("$$\\frac{1}{2}$$");

        assertTrue(html.contains("align='center'"));
        assertTrue(html.contains("<img"));
    }

    @Test
    void doesNotTreatCodeSpansAsMath() {
        String html = MarkdownRenderer.toHtml("`$x$` and $y$");

        assertTrue(html.contains("$x$"));
        assertTrue(html.contains("<img"));
        assertTrue(html.contains("alt=\"y\""));
    }

    @Test
    void doesNotTreatFencedCodeAsMath() {
        String html = MarkdownRenderer.toHtml("```\n$x$\n```");

        assertTrue(html.contains("$x$"));
        assertFalse(html.contains("<img"));
    }

    @Test
    void leavesEscapedDollarsAlone() {
        String html = MarkdownRenderer.toHtml("It costs \\$5.");

        assertTrue(html.contains("$5"));
        assertFalse(html.contains("<img"));
    }

    @Test
    void fallsBackForInvalidLatex() {
        String html = MarkdownRenderer.toHtml("$\\notarealcommand$");

        assertTrue(html.contains("notarealcommand"));
    }

    @Test
    void rendersGfmTables() {
        String html = MarkdownRenderer.toHtml(
                "| Name | Value |\n| --- | --- |\n| Alpha | 1 |");

        assertTrue(html.contains("<table"));
        assertTrue(html.contains("border=\"1\""));
        assertTrue(html.contains("Alpha"));
        assertTrue(html.contains("1"));
        assertFalse(html.contains("<thead>"));
    }

    @Test
    void rendersStrikethroughAndInsertedText() {
        String html = MarkdownRenderer.toHtml("~~removed~~ and ++added++");

        assertTrue(html.contains("<strike>removed</strike>"));
        assertTrue(html.contains("<u>added</u>"));
        assertFalse(html.contains("~~"));
        assertFalse(html.contains("++"));
    }

    @Test
    void rendersTaskListsAsCheckboxes() {
        String html = MarkdownRenderer.toHtml("- [x] done\n- [ ] todo");

        assertTrue(html.contains("&#9745;"));
        assertTrue(html.contains("&#9744;"));
        assertTrue(html.contains("done"));
        assertTrue(html.contains("todo"));
        assertFalse(html.contains("type=\"checkbox\""));
    }

    @Test
    void rendersAutolinksAndImages() {
        String html = MarkdownRenderer.toHtml(
                "Visit https://example.com and ![alt](https://example.com/x.png)");

        assertTrue(html.contains("<a href=\"https://example.com\">"));
        assertTrue(html.contains("<img src=\"https://example.com/x.png\""));
        assertTrue(html.contains("alt=\"alt\""));
    }

    @Test
    void rendersFootnotes() {
        String html = MarkdownRenderer.toHtml("Text[^1]\n\n[^1]: A footnote.");

        assertTrue(html.contains("footnote"));
        assertTrue(html.contains("A footnote."));
        assertFalse(html.contains("<section"));
    }

    @Test
    void generatedImagesExistOnDisk() {
        String html = MarkdownRenderer.toHtml("$x^2 + y^2 = z^2$");
        Matcher matcher = Pattern.compile("src=\"(file:[^\"]+)\"").matcher(html);

        assertTrue(matcher.find());
        Path image = Path.of(URI.create(matcher.group(1)));
        assertTrue(Files.isRegularFile(image));
    }
}
