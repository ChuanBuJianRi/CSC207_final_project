package view;

import entity.Task;
import entity.TaskDate;
import entity.TaskDetails;
import interface_adapter.calendar.CalendarController;
import interface_adapter.calendar.CalendarViewModel;
import interface_adapter.todo.TaskSort;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoViewModel;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.font.TextAttribute;
import java.text.ParseException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Calendar workspace displaying task due dates and schedule filters.
 */
public final class CalendarPanel extends JPanel {
    private static final int ROW_INSET = 18;
    private static final int CHECK_SIZE = 24;
    private static final int COLUMN_GAP = 14;
    private static final int DUE_COLUMN_WIDTH = 190;
    private static final int GRID_ROWS = 6;
    private static final int GRID_COLS = 7;

    private static final Color NORMAL_DUE_DOT = new Color(64, 145, 115);
    private static final Color URGENT_DUE_DOT = new Color(207, 113, 65);

    private static final DateTimeFormatter DISPLAY_DATE_TIME =
            DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    private static final CardColors COMPLETED_COLORS =
            new CardColors(new Color(239, 242, 247), new Color(184, 196, 214));
    private static final Map<TaskDetails.Priority, CardColors> PRIORITY_COLORS = Map.of(
            TaskDetails.Priority.HIGH, new CardColors(new Color(255, 239, 229), URGENT_DUE_DOT),
            TaskDetails.Priority.NORMAL, new CardColors(new Color(235, 243, 255), new Color(105, 149, 222)),
            TaskDetails.Priority.LOW, new CardColors(new Color(231, 246, 240), NORMAL_DUE_DOT));

    private final TodoViewModel todoViewModel;
    private final TodoController todoController;

    private final JLabel counts = new JLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JTextField searchField = new JTextField(16);

    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JLabel selectedDateLabel = new JLabel();
    private final JToggleButton showAllDatesButton = new JToggleButton("Show all dates", true);
    private final List<DayCell> dayCells = new ArrayList<>();

    private final DefaultListModel<Task> dueModel = new DefaultListModel<>();
    private final JList<Task> dueList = new JList<>(dueModel);

    private final JButton toggleTaskButton = new JButton("Complete");
    private final JButton editDueButton = new JButton("Edit due date");

    private final Timer countdownRefresh = new Timer(15_000, event -> renderAll());

    private YearMonth currentMonth = YearMonth.now();
    private LocalDate selectedDate = LocalDate.now();
    private TodoSchedule.View dueFilter = TodoSchedule.View.ALL;

    public CalendarPanel(CalendarController controller, CalendarViewModel viewModel) {
        this(controller, viewModel, null, null);
    }

    public CalendarPanel(CalendarController controller, CalendarViewModel viewModel, TodoViewModel todoViewModel) {
        this(controller, viewModel, todoViewModel, null);
    }

    public CalendarPanel(CalendarController controller,
                         CalendarViewModel viewModel,
                         TodoViewModel todoViewModel,
                         TodoController todoController) {
        this.todoViewModel = todoViewModel;
        this.todoController = todoController;

        setLayout(new BorderLayout(0, 14));
        setBackground(WorkspaceTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        bindListeners();
        renderAll();
    }

    private JPanel buildHeader() {
        JLabel heading = WorkspaceTheme.label("Calendar", 24, WorkspaceTheme.INK);
        heading.setIcon(new WorkspaceIcon("calendar", 22, WorkspaceTheme.ACCENT));
        heading.setIconTextGap(10);

        counts.setFont(counts.getFont().deriveFont(12f));
        counts.setForeground(WorkspaceTheme.MUTED);

        JPanel overview = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        overview.add(heading, BorderLayout.WEST);
        overview.add(counts, BorderLayout.EAST);

        JPanel filterBar = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEADING, 6, 0));
        ButtonGroup group = new ButtonGroup();
        for (TodoSchedule.View view : TodoSchedule.View.values()) {
            JToggleButton button = new JToggleButton(view.toString(), view == dueFilter);
            button.addActionListener(event -> {
                dueFilter = view;
                renderAll();
            });
            group.add(button);
            filterBar.add(button);
        }

        searchField.putClientProperty("JTextField.placeholderText", "Search due tasks…");
        searchField.getAccessibleContext().setAccessibleName("Calendar search");
        JLabel searchLabel = new JLabel("Search");
        searchLabel.setLabelFor(searchField);
        JPanel searchRow = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        searchRow.add(searchLabel);
        searchRow.add(searchField);

        JPanel toolbar = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        toolbar.add(filterBar, BorderLayout.WEST);
        toolbar.add(searchRow, BorderLayout.EAST);

        JPanel header = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        header.add(overview, BorderLayout.NORTH);
        header.add(toolbar, BorderLayout.SOUTH);
        return header;
    }

    private JPanel buildBody() {
        JPanel body = WorkspaceTheme.transparent(new BorderLayout(18, 0));
        body.add(buildMonthCard(), BorderLayout.WEST);
        body.add(buildDueListPanel(), BorderLayout.CENTER);
        return body;
    }

    private JPanel buildMonthCard() {
        JPanel card = new JPanel(new BorderLayout(0, 12));
        card.setBackground(WorkspaceTheme.SURFACE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(WorkspaceTheme.LINE, 1, true),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        card.setPreferredSize(new Dimension(320, 456));

        JButton prevButton = new JButton("<");
        prevButton.setToolTipText("Previous month");
        prevButton.getAccessibleContext().setAccessibleName("Previous month");
        prevButton.addActionListener(event -> {
            currentMonth = currentMonth.minusMonths(1);
            renderMonthGrid();
        });

        JButton nextButton = new JButton(">");
        nextButton.setToolTipText("Next month");
        nextButton.getAccessibleContext().setAccessibleName("Next month");
        nextButton.addActionListener(event -> {
            currentMonth = currentMonth.plusMonths(1);
            renderMonthGrid();
        });

        JButton todayButton = new JButton("Today");
        todayButton.addActionListener(event -> {
            LocalDate today = LocalDate.now();
            currentMonth = YearMonth.from(today);
            selectedDate = today;
            showAllDatesButton.setSelected(false);
            renderAll();
        });

        monthLabel.setFont(monthLabel.getFont().deriveFont(Font.BOLD, 15f));
        monthLabel.setForeground(WorkspaceTheme.INK);
        monthLabel.getAccessibleContext().setAccessibleName("Calendar month");

        JPanel navButtons = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        navButtons.add(prevButton);
        navButtons.add(todayButton);
        navButtons.add(nextButton);

        JPanel monthHeader = WorkspaceTheme.transparent(new BorderLayout(8, 0));
        monthHeader.add(monthLabel, BorderLayout.WEST);
        monthHeader.add(navButtons, BorderLayout.EAST);

        JPanel gridContainer = WorkspaceTheme.transparent(new BorderLayout(0, 6));
        JPanel weekdayRow = WorkspaceTheme.transparent(new GridLayout(1, GRID_COLS, 4, 4));
        String[] weekdays = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        for (String day : weekdays) {
            JLabel label = new JLabel(day, SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 11f));
            label.setForeground(WorkspaceTheme.MUTED);
            weekdayRow.add(label);
        }

        JPanel daysGrid = WorkspaceTheme.transparent(new GridLayout(GRID_ROWS, GRID_COLS, 4, 4));
        for (int i = 0; i < GRID_ROWS * GRID_COLS; i++) {
            DayCell cell = new DayCell();
            dayCells.add(cell);
            daysGrid.add(cell);
        }

        gridContainer.add(weekdayRow, BorderLayout.NORTH);
        gridContainer.add(daysGrid, BorderLayout.CENTER);

        selectedDateLabel.setFont(selectedDateLabel.getFont().deriveFont(Font.BOLD, 12f));
        selectedDateLabel.setForeground(WorkspaceTheme.INK);

        showAllDatesButton.addActionListener(event -> renderAll());

        JPanel legend = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEFT, 10, 0));
        legend.add(dotLegend("Due task", NORMAL_DUE_DOT));
        legend.add(dotLegend("Urgent / Overdue", URGENT_DUE_DOT));

        JPanel dateSelectionRow = WorkspaceTheme.transparent(new BorderLayout(8, 6));
        dateSelectionRow.add(selectedDateLabel, BorderLayout.WEST);
        dateSelectionRow.add(showAllDatesButton, BorderLayout.EAST);

        JPanel monthFooter = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        monthFooter.add(dateSelectionRow, BorderLayout.NORTH);
        monthFooter.add(legend, BorderLayout.SOUTH);

        card.add(monthHeader, BorderLayout.NORTH);
        card.add(gridContainer, BorderLayout.CENTER);
        card.add(monthFooter, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildDueListPanel() {
        JPanel panel = WorkspaceTheme.transparent(new BorderLayout());

        dueList.getAccessibleContext().setAccessibleName("Due tasks");
        dueList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        dueList.setFixedCellHeight(72);
        dueList.setBackground(WorkspaceTheme.BG);
        dueList.setCellRenderer(new DueTaskRowRenderer());
        dueList.addListSelectionListener(event -> updateActionButtons());
        dueList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (!SwingUtilities.isLeftMouseButton(event) || event.getClickCount() != 1) {
                    return;
                }
                int index = dueList.locationToIndex(event.getPoint());
                if (index < 0 || !dueList.getCellBounds(index, index).contains(event.getPoint())) {
                    return;
                }
                Task task = dueModel.get(index);
                if (event.getX() < 48 && canToggleCompletion(task)) {
                    todoController.setCompleted(task.getId(), !task.isCompleted());
                } else if (event.getX() >= dueList.getWidth() - ROW_INSET - DUE_COLUMN_WIDTH
                        && todoController != null && todoController.supportsDetails()) {
                    dueList.setSelectedIndex(index);
                    editSelectedDueDate();
                }
            }
        });
        dueList.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("SPACE"), "toggleDueTask");
        dueList.getActionMap().put("toggleDueTask", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                toggleSelectedTask();
            }
        });

        JScrollPane dueScroll = new JScrollPane(dueList);
        dueScroll.setBorder(BorderFactory.createEmptyBorder());
        dueScroll.getViewport().setBackground(WorkspaceTheme.BG);
        dueScroll.setColumnHeaderView(columnHeader("Task name", "Due date"));

        panel.add(dueScroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildFooter() {
        toggleTaskButton.addActionListener(event -> toggleSelectedTask());
        editDueButton.addActionListener(event -> editSelectedDueDate());

        JPanel leftActions = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEADING, 8, 0));
        if (todoController != null) {
            leftActions.add(toggleTaskButton);
            if (todoController.supportsDetails()) {
                leftActions.add(editDueButton);
            }
        }

        feedback.setForeground(WorkspaceTheme.MUTED);

        JPanel footer = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        footer.add(leftActions, BorderLayout.WEST);
        footer.add(feedback, BorderLayout.CENTER);
        return footer;
    }

    private void bindListeners() {
        if (todoViewModel != null) {
            todoViewModel.addPropertyChangeListener(event -> {
                if (SwingUtilities.isEventDispatchThread()) {
                    renderAll();
                } else {
                    SwingUtilities.invokeLater(this::renderAll);
                }
            });
        }

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                renderAll();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                renderAll();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                renderAll();
            }
        });

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) {
                    renderAll();
                    countdownRefresh.start();
                } else {
                    countdownRefresh.stop();
                }
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent event) {
                if (todoController != null) {
                    todoController.loadTasks();
                }
            }
        });
    }

    private void toggleSelectedTask() {
        if (todoController == null) {
            return;
        }
        Task target = dueList.getSelectedValue();
        if (target != null && canToggleCompletion(target)) {
            todoController.setCompleted(target.getId(), !target.isCompleted());
        }
    }

    private void editSelectedDueDate() {
        if (todoController == null || !todoController.supportsDetails()) {
            return;
        }
        Task task = dueList.getSelectedValue();
        if (task == null) {
            return;
        }
        LocalDateTime value = taskDueDateTime(task);
        JSpinner picker = new JSpinner(new SpinnerDateModel());
        picker.setEditor(new JSpinner.DateEditor(picker, "yyyy-MM-dd HH:mm"));
        if (value != null) {
            picker.setValue(Date.from(value.atZone(ZoneId.systemDefault()).toInstant()));
        }

        JPanel form = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 12));
        form.add(new JLabel(task.getTitle()));
        form.add(picker);
        form.add(new JLabel("Local time · saved with your task."));

        int choice = JOptionPane.showOptionDialog(this, form, "Due date", JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE, null, new String[]{"Apply", "Clear", "Cancel"}, "Apply");
        if (choice != 0 && choice != 1) {
            return;
        }
        try {
            picker.commitEdit();
        } catch (ParseException error) {
            feedback.setText("Enter a valid date and time.");
            return;
        }
        Instant updated = choice == 1 ? null : ((Date) picker.getValue()).toInstant();
        todoController.setDueAt(task.getId(), updated);
        feedback.setText(updated == null ? "Due date cleared." : "Due date updated.");
    }

    private boolean canToggleCompletion(Task task) {
        return todoController != null && (!task.isCompleted() || todoController.supportsDetails());
    }

    private void renderAll() {
        renderMonthGrid();
        renderDueTasks();
        updateCounts();
        updateActionButtons();
    }

    private void renderMonthGrid() {
        String monthTitle = currentMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                + " " + currentMonth.getYear();
        monthLabel.setText(monthTitle);
        selectedDateLabel.setText(showAllDatesButton.isSelected()
                ? "All dates"
                : selectedDate.format(DISPLAY_DATE));

        Set<LocalDate> normalDueDates = new HashSet<>();
        Set<LocalDate> urgentDueDates = new HashSet<>();
        Map<LocalDate, List<String>> dateTooltips = new HashMap<>();
        ZonedDateTime now = ZonedDateTime.now();
        for (Task task : getTasks()) {
            LocalDate date = taskCalendarDate(task);
            if (date == null || !dueFilter.matches(task, now)) {
                continue;
            }
            if (task.isCompleted() && dueFilter != TodoSchedule.View.COMPLETED) {
                continue;
            }
            boolean urgent = !task.isCompleted()
                    && (task.getDetails().getPriority() == TaskDetails.Priority.HIGH
                    || TodoSchedule.View.OVERDUE.matches(task, now));
            if (urgent) {
                urgentDueDates.add(date);
            } else {
                normalDueDates.add(date);
            }
            dateTooltips.computeIfAbsent(date, key -> new ArrayList<>()).add(task.getTitle());
        }

        LocalDate firstOfMonth = currentMonth.atDay(1);
        int offset = firstOfMonth.getDayOfWeek().getValue() - 1;
        LocalDate gridStart = firstOfMonth.minusDays(offset);
        LocalDate today = LocalDate.now();

        for (int i = 0; i < dayCells.size(); i++) {
            LocalDate cellDate = gridStart.plusDays(i);
            boolean inMonth = YearMonth.from(cellDate).equals(currentMonth);
            List<String> titles = dateTooltips.get(cellDate);
            String tooltip = titles == null ? null : String.join(", ", titles);
            dayCells.get(i).configure(
                    cellDate,
                    inMonth,
                    cellDate.equals(today),
                    !showAllDatesButton.isSelected() && cellDate.equals(selectedDate),
                    normalDueDates.contains(cellDate),
                    urgentDueDates.contains(cellDate),
                    tooltip);
        }
    }

    private void renderDueTasks() {
        Task previous = dueList.getSelectedValue();
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        boolean allDates = showAllDatesButton.isSelected();
        ZonedDateTime now = ZonedDateTime.now();

        List<Task> sorted = TaskSort.DUE.apply(getTasks());
        List<Task> visible = new ArrayList<>();
        int selectedIndex = -1;

        for (Task task : sorted) {
            LocalDate date = taskCalendarDate(task);
            if (date == null) {
                continue;
            }
            if (!allDates && !date.equals(selectedDate)) {
                continue;
            }
            if (!dueFilter.matches(task, now)) {
                continue;
            }
            if (!query.isEmpty() && !task.getTitle().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            if (previous != null && previous.getId().equals(task.getId())) {
                selectedIndex = visible.size();
            }
            visible.add(task);
        }

        dueModel.clear();
        dueModel.addAll(visible);
        if (selectedIndex >= 0) {
            dueList.setSelectedIndex(selectedIndex);
        }
    }

    private void updateCounts() {
        int pendingDue = 0;
        int overdue = 0;
        ZonedDateTime now = ZonedDateTime.now();
        for (Task task : getTasks()) {
            if (!task.isCompleted() && hasScheduleDate(task)) {
                pendingDue++;
                if (TodoSchedule.View.OVERDUE.matches(task, now)) {
                    overdue++;
                }
            }
        }
        String dueLabel = pendingDue == 1 ? "1 due task" : pendingDue + " due tasks";
        counts.setText(overdue > 0 ? dueLabel + "  ·  " + overdue + " overdue" : dueLabel);
    }

    private void updateActionButtons() {
        Task selected = dueList.getSelectedValue();
        toggleTaskButton.setEnabled(selected != null && canToggleCompletion(selected));
        toggleTaskButton.setText(selected != null && selected.isCompleted() ? "Reopen" : "Complete");
        editDueButton.setEnabled(selected != null && todoController != null && todoController.supportsDetails());
    }

    private List<Task> getTasks() {
        return todoViewModel == null ? List.of() : todoViewModel.getTasks();
    }

    private static boolean hasScheduleDate(Task task) {
        return task.getDueAt() != null
                || task.getDetails().getPlannedEnd() != null
                || task.getDetails().getPlannedStart() != null;
    }

    private static LocalDateTime taskDueDateTime(Task task) {
        if (task.getDueAt() != null) {
            return LocalDateTime.ofInstant(task.getDueAt(), ZoneId.systemDefault());
        }
        TaskDate plannedEnd = task.getDetails().getPlannedEnd();
        if (plannedEnd != null) {
            return plannedEnd.asEnd();
        }
        TaskDate plannedStart = task.getDetails().getPlannedStart();
        return plannedStart == null ? null : plannedStart.asStart();
    }

    private static LocalDate taskCalendarDate(Task task) {
        LocalDateTime dateTime = taskDueDateTime(task);
        return dateTime == null ? null : dateTime.toLocalDate();
    }

    private static JPanel columnHeader(String leftTitle, String rightTitle) {
        JPanel columns = new JPanel(new BorderLayout(COLUMN_GAP, 0));
        columns.setBackground(WorkspaceTheme.BG);
        columns.setBorder(BorderFactory.createEmptyBorder(
                6, ROW_INSET + CHECK_SIZE + COLUMN_GAP, 10, ROW_INSET));
        JLabel left = new JLabel(leftTitle);
        JLabel right = new JLabel(rightTitle);
        for (JLabel label : new JLabel[]{left, right}) {
            label.setForeground(WorkspaceTheme.MUTED);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 12f));
        }
        right.setPreferredSize(new Dimension(DUE_COLUMN_WIDTH, 18));
        columns.add(left, BorderLayout.CENTER);
        columns.add(right, BorderLayout.EAST);
        return columns;
    }

    private static JPanel dotLegend(String label, Color color) {
        JPanel item = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.LEFT, 4, 0));
        JLabel dot = new JLabel("●");
        dot.setForeground(color);
        dot.setFont(dot.getFont().deriveFont(10f));
        JLabel text = new JLabel(label);
        text.setForeground(WorkspaceTheme.MUTED);
        text.setFont(text.getFont().deriveFont(11f));
        item.add(dot);
        item.add(text);
        return item;
    }

    private static final class CardColors {
        private final Color background;
        private final Color accent;

        private CardColors(Color background, Color accent) {
            this.background = background;
            this.accent = accent;
        }
    }

    private final class DayCell extends JButton {
        private LocalDate date;
        private boolean isToday;
        private boolean isSelectedDate;
        private boolean hasNormalTask;
        private boolean hasUrgentTask;

        private DayCell() {
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(4, 2, 10, 2));
            setVerticalAlignment(SwingConstants.TOP);
            setPreferredSize(new Dimension(38, 38));
            setFont(getFont().deriveFont(Font.PLAIN, 12f));
            addActionListener(event -> {
                if (date == null) {
                    return;
                }
                selectedDate = date;
                currentMonth = YearMonth.from(date);
                showAllDatesButton.setSelected(false);
                renderAll();
            });
        }

        private void configure(LocalDate date,
                               boolean inMonth,
                               boolean isToday,
                               boolean isSelectedDate,
                               boolean hasNormalTask,
                               boolean hasUrgentTask,
                               String tooltip) {
            this.date = date;
            this.isToday = isToday;
            this.isSelectedDate = isSelectedDate;
            this.hasNormalTask = hasNormalTask;
            this.hasUrgentTask = hasUrgentTask;
            setText(String.valueOf(date.getDayOfMonth()));
            setToolTipText(tooltip);
            setForeground(inMonth ? (isSelectedDate ? WorkspaceTheme.ACCENT : WorkspaceTheme.INK)
                    : WorkspaceTheme.MUTED);
            setFont(getFont().deriveFont(isToday || isSelectedDate || hasNormalTask || hasUrgentTask
                    ? Font.BOLD : Font.PLAIN, 12f));
            getAccessibleContext().setAccessibleName(date.toString());
            repaint();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            if (isSelectedDate) {
                g.setColor(WorkspaceTheme.TINT);
                g.fillRoundRect(2, 2, w - 4, h - 4, 10, 10);
                g.setColor(WorkspaceTheme.ACCENT);
                g.setStroke(new BasicStroke(1.5f));
                g.drawRoundRect(2, 2, w - 5, h - 5, 10, 10);
            } else if (hasUrgentTask) {
                g.setColor(new Color(255, 239, 229));
                g.fillRoundRect(2, 2, w - 4, h - 4, 10, 10);
            } else if (hasNormalTask) {
                g.setColor(new Color(231, 246, 240));
                g.fillRoundRect(2, 2, w - 4, h - 4, 10, 10);
            }
            if (!isSelectedDate && isToday) {
                g.setColor(WorkspaceTheme.ACCENT);
                g.setStroke(new BasicStroke(1.2f));
                g.drawRoundRect(2, 2, w - 5, h - 5, 10, 10);
            }
            g.dispose();

            super.paintComponent(graphics);

            int dotCount = (hasNormalTask ? 1 : 0) + (hasUrgentTask ? 1 : 0);
            if (dotCount > 0) {
                Graphics2D dotGraphics = (Graphics2D) graphics.create();
                dotGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int dotSize = 6;
                int spacing = 8;
                int totalWidth = dotCount * dotSize + (dotCount - 1) * (spacing - dotSize);
                int startX = (w - totalWidth) / 2;
                int y = Math.max(20, h - 9);
                int x = startX;
                if (hasNormalTask) {
                    dotGraphics.setColor(NORMAL_DUE_DOT);
                    dotGraphics.fillOval(x, y, dotSize, dotSize);
                    x += spacing;
                }
                if (hasUrgentTask) {
                    dotGraphics.setColor(URGENT_DUE_DOT);
                    dotGraphics.fillOval(x, y, dotSize, dotSize);
                }
                dotGraphics.dispose();
            }
        }
    }

    private static final class DueTaskRowRenderer extends JPanel implements ListCellRenderer<Task> {
        private final JLabel checkLabel = new JLabel();
        private final JLabel titleLabel = new JLabel();
        private final JLabel subtitleLabel = new JLabel();
        private final JLabel statusLabel = new JLabel();
        private final JLabel timingLabel = new JLabel();

        private CardColors colors = COMPLETED_COLORS;
        private boolean selected;
        private boolean focused;

        private DueTaskRowRenderer() {
            super(new BorderLayout(COLUMN_GAP, 0));
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(12, ROW_INSET, 12, ROW_INSET));

            titleLabel.putClientProperty("html.disable", Boolean.TRUE);
            subtitleLabel.setFont(subtitleLabel.getFont().deriveFont(Font.PLAIN, 11f));
            subtitleLabel.setForeground(WorkspaceTheme.MUTED);

            JPanel details = WorkspaceTheme.transparent(new GridLayout(2, 1, 0, 3));
            details.add(titleLabel);
            details.add(subtitleLabel);

            statusLabel.setHorizontalAlignment(SwingConstants.LEFT);
            statusLabel.setHorizontalTextPosition(SwingConstants.LEFT);
            timingLabel.setFont(timingLabel.getFont().deriveFont(Font.PLAIN, 11f));
            timingLabel.setForeground(WorkspaceTheme.MUTED);

            JPanel schedule = WorkspaceTheme.transparent(new GridLayout(2, 1, 0, 3));
            schedule.setPreferredSize(new Dimension(DUE_COLUMN_WIDTH, CHECK_SIZE));
            schedule.add(statusLabel);
            schedule.add(timingLabel);

            add(checkLabel, BorderLayout.WEST);
            add(details, BorderLayout.CENTER);
            add(schedule, BorderLayout.EAST);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(colors.background);
            g.fillRoundRect(1, 4, getWidth() - 3, getHeight() - 8, 16, 16);
            g.setColor(colors.accent);
            g.fillRoundRect(7, 18, 4, getHeight() - 36, 4, 4);
            if (selected || focused) {
                g.setColor(WorkspaceTheme.ACCENT);
                g.setStroke(new BasicStroke(focused ? 2f : 1f));
                g.drawRoundRect(1, 4, getWidth() - 3, getHeight() - 8, 16, 16);
            }
            g.dispose();
        }

        @Override
        public void validate() {
            doLayout();
            for (Component child : getComponents()) {
                if (child instanceof JPanel) {
                    ((JPanel) child).doLayout();
                }
            }
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Task> list,
                                                      Task task,
                                                      int index,
                                                      boolean isSelected,
                                                      boolean cellHasFocus) {
            this.selected = isSelected;
            this.focused = cellHasFocus;

            TaskDetails.Priority priority = task.getDetails().getPriority();
            colors = task.isCompleted() ? COMPLETED_COLORS : PRIORITY_COLORS.get(priority);

            titleLabel.setForeground(task.isCompleted() ? WorkspaceTheme.MUTED : WorkspaceTheme.INK);
            titleLabel.setText(task.getTitle());
            Map<TextAttribute, Object> attributes = new HashMap<>(list.getFont().getAttributes());
            attributes.put(TextAttribute.SIZE, 15f);
            attributes.put(TextAttribute.STRIKETHROUGH, task.isCompleted());
            titleLabel.setFont(new Font(attributes));

            String tags = task.getDetails().getTags();
            String tagPart = tags == null || tags.isBlank() ? "" : "  ·  " + tags;
            subtitleLabel.setText(priority + " priority" + tagPart);

            checkLabel.setIcon(new WorkspaceIcon(
                    task.isCompleted() ? "check" : "circle", CHECK_SIZE, WorkspaceTheme.MUTED));

            LocalDateTime due = taskDueDateTime(task);
            String time = TodoSchedule.timeLabel(task, ZonedDateTime.now());
            String state = task.isCompleted() ? "Completed"
                    : task.getStartedAt() != null ? "In progress" : "Pending";
            statusLabel.setText(due == null ? state : due.format(DISPLAY_DATE_TIME));
            timingLabel.setText(time.isEmpty() && due != null ? state : time);
            statusLabel.setForeground(WorkspaceTheme.INK);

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
            statusLabel.setIcon(mood.isEmpty() ? null : new WorkspaceIcon(mood, 22,
                    "happy".equals(mood) ? WorkspaceTheme.ACCENT
                            : "sad".equals(mood) ? new Color(184, 91, 78) : new Color(177, 135, 64)));
            statusLabel.setIconTextGap(8);
            return this;
        }
    }
}
