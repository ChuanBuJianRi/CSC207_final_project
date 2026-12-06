package view;

import java.awt.Component;
import java.awt.GridLayout;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Local image references use the existing Markdown save path; no attachment store is created. */
final class NoteImages {
    private static final Pattern INSERTED_IMAGE =
            Pattern.compile("!\\[([^\\]]*)\\]\\(<([^>]+)>\\)");

    private NoteImages() { }
    static String markup(File file, String alt) {
        validate(file);
        return "!["
                + alt.replace("[", "").replace("]", "").replace("\n", " ")
                + "](<"
                + file.toURI().toASCIIString()
                + ">)";
    }
    static void validate(File file) {
        if (!file.isFile() || file.length() > 20L * 1024 * 1024) {
            throw new IllegalArgumentException("Choose an image smaller than 20 MB.");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
            java.util.Iterator<ImageReader> readers =
                    input == null
                            ? java.util.Collections.emptyIterator()
                            : ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Choose a PNG, JPEG or GIF image.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 32_000_000) {
                    throw new IllegalArgumentException(
                            "Choose an image with fewer than 32 million pixels.");
                }
            } finally { reader.dispose(); }
        } catch (java.io.IOException error) {
            throw new IllegalArgumentException("Could not read this image.", error);
        }
    }
    static File choose(Component owner) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Insert local image");
        chooser.setFileFilter(
                new FileNameExtensionFilter(
                        "Images (PNG, JPEG, GIF)", "png", "jpg", "jpeg", "gif"));
        return chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION ? chooser.getSelectedFile() : null;
    }
    static boolean insert(Component owner, JTextArea editor, File file) {
        try {
            editor.replaceSelection("\n" + markup(file, file.getName()) + "\n");
            return true;
        } catch (IllegalArgumentException error) {
            JOptionPane.showMessageDialog(owner, error.getMessage());
            return false;
        }
    }
    static void manage(Component owner, JTextArea editor) {
        Matcher matcher = INSERTED_IMAGE.matcher(editor.getText());
        List<String> names = new ArrayList<>();
        List<int[]> ranges = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        while (matcher.find()) {
            names.add(names.size() + 1 + ". " + matcher.group(1));
            ranges.add(new int[] {matcher.start(), matcher.end()});
            urls.add(matcher.group(2));
        }
        if (names.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "No inserted images in this note yet.");
            return;
        }
        JComboBox<String> images = new JComboBox<>(names.toArray(new String[0]));
        JPanel panel = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 8));
        panel.add(images);
        panel.add(new JLabel("Local images remain linked to their original files."));
        int action =
                JOptionPane.showOptionDialog(
                        owner,
                        panel,
                        "Manage images",
                        JOptionPane.DEFAULT_OPTION,
                        JOptionPane.PLAIN_MESSAGE,
                        null,
                        new String[] {"Replace", "Edit description", "Remove", "Cancel"},
                        "Cancel");
        if (action < 0 || action > 2) {
            return;
        }
        int index = images.getSelectedIndex();
        int[] range = ranges.get(index);
        String replacement;
        if (action == 0) {
            File file = choose(owner);
            if (file == null) {
                return;
            }
            try { replacement = markup(file, file.getName());
            } catch (IllegalArgumentException error) {
                JOptionPane.showMessageDialog(owner, error.getMessage());
                return;
            }
        } else if (action == 1) {
            String alt = JOptionPane.showInputDialog(owner, "Image description");
            if (alt == null) {
                return;
            }
            replacement =
                    "!["
                            + alt.replace("[", "").replace("]", "").replace("\n", " ")
                            + "](<"
                            + urls.get(index)
                            + ">)";
        } else {
            replacement = "";
        }
        editor.replaceRange(replacement, range[0], range[1]);
    }
}
