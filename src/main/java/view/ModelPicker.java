package view;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Image;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicComboBoxEditor;

/** Branded model menu, with an editable model ID for custom endpoints. */
final class ModelPicker extends JComboBox<String> {
    private static final Map<String, Icon> ICONS = new HashMap<>();

    ModelPicker() {
        super(AgentModels.MODELS);
        setEditable(true);
        setPreferredSize(new Dimension(280, 42));
        getAccessibleContext().setAccessibleName("AI model");
        setToolTipText("Choose a model, or enter a custom model ID");
        setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                     boolean selected, boolean focused) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
                String model = String.valueOf(value);
                label.setText(brand(model) + "  ·  " + model);
                label.setIcon(icon(model));
                label.setIconTextGap(12);
                label.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
                return label;
            }
        });
        setEditor(new BrandedEditor());
    }

    @Override public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (getEditor() instanceof BrandedEditor) {
            ((BrandedEditor) getEditor()).setEnabled(enabled);
        }
    }

    static String brand(String model) {
        String value = model.toLowerCase(Locale.ROOT);
        if (value.contains("gpt")
                || value.startsWith("o1")
                || value.startsWith("o3")
                || value.startsWith("o4")) {
            return "ChatGPT";
        }
        if (value.contains("gemini")) {
            return "Gemini";
        }
        if (value.contains("claude")) {
            return "Claude";
        }
        if (value.contains("deepseek")) {
            return "DeepSeek";
        }
        return "Custom model";
    }

    static Icon icon(String model) {
        String name = brand(model);
        return ICONS.computeIfAbsent(
                name,
                key -> {
                    String asset = "ChatGPT".equals(key) ? "openai" : key.toLowerCase(Locale.ROOT);
                    java.net.URL url =
                            ModelPicker.class.getResource("/view/models/" + asset + ".png");
                    if (url == null) {
                        return javax.swing.UIManager.getIcon("Tree.leafIcon");
                    }
                    return new ImageIcon(
                            new ImageIcon(url)
                                    .getImage()
                                    .getScaledInstance(24, 24, Image.SCALE_SMOOTH));
                });
    }

    private static final class BrandedEditor extends BasicComboBoxEditor {
        private final JPanel container = new JPanel(new BorderLayout(10, 0));
        private final JLabel mark = new JLabel();

        BrandedEditor() {
            container.setOpaque(false);
            container.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 2));
            editor.setBorder(BorderFactory.createEmptyBorder());
            editor.setOpaque(false);
            editor.getAccessibleContext().setAccessibleName("Model ID");
            container.add(mark, BorderLayout.WEST);
            container.add(editor, BorderLayout.CENTER);
            editor.getDocument().addDocumentListener(new DocumentListener() {
                public void insertUpdate(DocumentEvent event) { refresh(); }
                public void removeUpdate(DocumentEvent event) { refresh(); }
                public void changedUpdate(DocumentEvent event) { refresh(); }
            });
            refresh();
        }

        private void refresh() {
            mark.setIcon(icon(editor.getText()));
            mark.setToolTipText(brand(editor.getText()));
        }

        private void setEnabled(boolean enabled) {
            editor.setEnabled(enabled);
            mark.setEnabled(enabled);
        }

        @Override public Component getEditorComponent() { return container; }
    }
}
