package view;

import interface_adapter.weather.WeatherController;
import interface_adapter.weather.WeatherSummary;
import interface_adapter.weather.WeatherViewModel;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

/** Location search and a compact, readable daily forecast. */
public class WeatherPanel extends JPanel {
    private static final Color BACKGROUND = WorkspaceTheme.BG;
    private static final Color TEXT = WorkspaceTheme.INK;
    private static final Color MUTED = WorkspaceTheme.MUTED;
    private static final Color ACCENT = WorkspaceTheme.ACCENT;
    private static final Color LINE = WorkspaceTheme.LINE;
    private static final Color PALE = new Color(239, 245, 255);
    private static final Color ERROR = new Color(181, 57, 65);
    private static final String EMPTY = "EMPTY";
    private static final String FORECAST = "FORECAST";

    private final JButton compact = new JButton("Set location");
    private final WeatherBadge sidebar = new WeatherBadge(this::refreshProfileForecast);
    private final WeatherController controller;
    private final WeatherViewModel viewModel;
    private final JTextField cityInput = new JTextField();
    private final JTextField provinceInput = new JTextField();
    private final JTextField countryInput = new JTextField();
    private final JButton searchButton = new JButton("Show 7-day forecast");
    private final JTextArea locationLabel = new JTextArea("Your forecast");
    private final JLabel dateLabel = label("", 13, Font.PLAIN, new Color(231, 241, 255));
    private final JLabel temperatureLabel = label("", 37, Font.BOLD, Color.WHITE);
    private final JTextArea conditionLabel = new JTextArea();
    private final JLabel heroIcon = new JLabel();
    private final JLabel emptyTitle = label("Your forecast starts here", 19, Font.BOLD, TEXT);
    private final JLabel emptyDetail = label("Search for a city to see the week ahead.", 13, Font.PLAIN, MUTED);
    private final JLabel emptyIcon = new JLabel(new WorkspaceIcon("cloud", 54, ACCENT));
    private final JLabel statusLabel = label("Enter a location to get started.", 12, Font.PLAIN, MUTED);
    private final CardLayout resultLayout = new CardLayout();
    private final JPanel resultPages = new JPanel(resultLayout);
    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"Day", "Date", "Avg °C", "Conditions"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private String requestedCity = "";
    private String requestedProvince = "";
    private String requestedCountry = "";
    private boolean pendingProfile;
    private boolean updateHeader;

    public WeatherPanel(WeatherController controller, WeatherViewModel viewModel) {
        this.controller = controller;
        this.viewModel = viewModel;
        setLayout(new BorderLayout(0, 14));
        setBackground(BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(20, 24, 18, 24));

        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(buildHeading(), BorderLayout.NORTH);
        top.add(buildSearch(), BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);

        resultPages.setOpaque(false);
        resultPages.add(buildEmptyState(), EMPTY);
        resultPages.add(buildForecast(), FORECAST);
        add(resultPages, BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        compact.setIcon(new WorkspaceIcon("cloud", 22, MUTED));
        compact.setToolTipText("Set your location in User settings");
        searchButton.addActionListener(event -> search());
        cityInput.addActionListener(event -> search());
        provinceInput.addActionListener(event -> search());
        countryInput.addActionListener(event -> search());
        viewModel.addPropertyChangeListener(event -> {
            if (SwingUtilities.isEventDispatchThread()) {
                render();
            } else {
                SwingUtilities.invokeLater(this::render);
            }
        });
    }

    private JPanel buildHeading() {
        JPanel heading = new JPanel(new BorderLayout(12, 0));
        heading.setOpaque(false);
        JPanel titles = new JPanel(new GridLayout(0, 1, 0, 2));
        titles.setOpaque(false);
        titles.add(label("Weather", 26, Font.BOLD, TEXT));
        titles.add(label("A clearer look at the days ahead.", 13, Font.PLAIN, MUTED));
        heading.add(titles, BorderLayout.WEST);
        JLabel badge = label("7-DAY OUTLOOK", 11, Font.BOLD, ACCENT);
        badge.setOpaque(true);
        badge.setBackground(PALE);
        badge.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        heading.add(badge, BorderLayout.EAST);
        return heading;
    }

    private JPanel buildSearch() {
        JPanel fields = new JPanel(new GridLayout(1, 3, 12, 0));
        fields.setOpaque(false);
        fields.add(field("City", "Toronto", cityInput));
        fields.add(field("Province / State (opt.)", "Ontario or ON", provinceInput));
        fields.add(field("Country", "Canada or CA", countryInput));
        provinceInput.setToolTipText("Optional. Supported for Canada, the United States, and China.");

        searchButton.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        searchButton.setBackground(ACCENT);
        searchButton.setForeground(Color.WHITE);
        searchButton.setOpaque(true);
        searchButton.setBorderPainted(false);
        searchButton.setPreferredSize(new Dimension(searchButton.getPreferredSize().width, 39));
        searchButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JPanel action = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        action.setOpaque(false);
        action.add(searchButton);

        JPanel content = new JPanel(new BorderLayout(0, 6));
        content.setOpaque(false);
        content.add(fields, BorderLayout.NORTH);
        content.add(action, BorderLayout.SOUTH);

        RoundedPanel form = new RoundedPanel(new BorderLayout(), Color.WHITE, LINE);
        form.setBorder(BorderFactory.createEmptyBorder(14, 17, 14, 17));
        form.add(content, BorderLayout.CENTER);
        return form;
    }

    private JPanel buildEmptyState() {
        RoundedPanel empty = new RoundedPanel(new GridBagLayout(), Color.WHITE, LINE);
        JPanel content = new JPanel();
        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        emptyIcon.setAlignmentX(Component.CENTER_ALIGNMENT);
        emptyTitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        emptyDetail.setAlignmentX(Component.CENTER_ALIGNMENT);
        content.add(emptyIcon);
        content.add(Box.createVerticalStrut(12));
        content.add(emptyTitle);
        content.add(Box.createVerticalStrut(6));
        content.add(emptyDetail);
        empty.add(content);
        return empty;
    }

    private JPanel buildForecast() {
        JPanel content = new JPanel(new BorderLayout(12, 0));
        content.setOpaque(false);

        GradientPanel hero = new GradientPanel(new BorderLayout(0, 18));
        hero.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        hero.setPreferredSize(new Dimension(252, 0));
        JPanel description = new JPanel();
        description.setOpaque(false);
        description.setLayout(new BoxLayout(description, BoxLayout.Y_AXIS));
        JLabel eyebrow = label("DAILY AVERAGE FORECAST", 11, Font.BOLD, new Color(225, 239, 255));
        eyebrow.setAlignmentX(Component.LEFT_ALIGNMENT);
        description.add(eyebrow);
        description.add(Box.createVerticalStrut(8));
        locationLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
        locationLabel.setForeground(Color.WHITE);
        locationLabel.setOpaque(false);
        locationLabel.setEditable(false);
        locationLabel.setFocusable(false);
        locationLabel.setLineWrap(true);
        locationLabel.setWrapStyleWord(true);
        locationLabel.setBorder(BorderFactory.createEmptyBorder());
        locationLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        locationLabel.setPreferredSize(new Dimension(210, 78));
        locationLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 78));
        description.add(locationLabel);
        description.add(Box.createVerticalStrut(8));
        dateLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        description.add(dateLabel);
        description.add(Box.createVerticalStrut(3));
        conditionLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        conditionLabel.setForeground(Color.WHITE);
        conditionLabel.setOpaque(false);
        conditionLabel.setEditable(false);
        conditionLabel.setFocusable(false);
        conditionLabel.setLineWrap(true);
        conditionLabel.setWrapStyleWord(true);
        conditionLabel.setRows(2);
        conditionLabel.setBorder(BorderFactory.createEmptyBorder());
        conditionLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        description.add(conditionLabel);
        hero.add(description, BorderLayout.NORTH);

        JPanel measure = new JPanel(new BorderLayout(0, 5));
        measure.setOpaque(false);
        heroIcon.setHorizontalAlignment(SwingConstants.LEFT);
        temperatureLabel.setHorizontalAlignment(SwingConstants.LEFT);
        measure.add(heroIcon, BorderLayout.NORTH);
        measure.add(temperatureLabel, BorderLayout.SOUTH);
        hero.add(measure, BorderLayout.SOUTH);
        content.add(hero, BorderLayout.WEST);

        RoundedPanel days = new RoundedPanel(new BorderLayout(0, 10), Color.WHITE, LINE);
        days.setBorder(BorderFactory.createEmptyBorder(13, 14, 10, 14));
        JPanel daysHeading = new JPanel(new BorderLayout());
        daysHeading.setOpaque(false);
        daysHeading.add(label("DAILY OUTLOOK", 11, Font.BOLD, MUTED), BorderLayout.WEST);
        daysHeading.add(label("Average temperature · °C", 11, Font.PLAIN, MUTED), BorderLayout.EAST);
        days.add(daysHeading, BorderLayout.NORTH);
        days.add(buildTable(), BorderLayout.CENTER);
        content.add(days, BorderLayout.CENTER);
        return content;
    }

    private JScrollPane buildTable() {
        JTable table = new JTable(tableModel);
        table.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        table.setRowHeight(37);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setRowSelectionAllowed(false);
        table.setBackground(Color.WHITE);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0, 28));
        table.getColumnModel().getColumn(0).setPreferredWidth(135);
        table.getColumnModel().getColumn(1).setPreferredWidth(105);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(3).setPreferredWidth(300);
        table.setDefaultRenderer(Object.class, new ForecastCellRenderer());

        DefaultTableCellRenderer header = new DefaultTableCellRenderer();
        header.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        header.setForeground(MUTED);
        header.setBackground(Color.WHITE);
        header.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 8));
        table.getTableHeader().setDefaultRenderer(header);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(Color.WHITE);
        return scroll;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(label("Weather data · Xweather", 12, Font.PLAIN, MUTED), BorderLayout.EAST);
        return footer;
    }

    /** Header display reuses the existing weather controller and presenter. */
    public JButton compactButton() {
        return compact;
    }

    public JButton sidebarButton() { return sidebar; }

    private void refreshProfileForecast() {
        if (searchButton.isEnabled() && !requestedCity.isEmpty() && !requestedCountry.isEmpty()) {
            useProfileLocation(requestedCity, requestedProvince, requestedCountry);
        }
    }

    public void useProfileLocation(String city, String province, String country) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> useProfileLocation(city, province, country));
            return;
        }
        requestedCity = city == null ? "" : city.strip();
        requestedProvince = province == null ? "" : province.strip();
        requestedCountry = country == null ? "" : country.strip();
        cityInput.setText(requestedCity);
        provinceInput.setText(requestedProvince);
        countryInput.setText(requestedCountry);
        pendingProfile = !searchButton.isEnabled();
        if (requestedCity.isEmpty() || requestedCountry.isEmpty()) {
            setHeaderStatus("Set location", "Set your location in User settings");
            showEmpty("Set your location in User settings.");
        } else if (pendingProfile) {
            showLoading(true);
        } else {
            search();
        }
    }

    private void setHeaderStatus(String text, String hint) {
        sidebar.showStatus(text, hint);
        compact.setText(text);
        compact.setToolTipText(hint);
        compact.setIcon(new WorkspaceIcon("cloud", 22, MUTED));
    }

    private void showEmpty(String message) {
        showPlaceholder("Your forecast starts here", message, "cloud");
        statusLabel.setForeground(MUTED);
        statusLabel.setText(message);
        statusLabel.setToolTipText(null);
    }

    private void showLoading(boolean forProfile) {
        if (forProfile) {
            setHeaderStatus("Loading weather…", "Loading forecast for " + requestedCity);
        }
        showPlaceholder("Looking up your forecast", "Getting the latest daily outlook…", "cloudy");
        statusLabel.setForeground(MUTED);
        statusLabel.setText("Loading your forecast…");
        statusLabel.setToolTipText(null);
    }

    private void showPlaceholder(String title, String detail, String icon) {
        tableModel.setRowCount(0);
        emptyTitle.setText(title);
        emptyDetail.setText(detail);
        emptyIcon.setIcon(new WorkspaceIcon(icon, 54, ACCENT));
        resultLayout.show(resultPages, EMPTY);
    }

    private void search() {
        if (!searchButton.isEnabled()) {
            return;
        }
        String city = cityInput.getText().strip();
        String province = provinceInput.getText().strip();
        String country = countryInput.getText().strip();
        updateHeader = !requestedCity.isEmpty() && requestedCity.equalsIgnoreCase(city)
                && requestedProvince.equalsIgnoreCase(province) && requestedCountry.equalsIgnoreCase(country);
        setBusy(true);
        showLoading(updateHeader);

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                controller.execute(city, province, country);
                return null;
            }

            @Override
            protected void done() {
                // Finish after any presenter notification already posted to the EDT.
                SwingUtilities.invokeLater(this::finish);
            }

            private void finish() {
                try {
                    get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showError("The search was interrupted. Please try again.");
                } catch (ExecutionException exception) {
                    showError("Could not load the forecast. Please try again.");
                } finally {
                    setBusy(false);
                    if (pendingProfile) {
                        pendingProfile = false;
                        useProfileLocation(requestedCity, requestedProvince, requestedCountry);
                    }
                }
            }
        }.execute();
    }

    private void render() {
        if (pendingProfile) {
            return;
        }
        if (!viewModel.getErrorMessage().isBlank()) {
            showError(viewModel.getErrorMessage());
            return;
        }
        List<List<String>> rows = viewModel.getRows();
        if (rows.isEmpty()) {
            showEmpty("No forecast is available for this location.");
            return;
        }
        tableModel.setRowCount(0);
        for (List<String> row : rows) {
            tableModel.addRow(row.toArray());
        }
        List<String> first = rows.get(0);
        locationLabel.setText(viewModel.getLocation());
        locationLabel.setToolTipText(viewModel.getLocation());
        dateLabel.setText(first.get(0) + " · " + first.get(1));
        temperatureLabel.setText(first.get(2));
        conditionLabel.setText(first.get(3));
        conditionLabel.setToolTipText(first.get(3));
        WeatherSummary summary = viewModel.getSummary();
        String icon = summary == null
                ? iconFor(first.get(3)) : summary.conditionCode.name().toLowerCase(Locale.ROOT);
        heroIcon.setIcon(new WorkspaceIcon(icon, 58, Color.WHITE));
        if (updateHeader && summary != null) {
            sidebar.showForecast(summary);
            compact.setText(String.format(Locale.ROOT, "%.1f °C", summary.temperatureC));
            compact.setIcon(new WorkspaceIcon(summary.conditionCode.name().toLowerCase(Locale.ROOT),
                    22, ACCENT));
            compact.setToolTipText(summary.location + " · " + summary.forecastDate + " · "
                    + summary.conditionText + " · daily average forecast");
        }
        statusLabel.setForeground(MUTED);
        int count = rows.size();
        statusLabel.setText(count == 7 ? "Your 7-day forecast is ready."
                : "Only " + count + " of 7 days are available from the weather service.");
        statusLabel.setToolTipText(null);
        resultLayout.show(resultPages, FORECAST);
    }

    private void showError(String message) {
        if (pendingProfile) {
            return;
        }
        if (updateHeader) {
            setHeaderStatus("Weather unavailable", message);
        }
        showPlaceholder("Forecast unavailable", "Check the location and try again.", "unknown");
        emptyIcon.setIcon(new WorkspaceIcon("unknown", 54, ERROR));
        statusLabel.setForeground(ERROR);
        statusLabel.setText(message);
        statusLabel.setToolTipText(message);
    }

    private void setBusy(boolean busy) {
        searchButton.setEnabled(!busy);
        searchButton.setText(busy ? "Loading..." : "Show 7-day forecast");
        cityInput.setEnabled(!busy);
        provinceInput.setEnabled(!busy);
        countryInput.setEnabled(!busy);
    }

    private static JPanel field(String title, String placeholder, JTextField input) {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setOpaque(false);
        input.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        input.setPreferredSize(new Dimension(150, 39));
        input.setBackground(new Color(250, 252, 255));
        input.putClientProperty("JTextField.placeholderText", placeholder);
        input.getAccessibleContext().setAccessibleName(title);
        JLabel caption = label(title, 12, Font.BOLD, MUTED);
        caption.setLabelFor(input);
        panel.add(caption, BorderLayout.NORTH);
        panel.add(input, BorderLayout.CENTER);
        return panel;
    }

    private static String iconFor(String condition) {
        String normalized = condition.toLowerCase(Locale.ROOT);
        if (normalized.contains("thunder") || normalized.contains("storm")) {
            return "storm";
        }
        if (normalized.contains("snow") || normalized.contains("flurr")
                || normalized.contains("sleet") || normalized.contains("ice")) {
            return "snow";
        }
        if (normalized.contains("rain") || normalized.contains("shower")
                || normalized.contains("drizzle")) {
            return "rain";
        }
        if (normalized.contains("cloud") || normalized.contains("overcast")
                || normalized.contains("fog") || normalized.contains("mist")) {
            return "cloud";
        }
        if (normalized.contains("clear") || normalized.contains("sun")) {
            return "clear";
        }
        return "unknown";
    }

    private static JLabel label(String text, int size, int style, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font(Font.SANS_SERIF, style, size));
        label.setForeground(color);
        return label;
    }

    private static final class ForecastCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean selected, boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            setBackground(row == 0 ? PALE : row % 2 == 0 ? new Color(250, 252, 255) : Color.WHITE);
            setForeground(column == 0 && row == 0 ? ACCENT : column == 1 ? MUTED : TEXT);
            setFont(table.getFont().deriveFont(column == 0 || column == 2 ? Font.BOLD : Font.PLAIN));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
                    BorderFactory.createEmptyBorder(0, 12, 0, 8)));
            if (column == 3 && value != null) {
                setIcon(new WorkspaceIcon(iconFor(value.toString()), 19, ACCENT));
                setIconTextGap(9);
            } else {
                setIcon(null);
            }
            setToolTipText(value == null ? null : value.toString());
            return this;
        }
    }

    private static final class RoundedPanel extends JPanel {
        private final Color fill;
        private final Color outline;

        private RoundedPanel(LayoutManager layout, Color fill, Color outline) {
            super(layout);
            this.fill = fill;
            this.outline = outline;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D canvas = (Graphics2D) graphics.create();
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Float(0, 0,
                    getWidth() - 1, getHeight() - 1, 20, 20);
            canvas.setColor(fill);
            canvas.fill(shape);
            canvas.setColor(outline);
            canvas.draw(shape);
            canvas.dispose();
        }
    }

    private static final class GradientPanel extends JPanel {
        private GradientPanel(LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D canvas = (Graphics2D) graphics.create();
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            RoundRectangle2D shape = new RoundRectangle2D.Float(0, 0,
                    getWidth(), getHeight(), 24, 24);
            canvas.setPaint(new GradientPaint(0, 0, new Color(46, 94, 177),
                    getWidth(), getHeight(), new Color(100, 153, 222)));
            canvas.fill(shape);
            canvas.setClip(shape);
            canvas.setColor(new Color(255, 255, 255, 24));
            canvas.fillOval(getWidth() - 190, -110, 300, 300);
            canvas.fillOval(getWidth() - 95, 65, 150, 150);
            canvas.dispose();
        }
    }
}
