package view;

import interface_adapter.settings.SettingsController;
import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** Desktop shell: Todo/Notes navigation, supporting weather and an on-demand assistant. */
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

    public MainFrame(WeatherPanel weather, AgentPanel agent, TodoPanel todo, NotesPanel notes,
                     SettingsController settings) {
        super("Desktop Assistant");
        this.weather = weather;
        agent.setTaskCreatedListener(todo::applyAgentTaskDraft);
        notes.setTaskCreatedListener(todo::applyAgentTaskDraft);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                if (notes.confirmLeaveWorkspace()) { dispose(); System.exit(0); }
            }
        });
        JPanel root = new JPanel(new BorderLayout());
        JPanel sidebar = new JPanel(new BorderLayout(0, 28));
        sidebar.setBackground(new Color(237, 243, 253));
        sidebar.setBorder(BorderFactory.createEmptyBorder(30, 20, 24, 20));
        sidebar.setPreferredSize(new Dimension(202, 600));
        JPanel brand = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 8));
        JLabel mark = WorkspaceTheme.label("Desktop", 23, WorkspaceTheme.ACCENT);
        mark.setIcon(new WorkspaceIcon("notes", 28, WorkspaceTheme.ACCENT));
        brand.add(mark);
        sidebar.add(brand, BorderLayout.NORTH);
        JPanel navigation = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 10));
        JToggleButton todoTab = nav("My day", "todo", true);
        JToggleButton notesTab = nav("Notes", "notes", false);
        ButtonGroup group = new ButtonGroup(); group.add(todoTab); group.add(notesTab);
        navigation.add(WorkspaceTheme.label("WORKSPACE", 11, WorkspaceTheme.MUTED));
        navigation.add(todoTab); navigation.add(notesTab);
        JPanel navContainer = WorkspaceTheme.transparent(new BorderLayout());
        navContainer.add(navigation, BorderLayout.NORTH);
        sidebar.add(navContainer, BorderLayout.CENTER);
        todoTab.addActionListener(e -> { currentPage = "Todo"; pages.show(content, "Todo"); });
        notesTab.addActionListener(e -> { currentPage = "Notes"; pages.show(content, "Notes"); });
        content.add(todo, "Todo"); content.add(notes, "Notes");

        JPanel utilities = WorkspaceTheme.transparent(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton forecast = weather.compactButton();
        forecast.addActionListener(e -> {
            if (weatherDialog == null) {
                weatherDialog = new JDialog(this, "Your weather", false);
                weatherDialog.setContentPane(weather); weatherDialog.setSize(860, 600);
                weatherDialog.setLocationRelativeTo(this);
            }
            weatherDialog.setVisible(true); weatherDialog.toFront();
        });
        user.setToolTipText("User settings"); user.getAccessibleContext().setAccessibleName("User settings");
        JPopupMenu userMenu = new JPopupMenu();
        JMenuItem edit = new JMenuItem("Edit profile & location");
        edit.addActionListener(e -> { if (ProfileDialog.show(this, profile, false)) refreshProfile(); });
        JMenuItem api = new JMenuItem("AI connection settings");
        api.addActionListener(e -> new SettingsDialog(this, settings).setVisible(true));
        JMenuItem reset = new JMenuItem("Reset session profile");
        reset.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, "Reset this session's profile and weather location?\nYour notes and tasks will be kept.",
                    "Reset profile", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                applyActiveProfile("", "", "", "");
            }
        });
        userMenu.add(edit); userMenu.add(api); userMenu.addSeparator(); userMenu.add(reset);
        user.addActionListener(e -> userMenu.show(user, 0, user.getHeight()));
        utilities.add(forecast); utilities.add(user);
        header = new WorkspaceHeader(utilities);

        JPanel footer = WorkspaceTheme.transparent(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(10, 28, 18, 26));
        JButton assistant = WorkspaceTheme.primary("Ask assistant");
        assistant.setIcon(new WorkspaceIcon("robot", 23, Color.WHITE));
        assistant.setToolTipText("Ask about your notes or plan your next task");
        assistant.addActionListener(e -> {
            if ("Notes".equals(currentPage)) notes.openAssistant();
            else {
                if (agentDialog == null) {
                agentDialog = new JDialog(this, "Your assistant", false);
                JPanel body = new JPanel(new BorderLayout(0, 18));
                body.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
                body.add(WorkspaceTheme.label("What would you like to know about your notes?", 18, WorkspaceTheme.INK), BorderLayout.NORTH);
                body.add(agent, BorderLayout.CENTER); agentDialog.setContentPane(body);
                agentDialog.setSize(800, 720);
                agentDialog.setMinimumSize(new Dimension(620, 600));
                agentDialog.setLocationRelativeTo(this);
                }
                agentDialog.setVisible(true); agentDialog.toFront();
            }
        });
        footer.add(assistant, BorderLayout.EAST);
        JPanel workspace = new JPanel(new BorderLayout());
        workspace.add(header, BorderLayout.NORTH); workspace.add(content, BorderLayout.CENTER); workspace.add(footer, BorderLayout.SOUTH);
        root.add(sidebar, BorderLayout.WEST); root.add(workspace, BorderLayout.CENTER);
        setContentPane(root); setSize(1220, 800); setMinimumSize(new Dimension(1080, 700)); setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent event) {
                if (profile.name.isEmpty() && ProfileDialog.show(MainFrame.this, profile, true)) {
                    refreshProfile();
                }
            }
        });
    }
    private JToggleButton nav(String title, String icon, boolean selected) {
        JToggleButton b = new JToggleButton(title, new WorkspaceIcon(icon, 20, WorkspaceTheme.ACCENT), selected);
        b.setHorizontalAlignment(SwingConstants.LEFT); b.setIconTextGap(12);
        b.setPreferredSize(new Dimension(160, 46)); return b;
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
        weather.useProfileLocation(profile.city, profile.province, profile.country);
    }
}
