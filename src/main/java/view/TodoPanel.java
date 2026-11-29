package view;

import entity.Task;
import entity.TaskDetails;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoViewModel;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.JToggleButton;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.beans.PropertyChangeEvent;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

public final class TodoPanel extends JPanel {
    private static final String TASK_LIST = "taskList";
    private static final String TASK_DETAILS = "taskDetails";
    private static final Color ACCENT = new Color(34, 73, 142);

    private final CardLayout pages = new CardLayout();
    private final JPanel listPage = new JPanel(new BorderLayout(0, 12));
    private final JTextField titleField = new JTextField(24);
    private final JTextField searchField = new JTextField(16);
    private final JComboBox<StatusFilter> statusFilter = new JComboBox<>(StatusFilter.values());
    private final JTextField tagFilter = new JTextField(10);
    private final JComboBox<TodoSchedule.Order> sort = new JComboBox<>(TodoSchedule.Order.values());
    private final DefaultListModel<Task> tasks = new DefaultListModel<>();
    private final JList<Task> taskList = new JList<>(tasks);
    private final JLabel counts = new JLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JButton detailsButton = new JButton("Details");
    private final JButton startButton = new JButton("Start");
    private final JButton editButton = new JButton("Edit");
    private final JButton deleteButton = new JButton("Delete");
    private final JButton completeButton = new JButton("Complete");
    private final TodoViewModel viewModel;
    private final TodoDetailsPanel detailsPanel;
    private final Timer countdownRefresh = new Timer(15_000, event -> renderTasks());
    private TodoSchedule.View view = TodoSchedule.View.ALL;
    private boolean rendering;
    private String detailsId;

    public TodoPanel(TodoController controller, TodoViewModel viewModel) {
        this.viewModel = viewModel;
        setLayout(pages);
        listPage.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        detailsPanel = new TodoDetailsPanel(controller, this::showTaskList);

        JLabel heading = new JLabel("Tasks");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 24f));
        JPanel overview = new JPanel(new BorderLayout(12, 0));
        overview.add(heading, BorderLayout.WEST);
        overview.add(counts, BorderLayout.EAST);

        JPanel quickViews = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 5));
        ButtonGroup quickViewGroup = new ButtonGroup();
        for (TodoSchedule.View choice : TodoSchedule.View.values()) {
            JToggleButton button = new JToggleButton(choice.toString(), choice == view);
            button.addActionListener(event -> {
                view = choice;
                renderTasks();
            });
            quickViewGroup.add(button);
            quickViews.add(button);
        }
        overview.add(quickViews, BorderLayout.SOUTH);

        JLabel titleLabel = new JLabel("New task");
        titleLabel.setLabelFor(titleField);
        JButton addButton = primaryButton("Add");
        addButton.addActionListener(event -> controller.addTask(titleField.getText()));
        titleField.addActionListener(event -> controller.addTask(titleField.getText()));

        JLabel searchLabel = new JLabel("Search");
        searchLabel.setLabelFor(searchField);
        statusFilter.getAccessibleContext().setAccessibleName("Task status filter");
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        filters.add(searchLabel);
        filters.add(searchField);
        filters.add(statusFilter);
        JLabel tagLabel = new JLabel("Tag");
        tagLabel.setLabelFor(tagFilter);
        filters.add(tagLabel);
        filters.add(tagFilter);
        JLabel sortLabel = new JLabel("Sort");
        sortLabel.setLabelFor(sort);
        filters.add(sortLabel);
        filters.add(sort);

        JPanel header = new JPanel(new BorderLayout(8, 12));
        header.add(overview, BorderLayout.NORTH);
        header.add(titleLabel, BorderLayout.WEST);
        header.add(titleField, BorderLayout.CENTER);
        header.add(addButton, BorderLayout.EAST);
        header.add(filters, BorderLayout.SOUTH);

        taskList.getAccessibleContext().setAccessibleName("Tasks");
        taskList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        taskList.setVisibleRowCount(8);
        taskList.setFixedCellHeight(54);
        taskList.setCellRenderer(new TaskRow());
        detailsButton.addActionListener(event -> openDetails());
        bind(taskList, JComponent.WHEN_FOCUSED, "ENTER", "openTaskDetails", this::openDetails);
        bind(detailsPanel, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, "ESCAPE", "backToTasks",
                this::showTaskList);
        taskList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
                    int index = taskList.locationToIndex(event.getPoint());
                    Rectangle row = index < 0 ? null : taskList.getCellBounds(index, index);
                    if (row != null && row.contains(event.getPoint())) {
                        taskList.setSelectedIndex(index);
                        openDetails();
                    }
                }
            }
        });

        taskList.addListSelectionListener(event -> {
            if (!rendering && !event.getValueIsAdjusting()) {
                showSelection();
            }
        });
        startButton.addActionListener(event -> {
            Task selected = taskList.getSelectedValue();
            if (selected != null) {
                controller.startTask(selected.getId());
            }
        });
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
        management.add(startButton);
        management.add(detailsButton);
        JPanel actions = new JPanel(new BorderLayout(8, 0));
        actions.add(management, BorderLayout.WEST);
        actions.add(feedback, BorderLayout.CENTER);
        actions.add(completeButton, BorderLayout.EAST);

        JScrollPane listScroll = new JScrollPane(taskList);
        listPage.add(header, BorderLayout.NORTH);
        listPage.add(listScroll, BorderLayout.CENTER);
        listPage.add(actions, BorderLayout.SOUTH);
        add(listPage, TASK_LIST);
        add(detailsPanel, TASK_DETAILS);
        pages.show(this, TASK_LIST);
        viewModel.addPropertyChangeListener(this::updateView);
        statusFilter.addActionListener(event -> renderTasks());
        sort.addActionListener(event -> renderTasks());
        DocumentListener filterChanged = new DocumentListener() {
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
        };
        searchField.getDocument().addDocumentListener(filterChanged);
        tagFilter.getDocument().addDocumentListener(filterChanged);
        renderTasks();
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                controller.loadTasks();
                if (isShowing()) {
                    countdownRefresh.start();
                }
            }

            @Override
            public void componentHidden(ComponentEvent event) {
                countdownRefresh.stop();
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
                String update = (String) event.getNewValue();
                feedback.setText(update);
                if (detailsId != null) {
                    detailsPanel.setFeedback(update);
                }
                break;
            case TodoViewModel.TASK_PLANNED:
                detailsPanel.markSaved(((Task) event.getNewValue()).getId());
                renderTasks();
                feedback.setText("Task details saved.");
                break;
            case TodoViewModel.ERROR:
                String message = (String) event.getNewValue();
                feedback.setText(message);
                if (detailsId != null) {
                    detailsPanel.setFeedback(message);
                }
                break;
            default:
                break;
        }
    }

    private void renderTasks() {
        Task selected = taskList.getSelectedValue();
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        String tag = tagFilter.getText().strip();
        StatusFilter filter = (StatusFilter) statusFilter.getSelectedItem();
        TodoSchedule.Order order = (TodoSchedule.Order) sort.getSelectedItem();
        ZonedDateTime now = ZonedDateTime.now();
        List<Task> matches = new ArrayList<>();
        int pending = 0;
        int active = 0;
        int done = 0;

        for (Task task : viewModel.getTasks()) {
            if (task.isCompleted()) {
                done++;
            } else if (task.getStartedAt() != null) {
                active++;
            } else {
                pending++;
            }
            if (view.matches(task, now) && filter.matches(task)
                    && (tag.isEmpty() || task.getDetails().hasTag(tag))
                    && task.getTitle().toLowerCase(Locale.ROOT).contains(query)) {
                matches.add(task);
            }
        }

        matches.sort(order.comparator());
        rendering = true;
        try {
            tasks.clear();
            tasks.addAll(matches);
            if (selected != null) {
                for (int index = 0; index < matches.size(); index++) {
                    if (selected.getId().equals(matches.get(index).getId())) {
                        taskList.setSelectedIndex(index);
                        break;
                    }
                }
            }
        } finally {
            rendering = false;
        }
        String summary = pending + " pending  ·  " + active + " in progress  ·  " + done + " done";
        if (pending + active + done == 0) {
            counts.setText("No tasks yet");
        } else if (tasks.isEmpty()) {
            counts.setText("No matching tasks  ·  " + summary);
        } else {
            counts.setText(summary + "  ·  " + tasks.size() + " shown");
        }
        showSelection();
        refreshDetails();
    }

    private void openDetails() {
        Task selected = taskList.getSelectedValue();
        if (selected == null) {
            return;
        }
        detailsId = selected.getId();
        detailsPanel.showTask(selected);
        pages.show(this, TASK_DETAILS);
        detailsPanel.focusBack();
    }

    private void showTaskList() {
        detailsId = null;
        detailsPanel.showTask(null);
        pages.show(this, TASK_LIST);
        taskList.requestFocusInWindow();
    }

    private void refreshDetails() {
        if (detailsId == null) {
            return;
        }
        for (Task task : viewModel.getTasks()) {
            if (detailsId.equals(task.getId())) {
                detailsPanel.showTask(task);
                return;
            }
        }
        showTaskList();
    }

    private void showSelection() {
        Task selected = taskList.getSelectedValue();
        detailsButton.setEnabled(selected != null);
        editButton.setEnabled(selected != null);
        deleteButton.setEnabled(selected != null);
        completeButton.setEnabled(selected != null && !selected.isCompleted());
        startButton.setEnabled(selected != null && !selected.isCompleted() && selected.getStartedAt() == null);
    }

    static JButton primaryButton(String text) {
        JButton button = new JButton(text);
        button.setBackground(ACCENT);
        button.setForeground(Color.WHITE);
        button.setOpaque(true);
        button.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ACCENT),
                BorderFactory.createEmptyBorder(7, 14, 7, 14)));
        return button;
    }

    private static void bind(JComponent component, int condition, String key, String name, Runnable action) {
        component.getInputMap(condition).put(KeyStroke.getKeyStroke(key), name);
        component.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
    }

    private static final class TaskRow extends JPanel implements ListCellRenderer<Task> {
        private final JLabel title = new JLabel();
        private final JLabel tags = new JLabel();
        private final JLabel status = new JLabel("", JLabel.TRAILING);
        private final JLabel time = new JLabel("", JLabel.TRAILING);
        private final JPanel description = new JPanel(new BorderLayout(0, 2));
        private final JPanel schedule = new JPanel(new BorderLayout(0, 2));

        private TaskRow() {
            super(new BorderLayout(14, 0));
            description.setOpaque(false);
            schedule.setOpaque(false);
            title.putClientProperty("html.disable", Boolean.TRUE);
            tags.putClientProperty("html.disable", Boolean.TRUE);
            description.add(title, BorderLayout.CENTER);
            description.add(tags, BorderLayout.SOUTH);
            schedule.add(status, BorderLayout.CENTER);
            schedule.add(time, BorderLayout.SOUTH);
            add(description, BorderLayout.CENTER);
            add(schedule, BorderLayout.EAST);
        }

        @Override
        public void validate() {
            // A renderer can be painted before it has a native peer.
            doLayout();
            description.doLayout();
            schedule.doLayout();
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Task> list, Task task, int index,
                                                      boolean selected, boolean focused) {
            Color background = selected ? list.getSelectionBackground() : list.getBackground();
            Color foreground = selected ? list.getSelectionForeground() : list.getForeground();
            setBackground(background);
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, list.getBackground().darker()),
                    BorderFactory.createEmptyBorder(5, 14, 5, 14)));
            title.setForeground(foreground);
            title.setFont(list.getFont().deriveFont(Font.BOLD));
            title.setText(task.getTitle());
            tags.setForeground(foreground);
            tags.setFont(list.getFont().deriveFont(Font.PLAIN));
            String tagText = task.getDetails().getTags();
            tags.setText(tagText);
            tags.setVisible(!tagText.isBlank());
            status.setForeground(foreground);
            time.setForeground(foreground);
            String state = task.isCompleted() ? "Done" : task.getStartedAt() == null ? "Pending" : "In progress";
            TaskDetails.Priority priority = task.getDetails().getPriority();
            if (priority != TaskDetails.Priority.NORMAL) {
                state += "  ·  " + priority;
            }
            String relativeTime = TodoSchedule.timeLabel(task, ZonedDateTime.now());
            status.setText(state);
            status.setFont(list.getFont().deriveFont(Font.BOLD));
            time.setText(relativeTime);
            time.setVisible(!relativeTime.isEmpty());
            return this;
        }
    }

    private enum StatusFilter {
        ALL("All tasks"),
        PENDING("Pending"),
        DONE("Done"),
        IN_PROGRESS("In progress");

        private final String label;

        StatusFilter(String label) {
            this.label = label;
        }

        boolean matches(Task task) {
            switch (this) {
                case PENDING:
                    return !task.isCompleted() && task.getStartedAt() == null;
                case IN_PROGRESS:
                    return !task.isCompleted() && task.getStartedAt() != null;
                case DONE:
                    return task.isCompleted();
                default:
                    return true;
            }
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
