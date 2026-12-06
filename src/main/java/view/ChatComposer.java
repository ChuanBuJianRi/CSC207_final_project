package view;

import use_case.agent.AgentImage;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingWorker;
import javax.swing.TransferHandler;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Shared multiline composer with local attachment previews, paste and drop support. */
final class ChatComposer extends JPanel {
    final JTextArea input = new JTextArea(4, 24) {
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (getText().isEmpty()) {
                Graphics2D hint = (Graphics2D) graphics.create();
                hint.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                hint.setFont(getFont());
                hint.setColor(WorkspaceTheme.MUTED);
                hint.drawString("Ask a question or share an image…", getInsets().left,
                        getInsets().top + hint.getFontMetrics().getAscent());
                hint.dispose();
            }
        }
    };
    final JButton sendButton = new JButton("Send message  ↑");
    final JButton attachButton = new JButton("＋  Add images");
    final JLabel status =
            WorkspaceTheme.label("PNG / JPG · paste or drop images", 11, WorkspaceTheme.MUTED);
    private final JPanel previews = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEFT, 8, 0));
    private final List<AgentImage> images = new ArrayList<>();
    private boolean available = true;
    private boolean loading;
    private int generation;
    private Runnable send = () -> { };

    ChatComposer() {
        super(new BorderLayout(0, 12));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(16, 18, 12, 18));
        input.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        input.getAccessibleContext().setAccessibleName("Message to assistant");
        input.putClientProperty(
                "JTextArea.placeholderText",
                "Ask a question, share an image, or plan your next step…");
        JScrollPane textScroll = new JScrollPane(input);
        textScroll.setBorder(BorderFactory.createEmptyBorder());
        textScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        JPanel writing = WorkspaceTheme.transparent(new BorderLayout(0, 10));
        previews.setVisible(false);
        writing.add(previews, BorderLayout.NORTH);
        writing.add(textScroll, BorderLayout.CENTER);
        add(writing, BorderLayout.CENTER);

        JPanel footer = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        JPanel left = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEFT, 0, 0));
        attachButton.putClientProperty("JButton.buttonType", "borderless");
        attachButton.setMargin(new java.awt.Insets(6, 0, 6, 10));
        attachButton.setToolTipText(
                "Attach up to 4 images. You can also paste screenshots or drag image files here.");
        left.add(attachButton);
        left.add(status);
        footer.add(left, BorderLayout.CENTER);
        WorkspaceTheme.primary(sendButton);
        sendButton.setMargin(new java.awt.Insets(10, 18, 10, 18));
        footer.add(sendButton, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
        attachButton.addActionListener(event -> chooseImages());
        sendButton.addActionListener(
                event -> {
                    if (isReady()) {
                        send.run();
                    }
                });
        // Enter remains a newline, including during IME composition. Send explicitly with Cmd/Ctrl+Enter.
        for (int mask : new int[]{InputEvent.META_DOWN_MASK, InputEvent.CTRL_DOWN_MASK}) {
            input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, mask), "send-chat");
        }
        input.getActionMap().put("send-chat", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { sendButton.doClick(0); }
        });
        input.setToolTipText("Enter for a new line · ⌘/Ctrl + Enter to send");
        ImageTransfer transfer = new ImageTransfer(input.getTransferHandler());
        input.setTransferHandler(transfer);
        setTransferHandler(transfer);
    }

    void onSend(Runnable action) { send = action; }
    boolean isReady() { return available && !loading; }
    List<AgentImage> images() { return List.copyOf(images); }

    void clear() {
        generation++;
        input.setText("");
        images.clear();
        rebuildPreviews();
        status.setText("PNG / JPG · paste or drop images");
        status.setForeground(WorkspaceTheme.MUTED);
    }

    void restore(String text, List<AgentImage> attachments) {
        input.setText(text);
        images.clear();
        images.addAll(attachments);
        rebuildPreviews();
    }

    void setSending(boolean sending) {
        sendButton.setText(sending ? "Thinking…" : "Send message  ↑");
    }

    void setAvailable(boolean enabled) {
        available = enabled;
        updateEnabled();
    }

    void showError(String message) {
        status.setText(message);
        status.setForeground(new Color(185, 60, 60));
        status.setToolTipText(message);
    }

    void addImages(List<AgentImage> added) {
        List<AgentImage> next = new ArrayList<>(images);
        next.addAll(added);
        AgentImage.checkedCopy(next);
        images.clear();
        images.addAll(next);
        rebuildPreviews();
        status.setText(images.size() + " / 4 images attached");
        status.setForeground(WorkspaceTheme.MUTED);
    }

    private void rebuildPreviews() {
        previews.removeAll();
        for (AgentImage image : images) {
            JPanel tile = WorkspaceTheme.transparent(new BorderLayout(4, 0));
            java.awt.image.BufferedImage thumbnail = ChatImages.thumbnail(image, 72, 52);
            JLabel preview = new JLabel(thumbnail == null ? null : new ImageIcon(thumbnail));
            preview.setToolTipText(image.getName());
            preview.getAccessibleContext().setAccessibleName(image.getName());
            JButton remove = new JButton("×");
            remove.putClientProperty("JButton.buttonType", "borderless");
            remove.setMargin(new java.awt.Insets(0, 3, 0, 3));
            remove.setToolTipText("Remove " + image.getName());
            remove.getAccessibleContext().setAccessibleName("Remove " + image.getName());
            remove.setEnabled(isReady());
            remove.addActionListener(event -> {
                images.remove(image);
                rebuildPreviews();
                status.setText(images.isEmpty() ? "PNG / JPG · paste or drop images"
                        : images.size() + " / 4 images attached");
            });
            tile.add(preview, BorderLayout.CENTER);
            tile.add(remove, BorderLayout.EAST);
            previews.add(tile);
        }
        previews.setVisible(!images.isEmpty());
        revalidate();
        repaint();
    }

    private void updateEnabled() {
        input.setEnabled(isReady());
        attachButton.setEnabled(isReady());
        sendButton.setEnabled(isReady());

        rebuildPreviews();
    }

    private void chooseImages() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Attach images");
        chooser.setMultiSelectionEnabled(true);
        chooser.setAcceptAllFileFilterUsed(false);
        chooser.setFileFilter(
                new FileNameExtensionFilter("Images (PNG, JPG)", "png", "jpg", "jpeg"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            importFiles(List.of(chooser.getSelectedFiles()));
        }
    }

    private void importFiles(List<File> files) {
        if (files.size() + images.size() > AgentImage.MAX_COUNT) {
            showError("Attach up to 4 images.");
            return;
        }
        load(
                () -> {
                    List<AgentImage> loaded = new ArrayList<>();
                    for (File file : files) {
                        loaded.add(ChatImages.read(file));
                    }
                    return loaded;
                });
    }

    private void load(Callable<List<AgentImage>> operation) {
        if (!isReady()) {
            return;
        }
        int started = generation;
        loading = true;
        updateEnabled();
        status.setText("Preparing images…");
        new SwingWorker<List<AgentImage>, Void>() {
            @Override
            protected List<AgentImage> doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                loading = false;
                try {
                    if (started == generation) {
                        addImages(get());
                    }
                } catch (Exception error) {
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    showError(
                            cause.getMessage() == null
                                    ? "Could not read this image."
                                    : cause.getMessage());
                }
                updateEnabled();
            }
        }.execute();
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D canvas = (Graphics2D) graphics.create();
        canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        canvas.setColor(Color.WHITE);
        canvas.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 22, 22);
        canvas.setColor(WorkspaceTheme.LINE);
        canvas.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 22, 22);
        canvas.dispose();
    }

    private final class ImageTransfer extends TransferHandler {
        private final TransferHandler textTransfer;
        ImageTransfer(TransferHandler textTransfer) { this.textTransfer = textTransfer; }
        @Override public boolean canImport(TransferSupport support) {
            return isReady() && (support.isDataFlavorSupported(DataFlavor.javaFileListFlavor)
                    || support.isDataFlavorSupported(DataFlavor.imageFlavor)
                    || support.isDataFlavorSupported(DataFlavor.stringFlavor));
        }
        @Override public boolean importData(TransferSupport support) {
            if (!canImport(support)) {
                return false;
            }
            return importData(input, support.getTransferable());
        }
        @Override public boolean importData(JComponent component, Transferable value) {
            if (!isReady()) {
                return false;
            }
            try {
                if (value.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    List<?> raw = (List<?>) value.getTransferData(DataFlavor.javaFileListFlavor);
                    List<File> files = new ArrayList<>();
                    for (Object item : raw) {
                        if (item instanceof File) {
                            files.add((File) item);
                        }
                    }
                    importFiles(files);
                } else if (value.isDataFlavorSupported(DataFlavor.imageFlavor)) {
                    Image image = (Image) value.getTransferData(DataFlavor.imageFlavor);
                    load(() -> List.of(ChatImages.encode(image, "Pasted image")));
                } else if (value.isDataFlavorSupported(DataFlavor.stringFlavor)) {
                    input.replaceSelection((String) value.getTransferData(DataFlavor.stringFlavor));
                } else {
                    return false;
                }
                return true;
            } catch (Exception error) {
                showError("Could not attach this image.");
                return false;
            }
        }
        @Override public void exportToClipboard(JComponent component, java.awt.datatransfer.Clipboard clipboard,
                                                int action) {
            textTransfer.exportToClipboard(input, clipboard, action);
        }
        @Override public int getSourceActions(JComponent component) { return COPY_OR_MOVE; }
    }
}
