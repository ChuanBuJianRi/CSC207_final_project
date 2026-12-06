package view;

import entity.Note;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentViewModel;
import interface_adapter.notes.NotesController;
import interface_adapter.notes.NotesViewModel;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.beans.PropertyChangeEvent;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

public final class NotesPanel extends JPanel {
    public static final String ALL_TAGS = "All tags";

    private static final Color TEXT = new Color(30, 41, 59);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Color ERROR = new Color(185, 28, 28);

    private static final DateTimeFormatter UPDATED_FORMAT =
            DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH)
                    .withZone(ZoneId.systemDefault());

    private final interface_adapter.notes.FolderController workspace;
    private String selectedFolder = interface_adapter.notes.FolderController.ALL;
    private final JComboBox<interface_adapter.notes.NoteSort> sortOrder =
            new JComboBox<>(interface_adapter.notes.NoteSort.values());
    private interface_adapter.preferences.PreferencesController preferences;
    private boolean restoringPreferences;
    private final NotesController controller;
    private final NotesViewModel viewModel;
    final NotesAgentPanel notesAgentPanel;
    private final ConfirmAction confirmAction;

    final JTextField searchField = new JTextField(18);
    final JComboBox<String> tagFilter = new JComboBox<>();
    final JButton newButton = new JButton("New");
    final JButton deleteButton = new JButton("Delete");
    final JButton quoteButton = new JButton("Quote to agent");
    final JToggleButton agentToggle = new JToggleButton("Agent", false);
    final JToggleButton previewToggle = new JToggleButton("Preview", false);
    final DefaultListModel<Note> listModel = new DefaultListModel<>();
    final JList<Note> noteList = new JList<>(listModel);
    final JTextField titleField = new JTextField();
    final NoteTagPicker tagPicker = new NoteTagPicker();
    final JButton saveButton = new JButton("Save");
    final JTextArea markdownArea = new JTextArea(18, 40);
    final JEditorPane previewPane = new JEditorPane();
    final JTabbedPane previewTabs = new JTabbedPane();
    final JTextPane diffPane = new JTextPane();
    final JLabel diffSummary = new JLabel(" ");
    final JPanel agentBanner = new JPanel(new BorderLayout(8, 0));
    final JLabel agentBannerLabel = new JLabel("Agent is working on this note...");
    final JProgressBar agentProgress = new JProgressBar();
    final JLabel statusLabel = new JLabel(" ");

    private javax.swing.JDialog assistantDialog;
    private JSplitPane sourcePreview;
    private JPanel editorCards;
    private final Timer previewTimer;
    private final Timer searchTimer;
    private final Timer agentPulseTimer;
    private final Timer diffFlashTimer;
    private long diffFlashStart;
    private boolean notesAgentBusy;
    private boolean noteToolEditing;

    private Note currentNote;
    private JTextComponent lastSelectionSource;
    private String currentNoteId;
    private String lastSavedId;
    private boolean dirty;
    private boolean ownSaveInProgress;
    private boolean creatingNote;
    private boolean suppressDocumentEvents;
    private boolean suppressSelection;
    private boolean suppressTagEvents;
    private boolean reloading;

    public enum UnsavedDecision { SAVE, DISCARD, CANCEL }

    @FunctionalInterface
    public interface ConfirmAction {
        boolean confirm(String message);
        default UnsavedDecision unsavedChanges() {
            return confirm("Discard unsaved changes?")
                    ? UnsavedDecision.DISCARD
                    : UnsavedDecision.CANCEL;
        }
    }

    public void setTaskCreatedListener(java.util.function.BiConsumer<String, java.time.LocalDateTime> listener) {
        if (notesAgentPanel != null) {
            notesAgentPanel.setTaskCreatedListener(listener);
        }
    }

    public NotesPanel(NotesController controller, NotesViewModel viewModel,
                      AgentController agentController, AgentViewModel agentViewModel,
                      String defaultModel, ConfirmAction confirmAction,
                      interface_adapter.notes.FolderController workspace) {
        this.workspace = workspace;
        this.controller = controller;
        this.viewModel = viewModel;
        this.confirmAction = confirmAction == null ? defaultConfirmAction() : confirmAction;
        this.notesAgentPanel = agentController == null
                ? null : new NotesAgentPanel(agentController, agentViewModel, defaultModel);
        this.previewTimer = new Timer(300, event -> updatePreview());
        this.previewTimer.setRepeats(false);
        this.searchTimer = new Timer(300, event -> reloadList());
        this.searchTimer.setRepeats(false);
        this.agentPulseTimer = new Timer(50, event -> pulseAgentBanner());
        this.diffFlashTimer = new Timer(30, event -> animateDiffSummary());

        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(16, 24, 12, 24));
        setBackground(WorkspaceTheme.BG);

        add(buildToolbar(), BorderLayout.NORTH);
        add(buildCenter(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        installListeners();
        viewModel.addPropertyChangeListener(event -> {
            if (SwingUtilities.isEventDispatchThread()) {
                handleViewEvent(event);
            } else {
                SwingUtilities.invokeLater(() -> handleViewEvent(event));
            }
        });
        if (notesAgentPanel != null) {
            notesAgentPanel.setActivityListener(this::setAgentBusy);
            notesAgentPanel.setCloseAction(() -> setAgentPaneVisible(false));
        }
        setAgentPaneVisible(false);
        setPreviewVisible(false);
        WorkspaceTheme.primary(saveButton);
        installNoteTransfers();
        setEditorEnabled(false);
        updatePreview();
        updateAgentContext();
        setStatus("Select a note or create a new one.", false);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent event) {
                revalidate();
                repaint();
                SwingUtilities.invokeLater(() -> {
                    if (markdownArea.isEnabled() && markdownArea.getText().isEmpty()
                            && titleField.getText().isEmpty()) {
                        markdownArea.requestFocusInWindow();
                    }
                });
            }
        });
    }

    private ConfirmAction defaultConfirmAction() {
        return new ConfirmAction() {
            @Override
            public boolean confirm(String message) {
                return JOptionPane.showConfirmDialog(
                                NotesPanel.this,
                                message,
                                "Confirm",
                                JOptionPane.YES_NO_OPTION,
                                JOptionPane.WARNING_MESSAGE)
                        == JOptionPane.YES_OPTION;
            }

            @Override
            public UnsavedDecision unsavedChanges() {
                int choice =
                        JOptionPane.showOptionDialog(
                                NotesPanel.this,
                                "Save your note changes before continuing?",
                                "Unsaved note",
                                JOptionPane.DEFAULT_OPTION,
                                JOptionPane.WARNING_MESSAGE,
                                null,
                                new String[] {"Save", "Discard", "Cancel"},
                                "Save");
                return choice == 0
                        ? UnsavedDecision.SAVE
                        : choice == 1 ? UnsavedDecision.DISCARD : UnsavedDecision.CANCEL;
            }
        };
    }

    /**
     * Reloads the list using the current search text and tag filter.
     */
    public void refresh() {
        reloadList();
    }

    public void setPreferences(interface_adapter.preferences.PreferencesController preferences) {
        this.preferences = preferences;
        restoringPreferences = true;
        try { sortOrder.setSelectedItem(interface_adapter.notes.NoteSort.valueOf(
                preferences.get(use_case.preferences.WorkspacePreference.NOTE_SORT))); }
        finally { restoringPreferences = false; }
        rebuildList();
    }

    public void openAssistant() { setAgentPaneVisible(true); }

    public boolean confirmLeaveWorkspace() {
        return resolveUnsavedChanges();
    }

    private JPanel buildToolbar() {
        JPanel toolbar = WorkspaceTheme.transparent(new BorderLayout());
        toolbar.add(WorkspaceTheme.label("Notes", 24, WorkspaceTheme.INK), BorderLayout.WEST);
        toolbar.add(
                WorkspaceTheme.label("Your notes, organized by folder", 12, WorkspaceTheme.MUTED),
                BorderLayout.EAST);
        return toolbar;
    }

    private JPanel buildEditorActions() {
        JPanel actions = WorkspaceTheme.transparent(new BorderLayout());
        JPanel tools = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEFT, 6, 0));
        tools.add(previewToggle);
        JButton assistant = new JButton("Assistant");
        assistant.setIcon(new WorkspaceIcon("sparkles", 16, WorkspaceTheme.ACCENT));
        assistant.setToolTipText("Open the notes assistant");
        assistant.getAccessibleContext().setAccessibleName("Open notes assistant");
        assistant.setEnabled(notesAgentPanel != null);
        assistant.addActionListener(event -> openAssistant());
        tools.add(assistant);
        JButton images = new JButton("Images");
        javax.swing.JPopupMenu imageMenu = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem insert = new javax.swing.JMenuItem("Insert image…");
        insert.addActionListener(
                e -> {
                    java.io.File file = NoteImages.choose(this);
                    if (file != null && NoteImages.insert(this, markdownArea, file)) {
                        showImagePreview();
                    }
                });
        javax.swing.JMenuItem manage = new javax.swing.JMenuItem("Manage images…");
        manage.addActionListener(
                e -> {
                    String before = markdownArea.getText();
                    NoteImages.manage(this, markdownArea);
                    if (!before.equals(markdownArea.getText())) {
                        showImagePreview();
                    }
                });
        imageMenu.add(insert);
        imageMenu.add(manage);
        images.setToolTipText("Insert or manage images linked to local files");
        images.addActionListener(e -> imageMenu.show(images, 0, images.getHeight()));
        tools.add(images);
        JButton more = new JButton("More");
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem move = new javax.swing.JMenuItem("Move to folder…");
        move.addActionListener(e -> moveSelectedNote());
        menu.add(move);
        javax.swing.JMenuItem quote = new javax.swing.JMenuItem("Quote selection to assistant");
        quote.addActionListener(e -> quoteButton.doClick());
        if (notesAgentPanel != null) {
            menu.add(quote);
        }
        javax.swing.JMenuItem delete = new javax.swing.JMenuItem("Delete note…");
        delete.addActionListener(e -> deleteButton.doClick());
        menu.addSeparator();
        menu.add(delete);
        more.addActionListener(
                e -> {
                    move.setEnabled(noteList.getSelectedValue() != null);
                    quote.setEnabled(quoteButton.isEnabled());
                    delete.setEnabled(deleteButton.isEnabled());
                    menu.show(more, 0, more.getHeight());
                });
        tools.add(more);
        actions.add(tools, BorderLayout.WEST);
        actions.add(saveButton, BorderLayout.EAST);
        return actions;
    }

    private void moveSelectedNote() {
        Note note = noteList.getSelectedValue();
        if (note == null) {
            setStatus("Select a saved note to move.", false);
            return;
        }
        java.util.Map<String, String> destinations = new java.util.LinkedHashMap<>();
        for (String id : workspace.folders()) {
            if (!interface_adapter.notes.FolderController.ALL.equals(id)) {
                destinations.put(workspace.folderPath(id), id);
            }
        }
        Object folder =
                JOptionPane.showInputDialog(
                        this,
                        "Destination folder",
                        "Move note",
                        JOptionPane.PLAIN_MESSAGE,
                        null,
                        destinations.keySet().toArray(),
                        interface_adapter.notes.FolderController.INBOX);
        if (folder != null) {
            if (!resolveUnsavedChanges()) {
                return;
            }
            try {
                workspace.moveNote(note.getId(), destinations.get(folder.toString()));
                clearEditor();
                rebuildList();
                setStatus("Note moved.", false);
            } catch (IllegalArgumentException | IllegalStateException error) { setStatus(error.getMessage(), true); }
        }
    }

    private void installNoteMenu() {
        noteList.addMouseListener(
                new MouseAdapter() {
                    @Override
                    public void mousePressed(MouseEvent event) {
                        showMenu(event);
                    }

                    @Override
                    public void mouseReleased(MouseEvent event) {
                        showMenu(event);
                    }

                    private void showMenu(MouseEvent event) {
                        if (!event.isPopupTrigger()) {
                            return;
                        }
                        int index = noteList.locationToIndex(event.getPoint());
                        if (index < 0
                                || !noteList.getCellBounds(index, index)
                                        .contains(event.getPoint())) {
                            return;
                        }
                        String id = listModel.get(index).getId();
                        noteList.setSelectedIndex(index);
                        if (id.equals(currentNoteId)) {
                            noteContextMenu().show(noteList, event.getX(), event.getY());
                        }
                    }
                });
    }

    javax.swing.JPopupMenu noteContextMenu() {
        javax.swing.JPopupMenu menu = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem rename = new javax.swing.JMenuItem("Rename note…");
        rename.setEnabled(currentNoteId != null);
        rename.addActionListener(
                event -> {
                    String title =
                            JOptionPane.showInputDialog(
                                    this, "New note title", titleField.getText());
                    if (title != null) {
                        renameSelectedNote(title);
                    }
                });
        javax.swing.JMenuItem up = new javax.swing.JMenuItem("Move up one level");
        up.setEnabled(currentNoteId != null
                && !interface_adapter.notes.FolderController.ALL.equals(workspace.noteFolder(currentNoteId)));
        up.addActionListener(event -> moveSelectedNoteOutward());
        javax.swing.JMenuItem move = new javax.swing.JMenuItem("Move to folder…");
        move.setEnabled(currentNoteId != null);
        move.addActionListener(event -> moveSelectedNote());
        menu.add(rename);
        menu.add(up);
        menu.add(move);
        return menu;
    }

    void renameSelectedNote(String title) {
        if (currentNoteId == null) {
            return;
        }
        if (title.isBlank()) {
            setStatus("Enter a note title.", true);
            return;
        }
        titleField.setText(title.strip());
        save();
    }

    void moveSelectedNoteOutward() {
        if (currentNoteId == null) {
            return;
        }
        String folder = workspace.noteFolder(currentNoteId);
        if (interface_adapter.notes.FolderController.ALL.equals(folder)
                || !resolveUnsavedChanges()) {
            return;
        }
        String destination = workspace.parentFolder(folder);
        try {
            workspace.moveNote(currentNoteId, interface_adapter.notes.FolderController.ALL.equals(destination)
                    ? interface_adapter.notes.FolderController.INBOX : destination);
            clearEditor();
            rebuildList();
            setStatus("Note moved to the parent folder.", false);
        } catch (IllegalArgumentException | IllegalStateException error) { setStatus(error.getMessage(), true); }
    }

    private void installNoteTransfers() {
        noteList.setTransferHandler(
                new javax.swing.TransferHandler() {
                    @Override
                    protected java.awt.datatransfer.Transferable createTransferable(
                            JComponent source) {
                        Note note = noteList.getSelectedValue();
                        return note == null
                                ? null
                                : new java.awt.datatransfer.StringSelection(
                                        "desktop-note:" + note.getId());
                    }

                    @Override
                    public int getSourceActions(JComponent source) {
                        return MOVE;
                    }
                });
        if (!java.awt.GraphicsEnvironment.isHeadless()) {
            noteList.setDragEnabled(true);
        }
        javax.swing.TransferHandler textHandler = markdownArea.getTransferHandler();
        markdownArea.setTransferHandler(
                new javax.swing.TransferHandler() {
                    @Override
                    public boolean canImport(TransferSupport support) {
                        if (!markdownArea.isEnabled()) {
                            return false;
                        }
                        return support.isDataFlavorSupported(
                                        java.awt.datatransfer.DataFlavor.javaFileListFlavor)
                                || textHandler.canImport(support);
                    }

                    @Override
                    public boolean importData(TransferSupport support) {
                        if (!markdownArea.isEnabled()) {
                            return false;
                        }
                        if (!support.isDataFlavorSupported(
                                java.awt.datatransfer.DataFlavor.javaFileListFlavor)) {
                            return textHandler.importData(support);
                        }
                        try {
                            java.util.List<?> files =
                                    (java.util.List<?>)
                                            support.getTransferable()
                                                    .getTransferData(
                                                            java.awt.datatransfer.DataFlavor
                                                                    .javaFileListFlavor);
                            // Validate the whole drop before changing the draft.
                            StringBuilder insert = new StringBuilder();
                            for (Object file : files) {
                                java.io.File image = (java.io.File) file;
                                insert.append("\n")
                                        .append(NoteImages.markup(image, image.getName()))
                                        .append("\n");
                            }
                            if (support.isDrop()
                                    && support.getDropLocation()
                                            instanceof
                                            javax.swing.text.JTextComponent.DropLocation) {
                                markdownArea.setCaretPosition(
                                        ((javax.swing.text.JTextComponent.DropLocation)
                                                        support.getDropLocation())
                                                .getIndex());
                            }
                            markdownArea.replaceSelection(insert.toString());
                            showImagePreview();
                            return true;
                        } catch (Exception error) {
                            setStatus(
                                    "Could not insert images. Choose readable images under 20 MB"
                                        + " each.",
                                    true);
                            return false;
                        }
                    }

                    @Override
                    public void exportToClipboard(
                            JComponent comp,
                            java.awt.datatransfer.Clipboard clipboard,
                            int action) {
                        textHandler.exportToClipboard(comp, clipboard, action);
                    }

                    @Override
                    public int getSourceActions(JComponent component) {
                        return textHandler.getSourceActions(component);
                    }
                });
    }

    private JComponent buildCenter() {
        noteList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        noteList.getAccessibleContext().setAccessibleName("Notes");
        noteList.setCellRenderer(new NoteRenderer());
        noteList.setFixedCellHeight(58);
        installNoteMenu();

        markdownArea.setLineWrap(true);
        markdownArea.setWrapStyleWord(true);
        markdownArea.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        markdownArea.setMargin(new java.awt.Insets(18, 20, 18, 20));
        titleField.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        titleField.putClientProperty("JTextField.placeholderText", "Untitled note");
        markdownArea.getAccessibleContext().setAccessibleName("Markdown");

        previewPane.setContentType("text/html");
        previewPane.setEditorKit(new NotePreviewKit());
        previewPane.setEditable(false);
        previewPane.setBackground(Color.WHITE);
        previewPane.getAccessibleContext().setAccessibleName("Markdown preview");
        MarkdownRenderer.installLinkHandler(previewPane);

        diffPane.setEditable(false);
        diffPane.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        diffPane.setBackground(Color.WHITE);
        diffPane.getAccessibleContext().setAccessibleName("Agent changes");
        diffSummary.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        diffSummary.setForeground(MUTED);
        JPanel diffPanel = new JPanel(new BorderLayout(0, 4));
        diffPanel.setOpaque(false);
        diffPanel.add(diffSummary, BorderLayout.NORTH);
        diffPanel.add(new JScrollPane(diffPane), BorderLayout.CENTER);

        previewTabs.addTab("Preview", new JScrollPane(previewPane));
        previewTabs.addTab("Changes", diffPanel);
        previewTabs.setEnabledAt(1, false);
        previewTabs.getAccessibleContext().setAccessibleName("Preview or agent changes");

        sourcePreview = new JSplitPane(
                JSplitPane.VERTICAL_SPLIT,
                titledScroll("", markdownArea),
                previewTabs);
        sourcePreview.setResizeWeight(0.55);
        sourcePreview.setDividerLocation(0.55);
        sourcePreview.setBorder(null);

        JPanel editorContent = new JPanel(new BorderLayout(0, 8));
        editorContent.setOpaque(false);
        JPanel editorHeader = WorkspaceTheme.transparent(new BorderLayout(0, 14));
        editorHeader.add(buildEditorForm(), BorderLayout.CENTER);
        editorHeader.add(buildEditorActions(), BorderLayout.SOUTH);
        editorContent.add(editorHeader, BorderLayout.NORTH);
        editorContent.add(sourcePreview, BorderLayout.CENTER);

        JPanel editor = new JPanel(new BorderLayout(0, 8));
        editor.setOpaque(false);
        editor.add(buildAgentBanner(), BorderLayout.NORTH);
        editorCards = new JPanel(new java.awt.CardLayout());
        editorCards.setOpaque(false);
        JPanel emptyEditor = WorkspaceTheme.transparent(new java.awt.GridBagLayout());
        JPanel emptyText = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 10));
        JLabel emptyTitle = WorkspaceTheme.label("Open a note", 22, WorkspaceTheme.INK);
        emptyTitle.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        JLabel emptyHint =
                WorkspaceTheme.label(
                        "Choose a note or create one in the library.", 13, WorkspaceTheme.MUTED);
        emptyText.add(emptyTitle);
        emptyText.add(emptyHint);
        emptyEditor.add(emptyText);
        editorCards.add(emptyEditor, "empty");
        editorCards.add(editorContent, "note");
        editor.add(editorCards, BorderLayout.CENTER);

        JPanel library = WorkspaceTheme.transparent(new BorderLayout(0, 16));
        newButton.setText("New note");
        newButton.setIcon(new WorkspaceIcon("notes", 16, Color.WHITE));
        newButton.getAccessibleContext().setAccessibleName("New note in current folder");
        newButton.setToolTipText("Create a note here and start writing");
        WorkspaceTheme.primary(newButton);
        NoteFolders folders =
                new NoteFolders(
                        workspace,
                        folder -> {
                            selectedFolder = folder;
                            rebuildList();
                        },
                        () -> {
                            rebuildList();
                            setStatus("Item moved.", false);
                        },
                        this::leaveFolder,
                        noteList,
                        newButton);
        JPanel filters = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 8));
        searchField.putClientProperty("JTextField.placeholderText", "Search notes…");
        searchField.getAccessibleContext().setAccessibleName("Search notes");
        tagFilter.getAccessibleContext().setAccessibleName("Filter by tag");
        tagFilter.addItem(ALL_TAGS);
        filters.add(searchField);
        filters.add(tagFilter);
        sortOrder.getAccessibleContext().setAccessibleName("Note sort order");
        filters.add(sortOrder);
        sortOrder.addActionListener(event -> {
            rebuildList();
            if (preferences != null && !restoringPreferences) {
                try { preferences.set(use_case.preferences.WorkspacePreference.NOTE_SORT,
                        ((interface_adapter.notes.NoteSort) sortOrder.getSelectedItem()).name()); }
                catch (IllegalStateException error) { setStatus(error.getMessage(), true); }
            }
        });
        library.add(filters, BorderLayout.NORTH);
        library.add(folders, BorderLayout.CENTER);
        library.setMinimumSize(new Dimension(270, 0));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, library, editor);
        split.setResizeWeight(0.0);
        split.setDividerLocation(280);
        split.setDividerSize(18);
        split.setBorder(null);

        JPanel center = new JPanel(new BorderLayout(8, 0));
        center.setOpaque(false);
        center.add(split, BorderLayout.CENTER);
        return center;
    }

    private JPanel buildEditorForm() {
        JPanel form = WorkspaceTheme.transparent(new BorderLayout(0, 10));
        titleField.getAccessibleContext().setAccessibleName("Title");
        titleField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, WorkspaceTheme.LINE),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        form.add(titleField, BorderLayout.NORTH);
        form.add(tagPicker, BorderLayout.SOUTH);
        return form;
    }

    private static JScrollPane titledScroll(String title, JComponent component) {
        JScrollPane scroll = new JScrollPane(component);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(WorkspaceTheme.LINE));
        return scroll;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        statusLabel.setForeground(MUTED);
        footer.add(statusLabel, BorderLayout.CENTER);
        return footer;
    }

    private JPanel buildAgentBanner() {
        agentBanner.setOpaque(true);
        agentBanner.setBackground(new Color(219, 234, 254));
        agentBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(147, 197, 253)),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)));
        agentBannerLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        agentBannerLabel.setForeground(new Color(30, 64, 175));
        agentProgress.setIndeterminate(true);
        agentProgress.setBorderPainted(false);
        agentProgress.setPreferredSize(new Dimension(110, 8));
        agentBanner.add(agentBannerLabel, BorderLayout.CENTER);
        agentBanner.add(agentProgress, BorderLayout.EAST);
        agentBanner.setVisible(false);
        return agentBanner;
    }

    private void setAgentBusy(boolean busy) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> setAgentBusy(busy));
            return;
        }
        notesAgentBusy = busy;
        updateAgentBanner();
    }

    private void setNoteToolEditing(boolean editing) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> setNoteToolEditing(editing));
            return;
        }
        noteToolEditing = editing;
        updateAgentBanner();
    }

    private void updateAgentBanner() {
        boolean busy = notesAgentBusy || noteToolEditing;
        agentBanner.setVisible(busy);
        agentProgress.setIndeterminate(busy);
        if (busy) {
            agentPulseTimer.start();
            setStatus("Agent is working on this note...", false);
        } else {
            agentPulseTimer.stop();
            agentBanner.setBackground(new Color(219, 234, 254));
            if (previewTabs.isEnabledAt(1)) {
                setStatus("Agent finished. Changes are available in the Changes tab.", false);
            } else {
                setStatus("Agent finished.", false);
            }
        }
        revalidate();
        repaint();
    }

    private void pulseAgentBanner() {
        if (!agentBanner.isVisible()) {
            return;
        }
        double phase = (System.currentTimeMillis() % 1200) / 1200.0;
        double amount = 0.5 + 0.5 * Math.sin(phase * 2 * Math.PI);
        agentBanner.setBackground(blend(
                new Color(219, 234, 254), new Color(191, 219, 254), amount));
    }

    private boolean showDiff(Note oldNote, Note newNote) {
        NoteDiff.Result result = NoteDiff.compute(oldNote.getMarkdown(), newNote.getMarkdown());
        boolean titleChanged = !Objects.equals(oldNote.getTitle(), newNote.getTitle());
        boolean tagsChanged = !oldNote.getTags().equals(newNote.getTags());
        if (result.isEmpty() && !titleChanged && !tagsChanged) {
            clearDiff();
            return false;
        }
        NoteDiff.render(diffPane, result);
        StringBuilder summary = new StringBuilder("Agent update: +")
                .append(result.getAdded()).append(" −").append(result.getDeleted())
                .append(" lines");
        if (titleChanged) {
            summary.append(" · title: \"").append(oldNote.getTitle())
                    .append("\" → \"").append(newNote.getTitle()).append("\"");
        }
        if (tagsChanged) {
            summary.append(" · tags: ").append(oldNote.getTags())
                    .append(" → ").append(newNote.getTags());
        }
        diffSummary.setText(summary.toString());
        previewTabs.setTitleAt(1, "Changes (+" + result.getAdded()
                + " −" + result.getDeleted() + ")");
        previewTabs.setEnabledAt(1, true);
        previewTabs.setSelectedIndex(1);
        setPreviewVisible(true);
        flashDiffSummary();
        return true;
    }

    private void clearDiff() {
        diffFlashTimer.stop();
        diffSummary.setOpaque(false);
        diffPane.setText("");
        diffSummary.setText(" ");
        previewTabs.setTitleAt(1, "Changes");
        previewTabs.setEnabledAt(1, false);
        if (previewTabs.getSelectedIndex() == 1) {
            previewTabs.setSelectedIndex(0);
        }
    }

    private void flashDiffSummary() {
        diffFlashStart = System.currentTimeMillis();
        diffSummary.setOpaque(true);
        diffFlashTimer.start();
    }

    private void animateDiffSummary() {
        double progress = Math.min(1.0,
                (System.currentTimeMillis() - diffFlashStart) / 700.0);
        diffSummary.setOpaque(true);
        diffSummary.setBackground(blend(
                new Color(254, 249, 195), Color.WHITE, progress));
        diffSummary.repaint();
        if (progress >= 1.0) {
            diffFlashTimer.stop();
            diffSummary.setOpaque(false);
        }
    }

    private static Color blend(Color from, Color to, double amount) {
        double clamped = Math.max(0.0, Math.min(1.0, amount));
        int red = (int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * clamped);
        int green = (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * clamped);
        int blue = (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * clamped);
        return new Color(red, green, blue);
    }

    private void installListeners() {
        newButton.addActionListener(event -> createNewNote());
        saveButton.addActionListener(event -> save());
        deleteButton.addActionListener(event -> deleteCurrent());
        tagFilter.addActionListener(event -> {
            if (!suppressTagEvents) {
                reloadList();
            }
        });
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                searchTimer.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                searchTimer.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                searchTimer.restart();
            }
        });
        DocumentListener dirtyListener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                markDirty();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                markDirty();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                markDirty();
            }
        };
        titleField.getDocument().addDocumentListener(dirtyListener);
        tagPicker.setChangeListener(this::markDirty);
        markdownArea.getDocument().addDocumentListener(dirtyListener);
        noteList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                onSelectionChanged();
            }
        });
        quoteButton.addActionListener(event -> quoteSelection());
        agentToggle.addActionListener(event -> setAgentPaneVisible(agentToggle.isSelected()));
        previewToggle.addActionListener(event -> setPreviewVisible(previewToggle.isSelected()));
        markdownArea.addCaretListener(event -> updateQuoteButton());
        previewPane.addCaretListener(event -> updateQuoteButton());
        FocusAdapter selectionFocus = new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                if (event.getSource() instanceof JTextComponent) {
                    lastSelectionSource = (JTextComponent) event.getSource();
                }
                updateQuoteButton();
            }
        };
        MouseAdapter selectionMouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.getSource() instanceof JTextComponent) {
                    lastSelectionSource = (JTextComponent) event.getSource();
                }
                updateQuoteButton();
            }
        };
        markdownArea.addFocusListener(selectionFocus);
        previewPane.addFocusListener(selectionFocus);
        markdownArea.addMouseListener(selectionMouse);
        previewPane.addMouseListener(selectionMouse);
    }

    private boolean resolveUnsavedChanges() {
        if (!dirty) {
            return true;
        }
        UnsavedDecision decision = confirmAction.unsavedChanges();
        if (decision == UnsavedDecision.SAVE) {
            save();
            return !dirty;
        }
        return decision == UnsavedDecision.DISCARD;
    }

    private boolean leaveFolder() {
        if (!resolveUnsavedChanges()) {
            return false;
        }
        clearEditor();
        return true;
    }

    private void onSelectionChanged() {
        if (suppressSelection) {
            return;
        }
        Note selected = noteList.getSelectedValue();
        if (selected == null || selected.getId().equals(currentNoteId)) {
            return;
        }
        if (!resolveUnsavedChanges()) {
            restoreSelection();
            return;
        }
        clearDiff();
        loadNote(selected);
        restoreSelection();
    }

    private void restoreSelection() {
        suppressSelection = true;
        try {
            if (currentNoteId == null) {
                noteList.clearSelection();
            } else {
                for (int index = 0; index < listModel.size(); index++) {
                    if (listModel.get(index).getId().equals(currentNoteId)) {
                        noteList.setSelectedIndex(index);
                        break;
                    }
                }
            }
        } finally {
            suppressSelection = false;
        }
    }

    private void loadNote(Note note) {
        suppressDocumentEvents = true;
        try {
            titleField.setText(note.getTitle());
            tagPicker.setSelectedTags(note.getTags());
            markdownArea.setText(note.getMarkdown());
            markdownArea.setCaretPosition(0);
        } finally {
            suppressDocumentEvents = false;
        }
        currentNote = note;
        currentNoteId = note.getId();
        lastSavedId = null;
        dirty = false;
        saveButton.setEnabled(false);
        deleteButton.setEnabled(true);
        setEditorEnabled(true);
        previewTimer.stop();
        updatePreview();
        setStatus("Loaded \"" + note.getTitle() + "\".", false);
        updateAgentContext();
    }

    private void createNewNote() {
        if (!resolveUnsavedChanges()) {
            return;
        }
        ownSaveInProgress = true;
        creatingNote = true;
        try {
            String folder = interface_adapter.notes.FolderController.ALL.equals(selectedFolder)
                    || interface_adapter.notes.FolderController.INBOX.equals(selectedFolder) ? null : selectedFolder;
            controller.createNoteInFolder("Untitled note", "", "", folder);
        } catch (RuntimeException exception) {
            ownSaveInProgress = false;
            creatingNote = false;
            setStatus("Could not create the note. Try again.", true);
        }
    }

    private void save() {
        ownSaveInProgress = true;
        try {
            if (currentNoteId == null) {
                String folder =
                        interface_adapter.notes.FolderController.ALL.equals(selectedFolder)
                                        || interface_adapter.notes.FolderController.INBOX.equals(
                                                selectedFolder)
                                ? null
                                : selectedFolder;
                controller.createNoteInFolder(titleField.getText(), markdownArea.getText(),
                        String.join(", ", tagPicker.getSelectedTags()), folder);
            } else {
                controller.updateNote(currentNoteId, titleField.getText(),
                        markdownArea.getText(), String.join(", ", tagPicker.getSelectedTags()));
            }
        } catch (RuntimeException exception) {
            ownSaveInProgress = false;
            setStatus("Could not save the note. Try again.", true);
        }
    }

    private void deleteCurrent() {
        if (currentNoteId == null) {
            setStatus("Select a note to delete.", true);
            return;
        }
        if (!confirmAction.confirm("Delete this note permanently?")) {
            return;
        }
        try {
            controller.deleteNote(currentNoteId);
        } catch (RuntimeException exception) {
            setStatus("Could not delete the note. Try again.", true);
        }
    }

    private void markDirty() {
        if (suppressDocumentEvents || !markdownArea.isEnabled()) {
            return;
        }
        dirty = true;
        saveButton.setEnabled(true);
        setStatus("Unsaved changes.", false);
        previewTimer.restart();
        updateAgentContext();
    }

    private void setEditorEnabled(boolean enabled) {
        titleField.setEnabled(enabled);
        tagPicker.setEnabled(enabled);
        if (editorCards != null) {
            ((java.awt.CardLayout) editorCards.getLayout())
                    .show(editorCards, enabled ? "note" : "empty");
        }
        markdownArea.setEnabled(enabled);
        saveButton.setEnabled(enabled && dirty);
        deleteButton.setEnabled(enabled && currentNoteId != null);
    }

    private void clearEditor() {
        clearDiff();
        suppressDocumentEvents = true;
        try {
            titleField.setText("");
            tagPicker.setSelectedTags(List.of());
            markdownArea.setText("");
        } finally {
            suppressDocumentEvents = false;
        }
        currentNote = null;
        currentNoteId = null;
        dirty = false;
        saveButton.setEnabled(false);
        deleteButton.setEnabled(false);
        setEditorEnabled(false);
        previewTimer.stop();
        updatePreview();
        updateAgentContext();
    }

    private void reloadList() {
        if (reloading) {
            return;
        }
        reloading = true;
        try {
            controller.loadNotes(searchField.getText(), selectedTag());
        } catch (RuntimeException exception) {
            setStatus("Could not load notes. Try again.", true);
        } finally {
            reloading = false;
        }
    }

    private String selectedTag() {
        Object selected = tagFilter.getSelectedItem();
        if (selected == null || ALL_TAGS.equals(selected)) {
            return "";
        }
        return selected.toString();
    }

    private void handleViewEvent(PropertyChangeEvent event) {
        switch (event.getPropertyName()) {
            case NotesViewModel.NOTES_LOADED:
                rebuildList();
                rebuildTagFilter();
                handleCurrentSelectionMissing();
                break;
            case NotesViewModel.NOTE_SAVED:
                handleNoteSaved((Note) event.getNewValue());
                break;
            case NotesViewModel.NOTE_DELETED:
                handleNoteDeleted((String) event.getNewValue());
                break;
            case NotesViewModel.AGENT_EDITING:
                setNoteToolEditing(Boolean.TRUE.equals(event.getNewValue()));
                break;
            case NotesViewModel.ERROR:
                ownSaveInProgress = false;
                creatingNote = false;
                setStatus((String) event.getNewValue(), true);
                break;
            default:
                break;
        }
    }

    private void handleNoteSaved(Note note) {
        boolean foldersRefreshed = true;
        try { workspace.refresh(); }
        catch (IllegalStateException error) { foldersRefreshed = false; }
        boolean wasOwnSave = ownSaveInProgress;
        boolean wasCreating = creatingNote;
        ownSaveInProgress = false;
        creatingNote = false;
        Note previous = currentNote;
        boolean externalCurrent = !wasOwnSave && note.getId().equals(currentNoteId);
        boolean hasDiff = externalCurrent && previous != null
                && note.getId().equals(previous.getId())
                && showDiff(previous, note);
        if (wasOwnSave) {
            if (wasCreating) {
                loadNote(note);
                // A newly created note must stay visible even with an active search or tag filter.
                searchField.setText("");
                searchTimer.stop();
                suppressTagEvents = true;
                try { tagFilter.setSelectedItem(ALL_TAGS); }
                finally { suppressTagEvents = false; }
            }
            tagPicker.setSelectedTags(note.getTags());
            clearDiff();
            if (currentNoteId == null) {
                currentNoteId = note.getId();
            }
            currentNote = note;
            lastSavedId = note.getId();
            dirty = false;
            saveButton.setEnabled(false);
            deleteButton.setEnabled(true);
            setStatus("Note saved.", false);
        } else if (externalCurrent) {
            if (dirty) {
                setStatus("The assistant changed this note; your edits are unsaved.", true);
            } else {
                loadNote(note);
                setStatus(hasDiff
                        ? "Agent updated this note. Review the Changes tab."
                        : "Agent saved this note.", false);
            }
        }
        reloadList();
        if (wasCreating) {
            SwingUtilities.invokeLater(() -> {
                noteList.ensureIndexIsVisible(noteList.getSelectedIndex());
                markdownArea.requestFocusInWindow();
            });
        }
        updateAgentContext();
        if (!foldersRefreshed) {
            setStatus(
                    "Note saved, but folders could not be refreshed. Reopen the workspace to reload"
                        + " them.",
                    true);
        }
    }

    private void handleNoteDeleted(String noteId) {
        boolean wasCurrent = noteId.equals(currentNoteId);
        boolean wasDirty = dirty;
        if (wasCurrent) {
            clearDiff();
        }
        if (wasCurrent && !wasDirty) {
            clearEditor();
        } else if (wasCurrent) {
            currentNote = null;
            currentNoteId = null;
            deleteButton.setEnabled(false);
        }
        reloadList();
        if (wasCurrent) {
            if (wasDirty) {
                setStatus("This note was deleted; your edits are unsaved.", true);
            } else {
                setStatus("Note deleted.", false);
            }
        }
        updateAgentContext();
    }

    private void rebuildList() {
        String selectedId = currentNoteId;
        suppressSelection = true;
        try {
            listModel.clear();
            for (Note note :
                    ((interface_adapter.notes.NoteSort) sortOrder.getSelectedItem())
                            .apply(viewModel.getNotes())) {
                String folder = interface_adapter.notes.FolderController.ALL.equals(selectedFolder)
                        ? interface_adapter.notes.FolderController.INBOX : selectedFolder;
                if (workspace.includes(folder, note.getId())) {
                    listModel.addElement(note);
                }
            }
            if (selectedId != null) {
                for (int index = 0; index < listModel.size(); index++) {
                    if (listModel.get(index).getId().equals(selectedId)) {
                        noteList.setSelectedIndex(index);
                        break;
                    }
                }
            }
        } finally {
            suppressSelection = false;
        }
    }

    private void rebuildTagFilter() {
        String selected = selectedTag();
        suppressTagEvents = true;
        try {
            tagFilter.removeAllItems();
            tagFilter.addItem(ALL_TAGS);
            List<String> tags = viewModel.getTags();
            tagPicker.setAvailableTags(tags);
            for (String tag : tags) {
                tagFilter.addItem(tag);
            }
            boolean restored = false;
            for (int index = 0; index < tagFilter.getItemCount(); index++) {
                if (tagFilter.getItemAt(index).equals(selected)) {
                    tagFilter.setSelectedIndex(index);
                    restored = true;
                    break;
                }
            }
            if (!restored) {
                tagFilter.setSelectedIndex(0);
            }
        } finally {
            suppressTagEvents = false;
        }
    }

    private void handleCurrentSelectionMissing() {
        if (currentNoteId == null) {
            if (!dirty) {
                clearEditor();
                setStatus("Select a note or create a new one.", false);
            }
            return;
        }
        for (Note note : viewModel.getNotes()) {
            if (note.getId().equals(currentNoteId)) {
                if (!dirty) {
                    currentNote = note;
                }
                updateAgentContext();
                return;
            }
        }
        if (dirty) {
            setStatus(
                    "The selected note is not in the current results; your edits are unsaved.",
                    true);
            updateAgentContext();
        } else if (currentNoteId != null && currentNoteId.equals(lastSavedId)) {
            setStatus("Note saved.", false);
            updateAgentContext();
        } else {
            clearEditor();
            setStatus("Select a note or create a new one.", false);
        }
    }

    private void updateAgentContext() {
        if (notesAgentPanel != null) {
            notesAgentPanel.setContext(currentNote, dirty);
        }
        updateQuoteButton();
    }

    private void quoteSelection() {
        String text = selectedText();
        if (notesAgentPanel == null || currentNote == null
                || currentNote.getId() == null || currentNote.getId().isBlank()
                || text == null || text.isBlank()) {
            return;
        }
        if (!notesAgentPanel.isVisible()) {
            setAgentPaneVisible(true);
        }
        notesAgentPanel.addQuote(currentNote.getTitle(), text);
        setStatus("Quoted selection added to the agent chat.", false);
    }

    private void updateQuoteButton() {
        boolean canQuote = notesAgentPanel != null
                && currentNote != null
                && currentNote.getId() != null
                && !currentNote.getId().isBlank()
                && selectedText() != null;
        quoteButton.setEnabled(canQuote);
    }

    private String selectedText() {
        if (hasSelection(lastSelectionSource)) {
            return lastSelectionSource.getSelectedText();
        }
        if (hasSelection(markdownArea)) {
            return markdownArea.getSelectedText();
        }
        if (hasSelection(previewPane)) {
            return previewPane.getSelectedText();
        }
        return null;
    }

    private static boolean hasSelection(JTextComponent component) {
        if (component == null
                || component.getSelectionStart() == component.getSelectionEnd()) {
            return false;
        }
        String text = component.getSelectedText();
        return text != null && !text.isBlank();
    }

    private void setAgentPaneVisible(boolean visible) {
        if (notesAgentPanel == null) {
            return;
        }
        if (!java.awt.GraphicsEnvironment.isHeadless() && visible) {
            if (assistantDialog == null) {
                assistantDialog =
                        new javax.swing.JDialog(
                                SwingUtilities.getWindowAncestor(this), "Notes assistant");
                assistantDialog.setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
                assistantDialog.addWindowListener(
                        new java.awt.event.WindowAdapter() {
                            @Override
                            public void windowClosing(java.awt.event.WindowEvent event) {
                                setAgentPaneVisible(false);
                            }
                        });
                assistantDialog.setContentPane(notesAgentPanel);
                WorkspaceTheme.styleDialog(assistantDialog);
                ChatWindowSize.apply(assistantDialog, 960, 840);
                assistantDialog.setLocationRelativeTo(this);
            }
            assistantDialog.setVisible(true);
            assistantDialog.toFront();
        } else if (!visible && assistantDialog != null) {
            assistantDialog.setVisible(false);
        }
        notesAgentPanel.setVisible(visible);
        agentToggle.setSelected(visible);
        revalidate();
        repaint();
    }

    private void setPreviewVisible(boolean visible) {
        previewTabs.setVisible(visible);
        previewToggle.setSelected(visible);
        if (sourcePreview != null) {
            sourcePreview.setDividerLocation(visible ? 0.55 : 1.0);
        }
        revalidate();
        repaint();
    }

    private void showImagePreview() {
        previewTimer.stop();
        updatePreview();
        previewTabs.setSelectedIndex(0);
        setPreviewVisible(true);
        setStatus("Image inserted. Preview is open; save to keep the change.", false);
    }

    private void updatePreview() {
        String body = MarkdownRenderer.toHtml(markdownArea.getText());
        previewPane.setText("<html><head><style>"
                + "body { font-family: sans-serif; font-size: 13px; color: #1e293b; }"
                + "h1, h2, h3 { color: #0f172a; }"
                + "code { background-color: #f1f5f9; }"
                + "pre { background-color: #f1f5f9; padding: 8px; }"
                + "blockquote { color: #475569; }"
                + "</style></head><body>" + body + "</body></html>");
        previewPane.setCaretPosition(0);
    }

    private void setStatus(String message, boolean error) {
        statusLabel.setText(message == null || message.isBlank() ? " " : message);
        statusLabel.setForeground(error ? ERROR : MUTED);
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static final class NoteRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean selected, boolean focused) {
            super.getListCellRendererComponent(list, value, index, selected, focused);
            if (value instanceof Note) {
                Note note = (Note) value;
                List<String> tags = note.getTags();
                String tagText;
                if (tags.isEmpty()) {
                    tagText = "";
                } else if (tags.size() <= 2) {
                    tagText = String.join(" · ", tags);
                } else {
                    tagText = tags.get(0) + " · " + tags.get(1) + " +" + (tags.size() - 2);
                }
                String meta = tagText.isEmpty()
                        ? UPDATED_FORMAT.format(note.getUpdatedAt())
                        : escapeHtml(tagText) + " · " + UPDATED_FORMAT.format(note.getUpdatedAt());
                String title = note.getTitle();
                if (title.length() > 38) {
                    title = title.substring(0, 37) + "…";
                }
                setText("<html><b>" + escapeHtml(title) + "</b><br>"
                        + "<font color='#64748b'>" + meta + "</font></html>");
                setToolTipText(
                        note.getTitle() + (tags.isEmpty() ? "" : "\n" + String.join(", ", tags)));
                setIcon(new WorkspaceIcon("notes", 18, WorkspaceTheme.ACCENT));
                setIconTextGap(8);
                setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            }
            return this;
        }
    }
}
