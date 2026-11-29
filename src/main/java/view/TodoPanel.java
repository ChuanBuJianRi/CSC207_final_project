package view;

import entity.Task;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoViewModel;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.beans.PropertyChangeEvent;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

public final class TodoPanel extends JPanel {
    private final JTextField titleField = new JTextField(24);
    private final JTextField searchField = new JTextField(16);
    private final JComboBox<StatusFilter> statusFilter = new JComboBox<>(StatusFilter.values());
    private final DefaultListModel<Task> tasks = new DefaultListModel<>();
    private final JList<Task> taskList = new JList<>(tasks);
    private final JLabel counts = new JLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JButton editButton = new JButton("Edit");
    private final JButton deleteButton = new JButton("Delete");
    private final JButton completeButton = new JButton("Complete");
    private final TodoViewModel viewModel;

    public TodoPanel(TodoController controller, TodoViewModel viewModel) {
        super(new BorderLayout(0, 12));
        this.viewModel = viewModel;
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JLabel heading = new JLabel("Tasks");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 24f));
        JPanel overview = new JPanel(new BorderLayout(12, 0));
        overview.add(heading, BorderLayout.WEST);
        overview.add(counts, BorderLayout.EAST);

        JLabel titleLabel = new JLabel("New task");
        titleLabel.setLabelFor(titleField);
        JButton addButton = new JButton("Add");
        addButton.addActionListener(event -> controller.addTask(titleField.getText()));
        titleField.addActionListener(event -> controller.addTask(titleField.getText()));

        JLabel searchLabel = new JLabel("Search");
        searchLabel.setLabelFor(searchField);
        statusFilter.getAccessibleContext().setAccessibleName("Task status filter");
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        filters.add(searchLabel);
        filters.add(searchField);
        filters.add(statusFilter);

        JPanel header = new JPanel(new BorderLayout(8, 12));
        header.add(overview, BorderLayout.NORTH);
        header.add(titleLabel, BorderLayout.WEST);
        header.add(titleField, BorderLayout.CENTER);
        header.add(addButton, BorderLayout.EAST);
        header.add(filters, BorderLayout.SOUTH);

        taskList.getAccessibleContext().setAccessibleName("Tasks");
        taskList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        taskList.setVisibleRowCount(8);
        taskList.setFixedCellHeight(36);
        taskList.setCellRenderer(new TaskRow());

        taskList.addListSelectionListener(event -> updateActions());
        completeButton.addActionListener(event -> {
            Task selected = taskList.getSelectedValue();
            if (selected != null) {
                controller.completeTask(selected.getId());
            }
        });
        editButton.addActionListener(event -> {
            Task selected = taskList.getSelectedValue();
            if (selected != null) {
                String title = (String) JOptionPane.showInputDialog(this, "Task title", "Edit task",
                        JOptionPane.PLAIN_MESSAGE, null, null, selected.getTitle());
                if (title != null) {
                    controller.editTask(selected.getId(), title);
                }
            }
        });
        deleteButton.addActionListener(event -> {
            Task selected = taskList.getSelectedValue();
            if (selected != null && showDeleteDialog(selected)) {
                controller.deleteTask(selected.getId());
            }
        });

        JPanel management = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        management.add(editButton);
        management.add(deleteButton);
        JPanel actions = new JPanel(new BorderLayout(8, 0));
        actions.add(management, BorderLayout.WEST);
        actions.add(feedback, BorderLayout.CENTER);
        actions.add(completeButton, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
        add(new JScrollPane(taskList), BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);
        viewModel.addPropertyChangeListener(this::updateView);
        statusFilter.addActionListener(event -> renderTasks());
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                renderTasks();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                renderTasks();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                renderTasks();
            }
        });
        renderTasks();
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                controller.loadTasks();
            }
        });
    }

    /**
     * Confirms a deletion requested by either the Swing tab or the Agent worker.
     */
    public boolean confirmDeletion(Task task) {
        if (SwingUtilities.isEventDispatchThread()) {
            return showDeleteDialog(task);
        }
        FutureTask<Boolean> confirmation = new FutureTask<>(() -> showDeleteDialog(task));
        SwingUtilities.invokeLater(confirmation);
        try {
            return confirmation.get();
        } catch (InterruptedException exception) {
            confirmation.cancel(false);
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException exception) {
            throw new IllegalStateException("Could not confirm task deletion.", exception);
        }
    }

    private boolean showDeleteDialog(Task task) {
        Object[] options = {"Delete", "Cancel"};
        String message = "Permanently delete this task?\n\n"
                + task.getTitle() + "\nTask ID: " + task.getId();
        return JOptionPane.showOptionDialog(this, message, "Delete task", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[1]) == 0;
    }

    private void updateView(PropertyChangeEvent event) {
        switch (event.getPropertyName()) {
            case TodoViewModel.TASKS_LOADED:
                renderTasks();
                feedback.setText(" ");
                break;
            case TodoViewModel.TASK_ADDED:
                renderTasks();
                titleField.setText("");
                feedback.setText("Task added.");
                titleField.requestFocusInWindow();
                break;
            case TodoViewModel.TASK_CHANGED:
                renderTasks();
                feedback.setText((String) event.getNewValue());
                break;
            case TodoViewModel.ERROR:
                feedback.setText((String) event.getNewValue());
                break;
            default:
                break;
        }
    }

    private void renderTasks() {
        Task selected = taskList.getSelectedValue();
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        StatusFilter filter = (StatusFilter) statusFilter.getSelectedItem();
        int selectedIndex = -1;
        int pending = 0;
        int done = 0;
        tasks.clear();

        for (Task task : viewModel.getTasks()) {
            if (task.isCompleted()) {
                done++;
            } else {
                pending++;
            }
            if (filter.matches(task) && task.getTitle().toLowerCase(Locale.ROOT).contains(query)) {
                if (selected != null && selected.getId().equals(task.getId())) {
                    selectedIndex = tasks.size();
                }
                tasks.addElement(task);
            }
        }

        taskList.setSelectedIndex(selectedIndex);
        String summary = pending + " pending  ·  " + done + " done";
        if (pending + done == 0) {
            counts.setText("No tasks yet");
        } else if (tasks.isEmpty()) {
            counts.setText("No matching tasks  ·  " + summary);
        } else {
            counts.setText(summary + "  ·  " + tasks.size() + " shown");
        }
        updateActions();
    }

    private void updateActions() {
        Task selected = taskList.getSelectedValue();
        editButton.setEnabled(selected != null);
        deleteButton.setEnabled(selected != null);
        completeButton.setEnabled(selected != null && !selected.isCompleted());
    }

    private static final class TaskRow extends JPanel implements ListCellRenderer<Task> {
        private final JLabel title = new JLabel();
        private final JLabel status = new JLabel();

        private TaskRow() {
            super(new BorderLayout(12, 0));
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            title.putClientProperty("html.disable", Boolean.TRUE);
            add(title, BorderLayout.CENTER);
            add(status, BorderLayout.EAST);
        }

        @Override
        public void validate() {
            // A renderer can be painted before it has a native peer.
            doLayout();
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Task> list, Task task, int index,
                                                      boolean selected, boolean focused) {
            setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            title.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            status.setForeground(title.getForeground());
            title.setText(task.getTitle());
            status.setText(task.isCompleted() ? "Done" : "Pending");
            status.setFont(list.getFont().deriveFont(Font.BOLD));
            return this;
        }
    }

    private enum StatusFilter {
        ALL("All tasks"),
        PENDING("Pending"),
        DONE("Done");

        private final String label;

        StatusFilter(String label) {
            this.label = label;
        }

        boolean matches(Task task) {
            return this == ALL || task.isCompleted() == (this == DONE);
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
