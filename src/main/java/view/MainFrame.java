package view;

import interface_adapter.settings.SettingsController;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;

/** Desktop shell: Todo/Notes/Calendar navigation, weather and an on-demand assistant. */
public class MainFrame extends JFrame {
    private final CardLayout pages = new CardLayout();
    private final JPanel content = new JPanel(pages);
    private final WorkspaceHeader header;
    private final WeatherPanel weather;
    private final ProfileDialog.Profile profile = new ProfileDialog.Profile();
    private final JButton user = new JButton(new WorkspaceIcon("user", 20, WorkspaceTheme.ACCENT));
    private JDialog weatherDialog;
    private JDialog agentDialog;
    private String currentPage = "Todo";
    private final interface_adapter.profile.ProfileController profileController;
    private final interface_adapter.preferences.PreferencesController preferences;

    public MainFrame(WeatherPanel weather, AgentPanel agent, TodoPanel todo, NotesPanel notes,
                     SettingsController settings) {
        this(weather, agent, todo, notes, settings, null, null);
    }

    public MainFrame(WeatherPanel weather, AgentPanel agent, TodoPanel todo, NotesPanel notes,
                     SettingsController settings, interface_adapter.profile.ProfileController profileController,
                     interface_adapter.preferences.PreferencesController preferences) {
        this(weather, agent, todo, notes, settings, profileController, preferences, null);
    }

    public MainFrame(WeatherPanel weather, AgentPanel agent, TodoPanel todo, NotesPanel notes,
                     SettingsController settings, interface_adapter.profile.ProfileController profileController,
                     interface_adapter.preferences.PreferencesController preferences, CalendarPanel calendar) {
        super(AppBranding.NAME);
        setIconImages(AppBranding.windowIcons());
        this.profileController = profileController;
        this.preferences = preferences;
        this.weather = weather;
        agent.setTaskCreatedListener(todo::applyAgentTaskDraft);
        notes.setTaskCreatedListener(todo::applyAgentTaskDraft);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                if (todo.closeDetails() && notes.confirmLeaveWorkspace()
                        && (calendar == null || calendar.confirmLeaveWorkspace())) {
                    dispose();
                    System.exit(0);
                }
            }
        });
        JPanel root = new JPanel(new BorderLayout());
        JPanel sidebar = new JPanel(new BorderLayout(0, 28));
        sidebar.setBackground(new Color(237, 243, 253));
        sidebar.setBorder(BorderFactory.createEmptyBorder(30, 20, 24, 20));
        sidebar.setPreferredSize(new Dimension(202, 600));
        JPanel brand = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 8));
        JLabel mark = WorkspaceTheme.label(AppBranding.NAME, 20, WorkspaceTheme.INK);
        mark.setIcon(AppBranding.icon(32));
        mark.setIconTextGap(8);
        brand.add(mark);
        sidebar.add(brand, BorderLayout.NORTH);
        JPanel navigation = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 10));
        JToggleButton todoTab = nav("My day", "todo", true);
        JToggleButton notesTab = nav("Notes", "notes", false);
        JToggleButton calendarTab = nav("Calendar", "calendar", false);
        ButtonGroup group = new ButtonGroup();
        group.add(todoTab);
        group.add(notesTab);
        navigation.add(todoTab);
        navigation.add(notesTab);
        if (calendar != null) {
            group.add(calendarTab);
            navigation.add(calendarTab);
            content.add(calendar, "Calendar");
            calendarTab.addActionListener(e -> {
                if (todo.closeDetails()) {
                    showPage("Calendar");
                    calendar.refresh();
                } else {
                    todoTab.setSelected("Todo".equals(currentPage));
                    notesTab.setSelected("Notes".equals(currentPage));
                }
            });
        }
        JPanel navContainer = WorkspaceTheme.transparent(new BorderLayout());
        navContainer.add(navigation, BorderLayout.NORTH);
        sidebar.add(navContainer, BorderLayout.CENTER);
        todoTab.addActionListener(e -> {
            if (todo.closeDetails()) {
                showPage("Todo");
            }
        });
        notesTab.addActionListener(e -> {
            if (todo.closeDetails()) {
                showPage("Notes");
            } else {
                todoTab.setSelected(true);
            }
        });
        content.add(todo, "Todo");
        content.add(notes, "Notes");

        JPanel utilities = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton forecast = weather.compactButton();
        forecast.addActionListener(
                e -> {
                    if (weatherDialog == null) {
                        weatherDialog = new JDialog(this, "Your weather", false);
                        weatherDialog.setContentPane(weather);
                        WorkspaceTheme.styleDialog(weatherDialog);
                        weatherDialog.setSize(860, 600);
                        weatherDialog.setLocationRelativeTo(this);
                    }
                    weatherDialog.setVisible(true);
                    weatherDialog.toFront();
                });
        JButton sidebarWeather = weather.sidebarButton();
        sidebarWeather.addActionListener(event -> forecast.doClick());
        sidebar.add(sidebarWeather, BorderLayout.SOUTH);
        user.setToolTipText("User settings");
        user.getAccessibleContext().setAccessibleName("User settings");
        JPopupMenu userMenu = new JPopupMenu();
        JMenuItem edit = new JMenuItem("Edit profile & location");
        edit.addActionListener(e -> { editProfile(false); });
        JMenuItem api = new JMenuItem("AI connection settings");
        api.addActionListener(e -> new SettingsDialog(this, settings).setVisible(true));
        JMenuItem reset = new JMenuItem("Clear saved profile");
        reset.addActionListener(
                e -> {
                    if (JOptionPane.showConfirmDialog(
                                    this,
                                    "Clear your saved name and weather location?\n"
                                        + "Your notes and tasks will be kept.",
                                    "Clear profile",
                                    JOptionPane.OK_CANCEL_OPTION)
                            == JOptionPane.OK_OPTION) {
                        try {
                            if (profileController != null) {
                                profileController.clear();
                            }
                            applyActiveProfile("", "", "", "");
                            savePreference(
                                    use_case.preferences.WorkspacePreference.ONBOARDING,
                                    "DISMISSED");
                        } catch (IllegalStateException error) {
                            showProfileError(error);
                        }
                    }
                });
        userMenu.add(edit);
        userMenu.add(api);
        userMenu.addSeparator();
        userMenu.add(reset);
        user.addActionListener(e -> userMenu.show(user, 0, user.getHeight()));
        utilities.add(forecast);
        utilities.add(user);
        header = new WorkspaceHeader(utilities);

        JPanel footer = WorkspaceTheme.transparent(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(10, 28, 18, 26));
        JButton assistant = WorkspaceTheme.primary("AI assistant");
        assistant.setIcon(new WorkspaceIcon("sparkles", 23, Color.WHITE));
        assistant.setToolTipText("Ask about your notes or plan your next task");
        assistant.addActionListener(
                e -> {
                    if ("Notes".equals(currentPage)) {
                        notes.openAssistant();
                    } else {
                        if (agentDialog == null) {
                            agentDialog = new JDialog(this, "Your assistant", false);
                            JPanel body = new JPanel(new BorderLayout(0, 18));
                            body.setBackground(WorkspaceTheme.BG);
                            body.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
                            body.add(
                                    WorkspaceTheme.label(
                                            "Your study assistant", 26, WorkspaceTheme.INK),
                                    BorderLayout.NORTH);
                            body.add(agent, BorderLayout.CENTER);
                            agentDialog.setContentPane(body);
                            WorkspaceTheme.styleDialog(agentDialog);
                            ChatWindowSize.apply(agentDialog, 1060, 840);
                            agentDialog.setLocationRelativeTo(this);
                        }
                        agentDialog.setVisible(true);
                        agentDialog.toFront();
                    }
                });
        footer.add(assistant, BorderLayout.EAST);
        JPanel workspace = new JPanel(new BorderLayout());
        workspace.add(header, BorderLayout.NORTH);
        workspace.add(content, BorderLayout.CENTER);
        workspace.add(footer, BorderLayout.SOUTH);
        root.add(sidebar, BorderLayout.WEST);
        root.add(workspace, BorderLayout.CENTER);
        setContentPane(root);
        setSize(1220, 800);
        setMinimumSize(new Dimension(1080, 700));
        setLocationRelativeTo(null);
        if (profileController != null) {
            entity.UserProfile saved = profileController.current();
            applyActiveProfile(saved.getName(), saved.getCity(), saved.getRegion(), saved.getCountry());
        } else {
            refreshProfile();
        }
        pages.show(content, currentPage);
        if (preferences != null) {
            currentPage = preferences.get(use_case.preferences.WorkspacePreference.LAST_PAGE);
            if ("Calendar".equals(currentPage) && calendar == null) {
                currentPage = "Todo";
            }
            pages.show(content, currentPage);
            todoTab.setSelected("Todo".equals(currentPage));
            notesTab.setSelected("Notes".equals(currentPage));
            calendarTab.setSelected("Calendar".equals(currentPage));
        }
        addWindowListener(
                new WindowAdapter() {
                    @Override
                    public void windowOpened(WindowEvent event) {
                        if (profile.name.isEmpty()
                                && (preferences == null
                                        || "PENDING"
                                                .equals(
                                                        preferences.get(
                                                                use_case.preferences
                                                                        .WorkspacePreference
                                                                        .ONBOARDING)))) {
                            editProfile(true);
                        }
                    }
                });
    }
    private void showPage(String page) {
        currentPage = page;
        pages.show(content, page);
        savePreference(use_case.preferences.WorkspacePreference.LAST_PAGE, page);
    }

    private void savePreference(use_case.preferences.WorkspacePreference key, String value) {
        if (preferences == null) {
            return;
        }
        try { preferences.set(key, value); }
        catch (IllegalStateException error) { showProfileError(error); }
    }

    private void editProfile(boolean first) {
        ProfileDialog.Profile draft = new ProfileDialog.Profile();
        draft.name = profile.name;
        draft.city = profile.city;
        draft.province = profile.province;
        draft.country = profile.country;
        while (ProfileDialog.show(this, draft, first)) {
            try {
                if (profileController != null) {
                    profileController.save(draft.name, draft.city, draft.province, draft.country);
                }
                applyActiveProfile(draft.name, draft.city, draft.province, draft.country);
                return;
            } catch (IllegalArgumentException | IllegalStateException error) { showProfileError(error); }
        }
        if (first) {
            savePreference(use_case.preferences.WorkspacePreference.ONBOARDING, "DISMISSED");
        }
    }

    private void showProfileError(RuntimeException error) {
        JOptionPane.showMessageDialog(
                this, error.getMessage(), "Workspace settings", JOptionPane.ERROR_MESSAGE);
    }

    private JToggleButton nav(String title, String icon, boolean selected) {
        JToggleButton b = new JToggleButton(title, new WorkspaceIcon(icon, 20, WorkspaceTheme.ACCENT), selected);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setIconTextGap(12);
        b.setPreferredSize(new Dimension(160, 46));
        return b;
    }
    /** Profile owner calls this on the EDT after loading, updating or clearing the active profile.
     * Apply the initial profile before showing the frame so onboarding sees the loaded state.
     */
    public void applyActiveProfile(String name, String city, String province, String country) {
        profile.name = name == null ? "" : name;
        profile.city = city == null ? "" : city;
        profile.province = province == null ? "" : province;
        profile.country = country == null ? "" : country;
        refreshProfile();
    }

    private void refreshProfile() {
        header.setDisplayName(profile.name);
        user.putClientProperty("html.disable", Boolean.TRUE);
        user.setText(
                profile.name.isEmpty()
                        ? "Guest"
                        : profile.name.length() > 18
                                ? profile.name.substring(0, 18) + "…"
                                : profile.name);
        user.setToolTipText(
                profile.name.isEmpty()
                        ? "Guest · set up a local profile"
                        : "Local profile: " + profile.name);
        weather.useProfileLocation(profile.city, profile.province, profile.country);
    }
}
