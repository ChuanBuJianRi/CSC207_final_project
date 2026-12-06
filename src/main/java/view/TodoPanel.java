package view;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoViewModel;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.beans.PropertyChangeEvent;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.Function;

public final class TodoPanel extends JPanel {
    private static final int ROW_INSET = 18;
    private static final int CHECK_SIZE = 24;
    private static final int COLUMN_GAP = 14;
    private static final int DUE_COLUMN_WIDTH = 190;
    private static final Map<TaskDetails.Priority, CardColors> PRIORITY_COLORS = Map.of(
            TaskDetails.Priority.HIGH, new CardColors(new Color(255, 239, 229), new Color(207, 113, 65)),
            TaskDetails.Priority.NORMAL, new CardColors(new Color(235, 243, 255), new Color(105, 149, 222)),
            TaskDetails.Priority.LOW, new CardColors(new Color(231, 246, 240), new Color(64, 145, 115)));
    private static final CardColors COMPLETED_COLORS =
            new CardColors(new Color(239, 242, 247), new Color(184, 196, 214));
    private static final String TASK_LIST = "taskList";
    private static final String TASK_DETAILS = "taskDetails";

    private final CardLayout pages = new CardLayout();
    private final JPanel listPage = new JPanel(new BorderLayout(0, 12));
    private final TodoDetailsPanel detailsPage;
    private final Function<Component, TodoDetailsPanel.UnsavedDecision> unsavedPrompt;
    private final JButton detailsButton = new JButton("Details");
    private final JButton startButton = new JButton("Start");
    private final JTextField tagFilter = new JTextField(10);
    private final Timer countdownRefresh = new Timer(15_000, event -> renderTasks());
    private TodoSchedule.View scheduleView = TodoSchedule.View.ALL;
    private String detailsId;

    private final JButton newDue = new JButton("Set due date");
    private Instant pendingDue;
    private final TodoController controller;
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
    private final JComboBox<interface_adapter.todo.TaskSort> sortOrder =
            new JComboBox<>(interface_adapter.todo.TaskSort.values());
    private interface_adapter.preferences.PreferencesController preferences;
    private boolean restoringPreferences;

    public TodoPanel(TodoController controller, TodoViewModel viewModel) {
        this(controller, viewModel, TodoDetailsPanel::askAboutUnsavedChanges);
    }

    TodoPanel(TodoController controller, TodoViewModel viewModel,
              Function<Component, TodoDetailsPanel.UnsavedDecision> unsavedPrompt) {
        setLayout(pages);
        this.unsavedPrompt = unsavedPrompt;
        this.viewModel = viewModel;
        this.controller = controller;
        detailsPage = new TodoDetailsPanel(controller, this::closeDetails);
        listPage.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        listPage.setOpaque(false);

        JLabel heading = new JLabel("My day");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 24f));
        JPanel overview = new JPanel(new BorderLayout(12, 0));
        JPanel headingText = WorkspaceTheme.transparent(new java.awt.GridLayout(0, 1, 0, 8));
        headingText.add(heading);
        overview.add(headingText, BorderLayout.WEST);
        overview.add(counts, BorderLayout.EAST);

        JLabel titleLabel = new JLabel("New task");
        titleLabel.setLabelFor(titleField);
        titleField.putClientProperty(
                "JTextField.placeholderText", "What would you like to get done?");
        searchField.putClientProperty("JTextField.placeholderText", "Find a task…");
        JButton addButton = WorkspaceTheme.primary("Add");
        addButton.addActionListener(event -> controller.addTask(titleField.getText(), pendingDue));
        titleField.addActionListener(event -> controller.addTask(titleField.getText(), pendingDue));

        JLabel searchLabel = new JLabel("Search");
        searchLabel.setLabelFor(searchField);
        statusFilter.getAccessibleContext().setAccessibleName("Task status filter");
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        filters.add(searchLabel);
        filters.add(searchField);
        filters.add(statusFilter);
        sortOrder.getAccessibleContext().setAccessibleName("Task sort order");
        filters.add(sortOrder);
        filters.add(newDue);
        newDue.addActionListener(event -> editDue(null));

        JPanel header = new JPanel(new BorderLayout(8, 12));
        header.add(overview, BorderLayout.NORTH);
        header.add(titleLabel, BorderLayout.WEST);
        header.add(titleField, BorderLayout.CENTER);
        header.add(addButton, BorderLayout.EAST);
        if (controller.supportsPlanning()) {
            JPanel taskFilters = WorkspaceTheme.transparent(new BorderLayout(0, 6));
            taskFilters.add(filters, BorderLayout.NORTH);
            JPanel views = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEADING, 6, 0));
            ButtonGroup group = new ButtonGroup();
            for (TodoSchedule.View view : TodoSchedule.View.values()) {
                JToggleButton button = new JToggleButton(view.toString(), view == scheduleView);
                button.addActionListener(event -> {
                    scheduleView = view;
                    renderTasks();
                });
                group.add(button);
                views.add(button);
            }
            JLabel tagLabel = new JLabel("Tag");
            tagLabel.setLabelFor(tagFilter);
            views.add(tagLabel);
            views.add(tagFilter);
            taskFilters.add(views, BorderLayout.SOUTH);
            header.add(taskFilters, BorderLayout.SOUTH);
        } else {
            header.add(filters, BorderLayout.SOUTH);
        }

        taskList.getAccessibleContext().setAccessibleName("Tasks");
        taskList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        taskList.setVisibleRowCount(8);
        taskList.setFixedCellHeight(72);
        taskList.setBackground(WorkspaceTheme.BG);
        taskList.setCellRenderer(new TaskRow());

        taskList.addListSelectionListener(event -> updateActions());
        taskList.addMouseListener(
                new java.awt.event.MouseAdapter() {
                    @Override
                    public void mouseClicked(java.awt.event.MouseEvent event) {
                        if (!SwingUtilities.isLeftMouseButton(event)) {
                            return;
                        }
                        int index = taskList.locationToIndex(event.getPoint());
                        if (index < 0
                                || !taskList.getCellBounds(index, index)
                                        .contains(event.getPoint())) {
                            return;
                        }
                        Task task = tasks.get(index);
                        if (event.getX() < 48) {
                            if (event.getClickCount() == 1
                                    && (!task.isCompleted() || controller.supportsDetails())) {
                                controller.setCompleted(task.getId(), !task.isCompleted());
                            }
                            return;
                        }
                        boolean hitDeadline =
                                event.getX() >= taskList.getWidth() - ROW_INSET - DUE_COLUMN_WIDTH;
                        if (controller.supportsPlanning()
                                && (event.getClickCount() == 2
                                        || (hitDeadline && event.getClickCount() == 1))) {
                            taskList.setSelectedIndex(index);
                            showDetails();
                        } else if (hitDeadline && event.getClickCount() == 1) {
                            editDue(task);
                        }
                    }
                });
        taskList.getInputMap().put(javax.swing.KeyStroke.getKeyStroke("SPACE"), "completeTask");
        taskList.getActionMap().put("completeTask", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { completeButton.doClick(); }
        });
        completeButton.addActionListener(event -> {
            Task selected = taskList.getSelectedValue();
            if (selected != null) {
                controller.setCompleted(selected.getId(), !selected.isCompleted());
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
        if (controller.supportsPlanning()) {
            management.add(detailsButton);
            management.add(startButton);
            detailsButton.addActionListener(event -> showDetails());
            startButton.addActionListener(
                    event -> {
                        Task task = taskList.getSelectedValue();
                        if (task != null) {
                            controller.startTask(task.getId());
                        }
                    });
            bindKey(
                    taskList,
                    javax.swing.JComponent.WHEN_FOCUSED,
                    "ENTER",
                    "showDetails",
                    this::showDetails);
            bindKey(detailsPage, javax.swing.JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT,
                    "ESCAPE", "showTaskList", this::closeDetails);
        } else {
            JButton dueButton = new JButton("Edit due date");
            dueButton.addActionListener(
                    event -> {
                        Task task = taskList.getSelectedValue();
                        if (task != null) {
                            editDue(task);
                        } else {
                            feedback.setText("Select a task first.");
                        }
                    });
            management.add(dueButton);
        }
        JPanel actions = new JPanel(new BorderLayout(8, 0));
        actions.add(management, BorderLayout.WEST);
        actions.add(feedback, BorderLayout.CENTER);
        actions.add(completeButton, BorderLayout.EAST);

        setBackground(WorkspaceTheme.BG);
        header.setOpaque(false);
        overview.setOpaque(false);
        filters.setOpaque(false);
        actions.setOpaque(false);
        management.setOpaque(false);
        counts.setForeground(WorkspaceTheme.MUTED);
        counts.setFont(counts.getFont().deriveFont(12f));
        listPage.add(header, BorderLayout.NORTH);
        JScrollPane taskScroll = new JScrollPane(taskList);
        taskScroll.setBorder(BorderFactory.createEmptyBorder());
        taskScroll.getViewport().setBackground(WorkspaceTheme.BG);
        taskScroll.setColumnHeaderView(taskColumnHeader());
        listPage.add(taskScroll, BorderLayout.CENTER);
        listPage.add(actions, BorderLayout.SOUTH);
        add(listPage, TASK_LIST);
        add(detailsPage, TASK_DETAILS);
        viewModel.addPropertyChangeListener(
                event -> {
                    if (SwingUtilities.isEventDispatchThread()) {
                        updateView(event);
                    } else {
                        SwingUtilities.invokeLater(() -> updateView(event));
                    }
                });
        statusFilter.addActionListener(
                event -> {
                    savePreference(
                            use_case.preferences.WorkspacePreference.TASK_FILTER,
                            ((StatusFilter) statusFilter.getSelectedItem()).name());
                    renderTasks();
                });
        sortOrder.addActionListener(event -> {
            savePreference(use_case.preferences.WorkspacePreference.TASK_SORT,
                    ((interface_adapter.todo.TaskSort) sortOrder.getSelectedItem()).name());
            renderTasks();
        });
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
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    renderTasks();
                    countdownRefresh.start();
                } else {
                    countdownRefresh.stop();
                }
            }
        });
        renderTasks();
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                controller.loadTasks();
            }
        });
        // The first CardLayout page is already visible and may never receive componentShown.
        controller.loadTasks();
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
        return TaskConfirmationDialog.askToDelete(this, task.getTitle());
    }

    private void updateView(PropertyChangeEvent event) {
        switch (event.getPropertyName()) {
            case TodoViewModel.TASKS_LOADED:
                renderTasks();
                feedback.setText(" ");
                break;
            case TodoViewModel.TASK_ADDED:
                pendingDue = null;
                newDue.setText("Set due date");
                renderTasks();
                titleField.setText("");
                feedback.setText("Task added.");
                titleField.requestFocusInWindow();
                break;
            case TodoViewModel.TASK_CHANGED:
                renderTasks();
                showFeedback((String) event.getNewValue());
                break;
            case TodoViewModel.TASK_PLANNED:
                detailsPage.markSaved(((Task) event.getNewValue()).getId());
                renderTasks();
                feedback.setText("Task details saved.");
                break;
            case TodoViewModel.ERROR:
                showFeedback((String) event.getNewValue());
                break;
            default:
                break;
        }
    }

    private void renderTasks() {
        Task selected = taskList.getSelectedValue();
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        StatusFilter filter = (StatusFilter) statusFilter.getSelectedItem();
        String tag = tagFilter.getText().strip();
        ZonedDateTime now = ZonedDateTime.now();
        int selectedIndex = -1;
        int pending = 0;
        int done = 0;

        List<Task> allTasks =
                ((interface_adapter.todo.TaskSort) sortOrder.getSelectedItem())
                        .apply(viewModel.getTasks());
        List<Task> visibleTasks = new ArrayList<>();
        for (Task task : allTasks) {
            if (task.isCompleted()) {
                done++;
            } else {
                pending++;
            }
            if (filter.matches(task) && scheduleView.matches(task, now)
                    && (tag.isEmpty() || task.getDetails().hasTag(tag))
                    && (query.isEmpty() || task.getTitle().toLowerCase(Locale.ROOT).contains(query))) {
                if (selected != null && selected.getId().equals(task.getId())) {
                    selectedIndex = visibleTasks.size();
                }
                visibleTasks.add(task);
            }
        }

        tasks.clear();
        tasks.addAll(visibleTasks);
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
        refreshDetails();
    }

    private void showDetails() {
        Task selected = taskList.getSelectedValue();
        if (selected != null) {
            detailsId = selected.getId();
            detailsPage.showTask(selected);
            pages.show(this, TASK_DETAILS);
            detailsPage.focusBack();
        }
    }

    boolean closeDetails() {
        if (detailsId == null) {
            return true;
        }
        if (!detailsPage.confirmLeave(() -> unsavedPrompt.apply(detailsPage))) {
            return false;
        }
        showList();
        return true;
    }

    private void showList() {
        detailsId = null;
        detailsPage.showTask(null);
        pages.show(this, TASK_LIST);
        taskList.requestFocusInWindow();
    }

    private void refreshDetails() {
        if (detailsId == null) {
            return;
        }
        for (Task task : viewModel.getTasks()) {
            if (detailsId.equals(task.getId())) {
                detailsPage.showTask(task);
                return;
            }
        }
        showList();
    }

    private void showFeedback(String message) {
        feedback.setText(message);
        if (detailsId != null) {
            detailsPage.setFeedback(message);
        }
    }

    private static void bindKey(javax.swing.JComponent component, int scope, String key, String name, Runnable action) {
        component.getInputMap(scope).put(javax.swing.KeyStroke.getKeyStroke(key), name);
        component.getActionMap().put(name, new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent event) { action.run(); }
        });
    }

    private void updateActions() {
        Task selected = taskList.getSelectedValue();
        detailsButton.setEnabled(selected != null);
        startButton.setEnabled(selected != null && !selected.isCompleted() && selected.getStartedAt() == null);
        editButton.setEnabled(selected != null);
        deleteButton.setEnabled(selected != null);
        completeButton.setEnabled(selected != null && (!selected.isCompleted() || controller.supportsDetails()));
        completeButton.setText(selected != null && selected.isCompleted() ? "Reopen" : "Complete");
    }

    /** Agent creation already persists its deadline atomically through the Todo use case. */
    public void applyAgentTaskDraft(String taskId, java.time.LocalDateTime due) {
        controller.loadTasks();
    }

    public void setPreferences(interface_adapter.preferences.PreferencesController preferences) {
        this.preferences = preferences;
        restoringPreferences = true;
        try {
            sortOrder.setSelectedItem(interface_adapter.todo.TaskSort.valueOf(
                    preferences.get(use_case.preferences.WorkspacePreference.TASK_SORT)));
            statusFilter.setSelectedItem(
                    StatusFilter.valueOf(
                            preferences.get(use_case.preferences.WorkspacePreference.TASK_FILTER)));
        } finally { restoringPreferences = false; }
        renderTasks();
    }

    private void savePreference(use_case.preferences.WorkspacePreference key, String value) {
        if (preferences == null || restoringPreferences) {
            return;
        }
        try { preferences.set(key, value); }
        catch (IllegalStateException error) { feedback.setText(error.getMessage()); }
    }

    private void editDue(Task task) {
        Instant existing = task == null ? pendingDue : task.getDueAt();
        TaskDate original = existing == null ? null : TaskDate.parse(localTime(existing).toString());
        DateTimePicker picker = new DateTimePicker(original, true);
        picker.dateOnly.setText("End of day");
        JPanel form = WorkspaceTheme.transparent(new java.awt.BorderLayout(0, 8));
        form.add(
                new JLabel(task == null ? "Due date for the next task" : task.getTitle()),
                BorderLayout.NORTH);
        form.add(picker, BorderLayout.CENTER);
        JLabel error = new JLabel(" ");
        form.add(error, BorderLayout.SOUTH);

        String[] options = {"Apply", "Clear", "Cancel"};
        while (true) {
            int choice =
                    JOptionPane.showOptionDialog(
                            this,
                            form,
                            "Due date",
                            JOptionPane.DEFAULT_OPTION,
                            JOptionPane.PLAIN_MESSAGE,
                            null,
                            options,
                            options[0]);
            if (choice == 1) {
                applyDue(task, null);
                return;
            }
            if (choice != 0) {
                return;
            }
            try {
                TaskDate selected = picker.value();
                Instant due = selected == original ? existing : selected.toDeadline(ZoneId.systemDefault());
                applyDue(task, due);
                return;
            } catch (DateTimeException invalid) {
                error.setText(invalid.getMessage());
            }
        }
    }

    private void applyDue(Task task, Instant due) {
        if (task == null) {
            pendingDue = due;
            newDue.setText(due == null ? "Set due date" : "Due " + formatDue(localTime(due)));
            feedback.setText(
                    due == null
                            ? "No due date for the next task."
                            : "Due date will be saved with the new task.");
        } else if (controller.supportsDetails()) {
            controller.setDueAt(task.getId(), due);
        } else {
            feedback.setText("Task scheduling is unavailable.");
        }
        taskList.repaint();
    }

    private static java.time.LocalDateTime localTime(java.time.Instant value) {
        return value == null ? null : value.atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }

    private static String formatDue(java.time.LocalDateTime time) {
        return time.format(
                java.time.format.DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH));
    }

    private JPanel taskColumnHeader() {
        JPanel columns = new JPanel(new BorderLayout(COLUMN_GAP, 0));
        columns.setBackground(WorkspaceTheme.BG);
        columns.setBorder(BorderFactory.createEmptyBorder(6,
                ROW_INSET + CHECK_SIZE + COLUMN_GAP, 10, ROW_INSET));
        JLabel name = new JLabel("Task name");
        JLabel due = new JLabel("Due date");
        for (JLabel label : new JLabel[]{name, due}) {
            label.setForeground(WorkspaceTheme.MUTED);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 12f));
        }
        due.setPreferredSize(new java.awt.Dimension(DUE_COLUMN_WIDTH, 18));
        columns.add(name, BorderLayout.CENTER);
        columns.add(due, BorderLayout.EAST);
        return columns;
    }

    private static final class CardColors {
        private final Color background;
        private final Color accent;

        private CardColors(Color background, Color accent) {
            this.background = background;
            this.accent = accent;
        }
    }

    private static final class TaskRow extends JPanel implements ListCellRenderer<Task> {
        private final JLabel check = new JLabel();
        private final JLabel title = new JLabel();
        private final JLabel created = new JLabel();
        private final JLabel status = new JLabel();
        private final JLabel timing = new JLabel();
        private CardColors colors = COMPLETED_COLORS;
        private boolean selected;
        private boolean focused;
        private TaskRow() {
            super(new BorderLayout(COLUMN_GAP, 0));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(12, ROW_INSET, 12, ROW_INSET));
            status.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
            status.setHorizontalTextPosition(javax.swing.SwingConstants.LEFT);
            title.putClientProperty("html.disable", Boolean.TRUE);
            created.setFont(created.getFont().deriveFont(Font.PLAIN, 11f));
            created.setForeground(WorkspaceTheme.MUTED);
            JPanel details = WorkspaceTheme.transparent(new java.awt.GridLayout(2, 1, 0, 3));
            details.add(title);
            details.add(created);
            JPanel schedule = WorkspaceTheme.transparent(new java.awt.GridLayout(2, 1, 0, 3));
            schedule.setPreferredSize(new java.awt.Dimension(DUE_COLUMN_WIDTH, CHECK_SIZE));
            timing.setFont(timing.getFont().deriveFont(Font.PLAIN, 11f));
            timing.setForeground(WorkspaceTheme.MUTED);
            schedule.add(status);
            schedule.add(timing);
            add(check, BorderLayout.WEST);
            add(details, BorderLayout.CENTER);
            add(schedule, BorderLayout.EAST);
        }
        @Override protected void paintComponent(java.awt.Graphics graphics) {
            super.paintComponent(graphics);
            java.awt.Graphics2D g = (java.awt.Graphics2D) graphics.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(colors.background);
            g.fillRoundRect(1, 4, getWidth() - 3, getHeight() - 8, 16, 16);
            g.setColor(colors.accent);
            g.fillRoundRect(7, 18, 4, getHeight() - 36, 4, 4);
            if (selected || focused) {
                g.setColor(WorkspaceTheme.ACCENT);
                g.setStroke(new java.awt.BasicStroke(focused ? 2f : 1f));
                g.drawRoundRect(1, 4, getWidth() - 3, getHeight() - 8, 16, 16);
            }
            g.dispose();
        }
        @Override public void validate() {
            doLayout();
            for (Component child : getComponents()) {
                if (child instanceof JPanel) {
                    ((JPanel) child).doLayout();
                }
            }
        }
        @Override public Component getListCellRendererComponent(JList<? extends Task> list, Task task, int index,
                                                                 boolean selected, boolean focused) {
            this.selected = selected;
            this.focused = focused;
            TaskDetails.Priority priority = task.getDetails().getPriority();
            colors = task.isCompleted() ? COMPLETED_COLORS : PRIORITY_COLORS.get(priority);
            title.setForeground(task.isCompleted() ? WorkspaceTheme.MUTED : WorkspaceTheme.INK);
            title.setText(task.getTitle());
            java.time.LocalDate date = task.getCreatedAt() == null ? null
                    : task.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate();
            String createdDate = date == null ? "Date unavailable" : date.toString();
            created.setText(priority + " priority  ·  Created · " + createdDate);
            created.setToolTipText(date == null ? "The task's creation date was not recorded."
                    : "Saved task creation date.");
            java.util.Map<java.awt.font.TextAttribute, Object> attributes =
                    new java.util.HashMap<>(list.getFont().getAttributes());
            attributes.put(java.awt.font.TextAttribute.SIZE, 15f);
            attributes.put(java.awt.font.TextAttribute.STRIKETHROUGH, task.isCompleted());
            title.setFont(new Font(attributes));
            check.setIcon(
                    new WorkspaceIcon(
                            task.isCompleted() ? "check" : "circle",
                            CHECK_SIZE,
                            WorkspaceTheme.MUTED));
            java.time.LocalDateTime due = localTime(task.getDueAt());
            String time = TodoSchedule.timeLabel(task, ZonedDateTime.now());
            String state =
                    task.isCompleted()
                            ? "Completed"
                            : task.getStartedAt() != null ? "In progress" : "Pending";
            status.setText(due == null ? state : formatDue(due));
            timing.setText(time.isEmpty() && due != null ? state : time);
            status.setForeground(WorkspaceTheme.INK);
            String mood;
            switch (task.completionTiming()) {
                case ON_TIME:
                    mood = "happy";
                    break;
                case WITHIN_ONE_DAY:
                    mood = "neutral";
                    break;
                case LATE:
                    mood = "sad";
                    break;
                default:
                    mood = "";
                    break;
            }
            status.setIcon(
                    mood.isEmpty()
                            ? null
                            : new WorkspaceIcon(
                                    mood,
                                    24,
                                    mood.equals("happy")
                                            ? WorkspaceTheme.ACCENT
                                            : mood.equals("sad")
                                                    ? new java.awt.Color(184, 91, 78)
                                                    : new java.awt.Color(177, 135, 64)));
            status.setIconTextGap(10);
            status.setToolTipText(
                    mood.isEmpty()
                            ? (due == null ? "Task details" : "Due " + formatDue(due))
                            : mood.equals("happy")
                                    ? "Completed on time"
                                    : mood.equals("neutral")
                                            ? "Completed within 24 hours after due date"
                                            : "Completed over 24 hours late");
            getAccessibleContext().setAccessibleName(task.getTitle() + ", " + state
                    + ", " + created.getText() + (due == null ? "" : ", due " + formatDue(due))
                    + (time.isEmpty() ? "" : ", " + time)
                    + (mood.isEmpty() ? "" : ", " + status.getToolTipText()));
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
