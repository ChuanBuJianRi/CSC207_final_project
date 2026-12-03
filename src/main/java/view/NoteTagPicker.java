package view;

import use_case.notes.NoteTags;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Reusable tag selection UI; selection is local until the note is saved. */
final class NoteTagPicker extends JPanel {
    private final JButton choose = new JButton("Tags ▾");
    private final JLabel summary = WorkspaceTheme.label("No tags", 12, WorkspaceTheme.MUTED);
    private final JPopupMenu popup = new JPopupMenu();
    private final DefaultListModel<String> model = new DefaultListModel<>();
    final JList<String> choices = new JList<>(model);
    final JTextField newTag = new JTextField();
    private final JLabel feedback = WorkspaceTheme.label(
            "Click to select or remove multiple tags", 11, WorkspaceTheme.MUTED);
    private final List<String> selected = new ArrayList<>();
    private List<String> available = List.of();
    private Runnable changed = () -> { };

    NoteTagPicker() {
        super(new BorderLayout(10, 0));
        setOpaque(false);
        choose.getAccessibleContext().setAccessibleName("Choose note tags");
        summary.getAccessibleContext().setAccessibleName("Selected note tags");
        add(choose, BorderLayout.WEST);
        add(summary, BorderLayout.CENTER);
        choices.getAccessibleContext().setAccessibleName("Available note tags");
        choices.setFixedCellHeight(32);
        choices.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        choices.setCellRenderer((list, value, index, highlighted, focused) -> {
            JCheckBox check = new JCheckBox(value, contains(value));
            check.setOpaque(true);
            check.setBackground(highlighted ? WorkspaceTheme.TINT : WorkspaceTheme.SURFACE);
            check.setForeground(WorkspaceTheme.INK);
            check.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
            return check;
        });
        choices.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent event) {
                int index = choices.locationToIndex(event.getPoint());
                if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 1 && index >= 0
                        && choices.getCellBounds(index, index).contains(event.getPoint())) {
                    toggle(model.get(index));
                }
            }
        });
        choices.getInputMap().put(KeyStroke.getKeyStroke("SPACE"), "toggleTag");
        choices.getActionMap().put("toggleTag", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                if (choices.getSelectedValue() != null) {
                    toggle(choices.getSelectedValue());
                }
            }
        });
        newTag.putClientProperty("JTextField.placeholderText", "Create a new tag…");
        newTag.getAccessibleContext().setAccessibleName("New note tag");
        JButton add = new JButton("Add");
        add.addActionListener(event -> addTag());
        newTag.addActionListener(event -> addTag());
        JPanel creation = WorkspaceTheme.transparent(new BorderLayout(6, 0));
        creation.add(newTag, BorderLayout.CENTER);
        creation.add(add, BorderLayout.EAST);
        JScrollPane scroll = new JScrollPane(choices);
        scroll.setPreferredSize(new Dimension(300, 192));
        scroll.getVerticalScrollBar().setUnitIncrement(32);
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        content.add(creation, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        JPanel bottom = WorkspaceTheme.transparent(new BorderLayout(6, 0));
        JButton done = new JButton("Done");
        done.addActionListener(event -> popup.setVisible(false));
        bottom.add(feedback, BorderLayout.CENTER);
        bottom.add(done, BorderLayout.EAST);
        content.add(bottom, BorderLayout.SOUTH);
        popup.setLayout(new BorderLayout());
        popup.add(content);
        choose.addActionListener(event -> {
            feedback.setText(model.isEmpty()
                    ? "Create your first tag above" : "Click to select or remove multiple tags");
            popup.show(choose, 0, choose.getHeight());
            choices.requestFocusInWindow();
        });
    }

    void setChangeListener(Runnable listener) { changed = listener; }
    List<String> getSelectedTags() { return List.copyOf(selected); }
    void setSelectedTags(List<String> tags) {
        selected.clear();
        selected.addAll(NoteTags.normalize(tags));
        rebuildChoices();
        updateSummary();
    }
    void setAvailableTags(List<String> tags) {
        available = List.copyOf(tags);
        rebuildChoices();
    }
    @Override public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (choose != null) {
            choose.setEnabled(enabled);
            summary.setEnabled(enabled);
            if (!enabled) {
                popup.setVisible(false);
            }
        }
    }
    private boolean contains(String tag) {
        return selected.stream().anyMatch(value -> value.equalsIgnoreCase(tag));
    }
    private void toggle(String tag) {
        if (contains(tag)) {
            selected.removeIf(value -> value.equalsIgnoreCase(tag));
        } else {
            if (selected.size() >= NoteTags.MAX_TAGS) {
                feedback.setText("Choose up to " + NoteTags.MAX_TAGS + " tags");
                return;
            }
            selected.add(tag);
        }
        feedback.setText("Click to select or remove multiple tags");
        updateSummary();
        changed.run();
    }
    private void addTag() {
        String tag = newTag.getText().strip();
        if (tag.isEmpty() || tag.length() > NoteTags.MAX_TAG_LENGTH || tag.contains(",")) {
            feedback.setText("Use 1–32 characters, without commas");
            return;
        }
        for (int index = 0; index < model.size(); index++) {
            if (model.get(index).equalsIgnoreCase(tag)) {
                tag = model.get(index);
                break;
            }
        }
        if (!contains(tag)) {
            toggle(tag);
        }
        if (contains(tag)) {
            rebuildChoices();
            choices.setSelectedValue(tag, true);
            newTag.setText("");
        }
    }
    private void rebuildChoices() {
        TreeSet<String> tags = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        tags.addAll(available);
        tags.addAll(selected);
        model.clear();
        tags.forEach(model::addElement);
    }
    private void updateSummary() {
        summary.setText(selected.isEmpty() ? "No tags" : String.join("  ·  ", selected));
        summary.setToolTipText(selected.isEmpty()
                ? "Choose existing tags or create a new one" : String.join(", ", selected));
        choices.repaint();
    }
}
