package view;

import entity.Event;
import interface_adapter.calendar.CalendarController;
import interface_adapter.calendar.CalendarViewModel;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.Predicate;

/** Month navigation and a durable agenda. Storage work runs off the Swing event thread. */
public final class CalendarPanel extends JPanel {
    private final CalendarController controller;
    private final CalendarViewModel viewModel;
    private final Predicate<String> confirm;
    final JTextField titleField = new JTextField();
    final DateTimeField eventTime = new DateTimeField("To do date and hour", false, true, true);
    final JButton addButton = WorkspaceTheme.primary("Add to do");
    final JButton deleteButton = new JButton("Delete selected");
    final JButton refreshButton = new JButton("Refresh");
    final JButton completeButton = new JButton("Complete");
    private java.util.function.BiConsumer<String, Boolean> completionAction;
    final DefaultListModel<Event> listModel = new DefaultListModel<>();
    final JList<Event> eventList = new JList<>(listModel);
    final JLabel status = WorkspaceTheme.label(" ", 13, WorkspaceTheme.MUTED);
    private final JLabel monthLabel = WorkspaceTheme.label("", 18, WorkspaceTheme.INK);
    private final JLabel agendaLabel = WorkspaceTheme.label("All to dos", 18, WorkspaceTheme.INK);
    private final JLabel emptyLabel =
            WorkspaceTheme.label(
                    "No to dos yet. Add your first to do above.", 13, WorkspaceTheme.MUTED);
    private final JPanel days = WorkspaceTheme.transparent(new BorderLayout(0, 8));
    private final JButton previous = new JButton("‹");
    private final JButton next = new JButton("›");
    private YearMonth month = YearMonth.now();
    private LocalDate selectedDate;
    private boolean busy;
    private boolean refreshPending;

    public CalendarPanel(CalendarController controller, CalendarViewModel viewModel) {
        this(controller, viewModel, null);
    }

    CalendarPanel(CalendarController controller, CalendarViewModel viewModel, Predicate<String> confirmation) {
        super(new BorderLayout(0, 16));
        this.controller = controller;
        this.viewModel = viewModel;
        eventTime.load(LocalDate.now().atTime(9, 0).toString());
        this.confirm =
                confirmation == null
                        ? message ->
                                JOptionPane.showConfirmDialog(
                                                this,
                                                message,
                                                "Calendar",
                                                JOptionPane.OK_CANCEL_OPTION,
                                                JOptionPane.WARNING_MESSAGE)
                                        == JOptionPane.OK_OPTION
                        : confirmation;
        setBorder(BorderFactory.createEmptyBorder(6, 26, 12, 26));
        setOpaque(false);
        add(buildForm(), BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildMonth(), buildAgenda());
        split.setBorder(BorderFactory.createEmptyBorder());
        split.setOpaque(false);
        split.setResizeWeight(0.66);
        split.setDividerLocation(580);
        add(split, BorderLayout.CENTER);
        status.getAccessibleContext().setAccessibleName("Calendar status");
        add(status, BorderLayout.SOUTH);
        titleField.getAccessibleContext().setAccessibleName("To do title");
        eventList.getAccessibleContext().setAccessibleName("Calendar to dos");
        eventList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        eventList.setFixedCellHeight(48);
        eventList.setCellRenderer(new EventRenderer());
        eventList.addListSelectionListener(event -> updateButtons());
        addButton.addActionListener(event -> createEvent());
        titleField.addActionListener(event -> createEvent());
        deleteButton.addActionListener(event -> deleteSelected());
        refreshButton.addActionListener(event -> refresh());
        completeButton.setVisible(false);
        completeButton.addActionListener(event -> {
            Event selected = eventList.getSelectedValue();
            if (!busy && selected != null && completionAction != null) {
                completionAction.accept(selected.getId(), !selected.isCompleted());
            }
        });
        viewModel.addPropertyChangeListener(event -> {
            if (CalendarViewModel.ERROR.equals(event.getPropertyName())) {
                status.setForeground(new Color(165, 45, 45));
                status.setText(String.valueOf(event.getNewValue()));
                return;
            }
            status.setForeground(WorkspaceTheme.MUTED);
            if (CalendarViewModel.EVENT_CREATED.equals(event.getPropertyName())) {
                Event created = (Event) event.getNewValue();
                selectedDate = created.getDateTime().toLocalDate();
                month = YearMonth.from(selectedDate);
                titleField.setText("");
                status.setText("To do saved.");
            } else if (CalendarViewModel.EVENT_DELETED.equals(event.getPropertyName())) {
                status.setText("To do deleted.");
            } else {
                status.setText("Calendar loaded.");
            }
            render();
        });
        render();
    }

    public void setCompletionAction(java.util.function.BiConsumer<String, Boolean> action) {
        completionAction = action;
        completeButton.setVisible(action != null);
        updateButtons();
    }

    private JPanel buildForm() {
        JPanel form = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        JPanel heading = WorkspaceTheme.transparent(new BorderLayout());
        heading.add(WorkspaceTheme.label("Calendar", 24, WorkspaceTheme.INK), BorderLayout.WEST);
        heading.add(
                WorkspaceTheme.label(
                        "Your My day to dos · whole hours · 24h", 12, WorkspaceTheme.MUTED),
                BorderLayout.EAST);
        form.add(heading, BorderLayout.NORTH);
        JPanel inputs = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        inputs.add(field("To do title", titleField), BorderLayout.CENTER);
        JPanel timing = WorkspaceTheme.transparent(new GridLayout(1, 1));
        timing.add(field("Date and hour · 24h", eventTime));
        timing.setPreferredSize(new Dimension(280, 62));
        JPanel actions = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        actions.add(timing, BorderLayout.CENTER);
        JPanel button = WorkspaceTheme.transparent(new BorderLayout());
        button.setBorder(BorderFactory.createEmptyBorder(22, 0, 0, 0));
        button.add(addButton);
        actions.add(button, BorderLayout.EAST);
        inputs.add(actions, BorderLayout.EAST);
        form.add(inputs, BorderLayout.CENTER);
        return form;
    }

    private JPanel field(String text, javax.swing.JComponent input) {
        JPanel field = WorkspaceTheme.transparent(new BorderLayout(0, 5));
        JLabel label = WorkspaceTheme.label(text, 12, WorkspaceTheme.MUTED);
        label.setLabelFor(input);
        field.add(label, BorderLayout.NORTH);
        field.add(input, BorderLayout.CENTER);
        return field;
    }

    private JPanel buildMonth() {
        JPanel panel = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 12));
        panel.setMinimumSize(new Dimension(330, 220));
        JPanel top = WorkspaceTheme.transparent(new BorderLayout());
        top.add(monthLabel, BorderLayout.CENTER);
        JPanel navigation = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        previous.getAccessibleContext().setAccessibleName("Previous month");
        next.getAccessibleContext().setAccessibleName("Next month");
        JButton today = new JButton("Today");
        today.addActionListener(event -> selectDate(LocalDate.now()));
        previous.addActionListener(event -> changeMonth(-1));
        next.addActionListener(event -> changeMonth(1));
        navigation.add(previous);
        navigation.add(today);
        navigation.add(next);
        top.add(navigation, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);
        panel.add(days, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildAgenda() {
        JPanel agenda = WorkspaceTheme.transparent(new BorderLayout(0, 10));
        agenda.setBorder(BorderFactory.createEmptyBorder(12, 12, 0, 0));
        agenda.setMinimumSize(new Dimension(280, 220));
        JPanel top = WorkspaceTheme.transparent(new BorderLayout());
        top.add(agendaLabel, BorderLayout.CENTER);
        JButton all = new JButton("All to dos");
        all.addActionListener(event -> {
            selectedDate = null;
            render();
        });
        top.add(all, BorderLayout.EAST);
        agenda.add(top, BorderLayout.NORTH);
        JPanel list = WorkspaceTheme.transparent(new BorderLayout(0, 8));
        list.add(new JScrollPane(eventList), BorderLayout.CENTER);
        list.add(emptyLabel, BorderLayout.SOUTH);
        agenda.add(list, BorderLayout.CENTER);
        JPanel actions = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(refreshButton);
        actions.add(completeButton);
        actions.add(deleteButton);
        agenda.add(actions, BorderLayout.SOUTH);
        return agenda;
    }

    private void selectDate(LocalDate date) {
        selectedDate = date;
        month = YearMonth.from(date);
        eventTime.load(date.atTime(eventTime.value().asStart().toLocalTime()).toString());
        render();
    }

    private void changeMonth(int offset) {
        month = month.plusMonths(offset);
        selectDate(month.atDay(1));
    }

    private void render() {
        Event selected = eventList.getSelectedValue();
        listModel.clear();
        for (Event event : viewModel.getEvents()) {
            if (selectedDate == null || event.isScheduled() && selectedDate.equals(event.getDateTime().toLocalDate())) {
                listModel.addElement(event);
                if (selected != null && selected.getId().equals(event.getId())) {
                    eventList.setSelectedValue(event, true);
                }
            }
        }
        agendaLabel.setText(selectedDate == null ? "All to dos" : selectedDate.toString());
        emptyLabel.setText(selectedDate == null
                ? "No to dos yet. Add your first to do above." : "No to dos on this day.");
        emptyLabel.setVisible(listModel.isEmpty());
        monthLabel.setText(month.format(DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH)));
        previous.setEnabled(month.isAfter(YearMonth.of(1, 1)));
        next.setEnabled(month.isBefore(YearMonth.of(9999, 12)));
        days.removeAll();
        JPanel weekdays = WorkspaceTheme.transparent(new GridLayout(1, 7, 5, 0));
        weekdays.setPreferredSize(new Dimension(0, 24));
        JPanel cells = WorkspaceTheme.transparent(new GridLayout(6, 7, 5, 5));
        days.add(weekdays, BorderLayout.NORTH);
        days.add(cells, BorderLayout.CENTER);
        for (String day : new String[] {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}) {
            JLabel label = WorkspaceTheme.label(day, 12, WorkspaceTheme.MUTED);
            label.setHorizontalAlignment(SwingConstants.CENTER);
            weekdays.add(label);
        }
        int start = month.atDay(1).getDayOfWeek().getValue() - 1;
        for (int cell = 0; cell < 42; cell++) {
            int number = cell - start + 1;
            if (number < 1 || number > month.lengthOfMonth()) {
                cells.add(new JLabel());
                continue;
            }
            LocalDate date = month.atDay(number);
            java.util.List<Event> items = viewModel.getEvents().stream()
                    .filter(event -> event.isScheduled() && date.equals(event.getDateTime().toLocalDate()))
                    .collect(java.util.stream.Collectors.toList());
            JButton day = new CalendarDayButton(date, items);
            day.getAccessibleContext().setAccessibleName("Calendar day " + date);
            day.addActionListener(event -> selectDate(date));
            if (date.equals(selectedDate)) {
                WorkspaceTheme.primary(day);
            } else if (date.equals(LocalDate.now())) {
                day.setBackground(WorkspaceTheme.TINT);
                day.setForeground(WorkspaceTheme.ACCENT);
            }
            cells.add(day);
        }
        days.revalidate();
        days.repaint();
        updateButtons();
    }

    private void createEvent() {
        if (busy) {
            return;
        }
        String title = titleField.getText();
        String time = eventTime.value().asStart().toString();
        run(() -> controller.createEvent(title, time));
    }

    private void deleteSelected() {
        Event selected = eventList.getSelectedValue();
        if (!busy
                && selected != null
                && confirm.test(
                        "Delete to do \"" + selected.getTitle() + "\" from My day and Calendar?")) {
            run(() -> controller.deleteEvent(selected.getId()));
        }
    }

    public void refresh() {
        if (busy) {
            refreshPending = true;
        } else {
            run(controller::loadEvents);
        }
    }

    public boolean confirmLeaveWorkspace() {
        if (busy) {
            status.setText("Wait for the calendar operation to finish before closing.");
            return false;
        }
        return titleField.getText().isBlank()
                || confirm.test("Close without saving this to do draft?");
    }

    boolean isBusy() {
        return busy;
    }

    private void run(Runnable operation) {
        busy = true;
        updateButtons();
        status.setForeground(WorkspaceTheme.MUTED);
        status.setText("Working...");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                operation.run();
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    status.setText(
                            "Calendar operation interrupted. Refresh to check saved to dos.");
                } catch (ExecutionException exception) {
                    status.setText(
                            "Calendar unavailable. Your draft is kept; refresh to try again.");
                } finally {
                    busy = false;
                    updateButtons();
                    if (refreshPending) {
                        refreshPending = false;
                        refresh();
                    }
                }
            }
        }.execute();
    }

    private void updateButtons() {
        addButton.setEnabled(!busy);
        refreshButton.setEnabled(!busy);
        deleteButton.setEnabled(!busy && eventList.getSelectedValue() != null);
        titleField.setEnabled(!busy);
        eventTime.setEnabled(!busy);
        Event selected = eventList.getSelectedValue();
        completeButton.setEnabled(!busy && selected != null && completionAction != null);
        completeButton.setText(selected != null && selected.isCompleted() ? "Reopen" : "Complete");
    }

    private static final class EventRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                       boolean selected, boolean focused) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
            Event event = (Event) value;
            label.putClientProperty("html.disable", Boolean.TRUE);
            String time =
                    !event.isScheduled()
                            ? "No date"
                            : event.isDateOnly()
                                    ? event.getDateTime().toLocalDate() + " · Date only"
                                    : event.getTime().replace('T', ' ');
            label.setText((event.isCompleted() ? "✓  " : "") + time + "   " + event.getTitle());
            if (!selected && event.isCompleted()) {
                label.setForeground(WorkspaceTheme.MUTED);
            }
            label.setToolTipText(label.getText());
            label.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            return label;
        }
    }
}
