package view;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.util.function.IntFunction;

/** A bounded, keyboard-accessible number wheel with no text-entry editor. */
final class NumberWheel extends JPanel {
    private final SpinnerNumberModel model;
    private final JButton previous = new JButton();
    private final JButton selected = new JButton();
    private final JButton next = new JButton();
    private final IntFunction<String> format;

    NumberWheel(String name, int value, int minimum, int maximum, IntFunction<String> format) {
        super(new BorderLayout(0, 8));
        this.format = format;
        model = new SpinnerNumberModel(value, minimum, maximum, 1);
        setOpaque(false);
        add(WorkspaceTheme.label(name, 12, WorkspaceTheme.MUTED), BorderLayout.NORTH);
        JPanel values = WorkspaceTheme.transparent(new GridLayout(3, 1, 0, 3));
        previous.setForeground(WorkspaceTheme.MUTED);
        next.setForeground(WorkspaceTheme.MUTED);
        selected.setBackground(WorkspaceTheme.TINT);
        selected.setForeground(WorkspaceTheme.ACCENT);
        selected.setFont(selected.getFont().deriveFont(java.awt.Font.BOLD, 20f));
        selected.setBorder(BorderFactory.createLineBorder(WorkspaceTheme.ACCENT));
        for (JButton button : new JButton[] {previous, selected, next}) {
            button.setPreferredSize(new Dimension(82, 38));
            button.addMouseWheelListener(event -> {
                step(event.getWheelRotation());
                event.consume();
            });
            values.add(button);
        }
        previous.getAccessibleContext().setAccessibleName("Previous " + name);
        next.getAccessibleContext().setAccessibleName("Next " + name);
        selected.getAccessibleContext().setAccessibleName(name);
        selected.setToolTipText("Scroll or use the up/down arrow keys");
        previous.addActionListener(event -> step(-1));
        next.addActionListener(event -> step(1));
        bind("UP", -1);
        bind("DOWN", 1);
        add(values, BorderLayout.CENTER);
        model.addChangeListener(event -> render());
        addMouseWheelListener(
                event -> {
                    step(event.getWheelRotation());
                    event.consume();
                });
        render();
    }

    private void bind(String key, int direction) {
        selected.getInputMap().put(KeyStroke.getKeyStroke(key), key);
        selected.getActionMap().put(key, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { step(direction); }
        });
    }

    void step(int amount) {
        if (!isEnabled()) {
            return;
        }
        int min = ((Number) model.getMinimum()).intValue();
        int max = ((Number) model.getMaximum()).intValue();
        model.setValue((int) Math.max(min, Math.min(max, (long) value() + amount)));
    }

    int value() { return model.getNumber().intValue(); }

    void setValue(int value) {
        int min = ((Number) model.getMinimum()).intValue();
        int max = ((Number) model.getMaximum()).intValue();
        if (value < min || value > max) {
            throw new IllegalArgumentException("Value outside wheel range");
        }
        model.setValue(value);
    }

    void setMaximum(int maximum) {
        if (value() > maximum) {
            model.setValue(maximum);
        }
        model.setMaximum(maximum);
        render();
    }

    void onChange(Runnable listener) { model.addChangeListener(event -> listener.run()); }

    private void render() {
        Object before = model.getPreviousValue();
        Object after = model.getNextValue();
        previous.setText(before == null ? "—" : format.apply(((Number) before).intValue()));
        selected.setText(format.apply(value()));
        selected.getAccessibleContext().setAccessibleDescription(format.apply(value()));
        next.setText(after == null ? "—" : format.apply(((Number) after).intValue()));
        previous.setEnabled(isEnabled() && before != null);
        selected.setEnabled(isEnabled());
        next.setEnabled(isEnabled() && after != null);
    }

    @Override public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (model != null) {
            render();
        }
    }
}
