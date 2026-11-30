package view;

import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.footnotes.FootnotesExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.ins.InsExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.scilab.forge.jlatexmath.TeXConstants;
import org.scilab.forge.jlatexmath.TeXFormula;
import org.scilab.forge.jlatexmath.TeXIcon;

import javax.imageio.ImageIO;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.event.HyperlinkEvent;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders Markdown to HTML and turns LaTeX math spans into images that
 * JEditorPane can display.
 */
public final class MarkdownRenderer {
    private static final List<Extension> EXTENSIONS = List.of(
            TablesExtension.create(),
            StrikethroughExtension.create(),
            TaskListItemsExtension.create(),
            AutolinkExtension.create(),
            FootnotesExtension.create(),
            InsExtension.create());
    private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder()
            .extensions(EXTENSIONS).escapeHtml(true).build();
    private static final Pattern CHECKBOX =
            Pattern.compile("(?i)<input[^>]*type\\s*=\\s*\"?checkbox\"?[^>]*>");
    private static final Path CACHE_DIR =
            Path.of(System.getProperty("java.io.tmpdir"), "desktop-assistant-math");
    private static final Map<String, MathImage> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static final Object RENDER_LOCK = new Object();
    private static final int INLINE_SIZE = 14;
    private static final int DISPLAY_SIZE = 17;
    private static final int SCALE = 2;

    private MarkdownRenderer() {
    }

    public static String toHtml(String markdown) {
        List<Piece> pieces = new ArrayList<>();
        String tokenized = tokenize(markdown == null ? "" : markdown, pieces);
        String html = RENDERER.render(PARSER.parse(tokenized));
        for (Piece piece : pieces) {
            MathImage image = renderMath(piece.expression, piece.display);
            String replacement;
            if (image == null) {
                replacement = "<code>" + escapeHtml(piece.original) + "</code>";
            } else {
                String img = "<img src=\"" + image.url + "\" alt=\""
                        + escapeHtml(piece.expression) + "\" width=\"" + image.width
                        + "\" height=\"" + image.height + "\""
                        + (piece.display ? "" : " align=\"absmiddle\"") + ">";
                replacement = piece.display
                        ? "<div align='center'>" + img + "</div>" : img;
            }
            if (piece.display) {
                String block = "<p>" + piece.token + "</p>";
                if (html.contains(block)) {
                    html = html.replace(block, replacement);
                    continue;
                }
            }
            html = html.replace(piece.token, replacement);
        }
        return forSwing(html);
    }

    /**
     * Adapts the generated HTML to the subset supported by JEditorPane.
     */
    private static String forSwing(String html) {
        String result = html
                .replace("<del>", "<strike>").replace("</del>", "</strike>")
                .replace("<ins>", "<u>").replace("</ins>", "</u>")
                .replace("<thead>", "").replace("</thead>", "")
                .replace("<tbody>", "").replace("</tbody>", "")
                .replaceAll("<section[^>]*>", "").replace("</section>", "")
                .replace("<table>", "<table border=\"1\" cellspacing=\"0\" cellpadding=\"4\">");
        Matcher matcher = CHECKBOX.matcher(result);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            boolean checked = matcher.group().toLowerCase(Locale.ROOT).contains("checked");
            matcher.appendReplacement(buffer, checked ? "&#9745; " : "&#9744; ");
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    /**
     * Opens http(s)/mailto links from rendered Markdown after confirmation.
     */
    public static void installLinkHandler(JEditorPane pane) {
        pane.addHyperlinkListener(event -> {
            if (event.getEventType() != HyperlinkEvent.EventType.ACTIVATED
                    || event.getURL() == null) {
                return;
            }
            String protocol = event.getURL().getProtocol();
            if (!("http".equalsIgnoreCase(protocol)
                    || "https".equalsIgnoreCase(protocol)
                    || "mailto".equalsIgnoreCase(protocol))) {
                return;
            }
            int choice = JOptionPane.showConfirmDialog(pane,
                    "Open this link in your browser?\n" + event.getURL(),
                    "Open link", JOptionPane.YES_NO_OPTION);
            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
            try {
                Desktop.getDesktop().browse(event.getURL().toURI());
            } catch (Exception exception) {
                JOptionPane.showMessageDialog(pane, "Could not open the link.",
                        "Open link", JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private static String tokenize(String markdown, List<Piece> pieces) {
        StringBuilder out = new StringBuilder(markdown.length());
        String prefix = "MTH" + UUID.randomUUID().toString().replace("-", "") + "X";
        boolean inFence = false;
        int index = 0;
        while (index < markdown.length()) {
            if (index == 0 || markdown.charAt(index - 1) == '\n') {
                int lineEnd = markdown.indexOf('\n', index);
                if (lineEnd < 0) {
                    lineEnd = markdown.length();
                }
                String line = markdown.substring(index, lineEnd);
                String trimmed = line.stripLeading();
                boolean fence = trimmed.startsWith("```") || trimmed.startsWith("~~~");
                boolean indentedCode = line.startsWith("    ") || line.startsWith("\t");
                if (inFence) {
                    out.append(line);
                    if (fence) {
                        inFence = false;
                    }
                    index = lineEnd;
                    if (index < markdown.length()) {
                        out.append('\n');
                        index++;
                    }
                    continue;
                }
                if (fence) {
                    inFence = true;
                    out.append(line);
                    index = lineEnd;
                    if (index < markdown.length()) {
                        out.append('\n');
                        index++;
                    }
                    continue;
                }
                if (indentedCode) {
                    out.append(line);
                    index = lineEnd;
                    if (index < markdown.length()) {
                        out.append('\n');
                        index++;
                    }
                    continue;
                }
            }

            char character = markdown.charAt(index);
            if (character == '\\' && index + 1 < markdown.length()) {
                char next = markdown.charAt(index + 1);
                if (next == '[') {
                    int close = findDelimiter(markdown, index + 2, "\\]", true);
                    if (close >= 0 && !markdown.substring(index + 2, close).isBlank()) {
                        addPiece(out, pieces, prefix, markdown.substring(index + 2, close),
                                markdown.substring(index, close + 2), true);
                        index = close + 2;
                        continue;
                    }
                } else if (next == '(') {
                    int close = findDelimiter(markdown, index + 2, "\\)", false);
                    if (close >= 0 && !markdown.substring(index + 2, close).isBlank()) {
                        addPiece(out, pieces, prefix, markdown.substring(index + 2, close),
                                markdown.substring(index, close + 2), false);
                        index = close + 2;
                        continue;
                    }
                }
                out.append(character).append(next);
                index += 2;
                continue;
            }
            if (character == '`') {
                int run = runLength(markdown, index, '`');
                int close = findRun(markdown, index + run, '`', run);
                if (close >= 0) {
                    int end = Math.min(markdown.length(), close + run);
                    out.append(markdown, index, end);
                    index = end;
                    continue;
                }
                out.append(markdown, index, index + run);
                index += run;
                continue;
            }
            if (character == '$' && index + 1 < markdown.length()
                    && markdown.charAt(index + 1) == '$') {
                int close = findDelimiter(markdown, index + 2, "$$", true);
                if (close >= 0 && !markdown.substring(index + 2, close).isBlank()) {
                    addPiece(out, pieces, prefix, markdown.substring(index + 2, close),
                            markdown.substring(index, close + 2), true);
                    index = close + 2;
                    continue;
                }
                out.append("$$");
                index += 2;
                continue;
            }
            if (character == '$') {
                int close = findInlineDollar(markdown, index + 1);
                if (close > index + 1
                        && !markdown.substring(index + 1, close).isBlank()
                        && !Character.isWhitespace(markdown.charAt(index + 1))
                        && !Character.isWhitespace(markdown.charAt(close - 1))) {
                    addPiece(out, pieces, prefix, markdown.substring(index + 1, close),
                            markdown.substring(index, close + 1), false);
                    index = close + 1;
                    continue;
                }
                out.append('$');
                index++;
                continue;
            }
            out.append(character);
            index++;
        }
        return out.toString();
    }

    private static void addPiece(StringBuilder out, List<Piece> pieces, String prefix,
                                 String expression, String original, boolean display) {
        String token = prefix + pieces.size() + "X";
        pieces.add(new Piece(token, expression, original, display));
        out.append(token);
    }

    private static int findDelimiter(String text, int from, String delimiter,
                                     boolean allowNewline) {
        int index = from;
        while (index <= text.length() - delimiter.length()) {
            if (!allowNewline && (text.charAt(index) == '\n' || text.charAt(index) == '\r')) {
                return -1;
            }
            if (text.startsWith(delimiter, index) && !isEscaped(text, index)) {
                return index;
            }
            index++;
        }
        return -1;
    }

    private static int findInlineDollar(String text, int from) {
        for (int index = from; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '\n' || character == '\r') {
                return -1;
            }
            if (character == '$' && !isEscaped(text, index)) {
                return index;
            }
        }
        return -1;
    }

    private static boolean isEscaped(String text, int index) {
        int backslashes = 0;
        for (int cursor = index - 1; cursor >= 0 && text.charAt(cursor) == '\\'; cursor--) {
            backslashes++;
        }
        return backslashes % 2 == 1;
    }

    private static int runLength(String text, int from, char character) {
        int length = 0;
        while (from + length < text.length() && text.charAt(from + length) == character) {
            length++;
        }
        return length;
    }

    private static int findRun(String text, int from, char character, int length) {
        int index = from;
        while (index < text.length()) {
            if (text.charAt(index) == character) {
                int run = runLength(text, index, character);
                if (run >= length) {
                    return index;
                }
                index += run;
            } else {
                index++;
            }
        }
        return -1;
    }

    private static MathImage renderMath(String expression, boolean display) {
        String key = (display ? "D:" : "I:") + expression;
        MathImage cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        if (FAILED.contains(key)) {
            return null;
        }
        synchronized (RENDER_LOCK) {
            cached = CACHE.get(key);
            if (cached != null) {
                return cached;
            }
            if (FAILED.contains(key)) {
                return null;
            }
            try {
                TeXFormula formula = new TeXFormula(expression);
                TeXIcon icon = formula.createTeXIcon(
                        display ? TeXConstants.STYLE_DISPLAY : TeXConstants.STYLE_TEXT,
                        display ? DISPLAY_SIZE : INLINE_SIZE);
                icon.setForeground(Color.BLACK);
                int width = icon.getIconWidth();
                int height = icon.getIconHeight();
                if (width <= 0 || height <= 0) {
                    FAILED.add(key);
                    return null;
                }
                BufferedImage image = new BufferedImage(
                        width * SCALE, height * SCALE, BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = image.createGraphics();
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.scale(SCALE, SCALE);
                icon.paintIcon(new JLabel(), graphics, 0, 0);
                graphics.dispose();

                Files.createDirectories(CACHE_DIR);
                Path file = CACHE_DIR.resolve("math-" + hash(key) + ".png");
                if (!Files.exists(file)) {
                    ImageIO.write(image, "png", file.toFile());
                }
                MathImage result = new MathImage(
                        file.toUri().toString(), width, height);
                CACHE.put(key, result);
                return result;
            } catch (Exception exception) {
                FAILED.add(key);
                return null;
            }
        }
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte item : bytes) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (Exception exception) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static final class Piece {
        private final String token;
        private final String expression;
        private final String original;
        private final boolean display;

        private Piece(String token, String expression, String original, boolean display) {
            this.token = token;
            this.expression = expression;
            this.original = original;
            this.display = display;
        }
    }

    private static final class MathImage {
        private final String url;
        private final int width;
        private final int height;

        private MathImage(String url, int width, int height) {
            this.url = url;
            this.width = width;
            this.height = height;
        }
    }
}
