package view;

import interface_adapter.settings.SettingsController;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;

public class MainFrame extends JFrame {
    public MainFrame(WeatherPanel weatherPanel, AgentPanel agentPanel, TodoPanel todoPanel, NotesPanel notesPanel,
                     SettingsController settingsController) {
        super("Desktop Assistant");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Weather", weatherPanel);
        tabs.addTab("Agent", agentPanel);
        tabs.addTab("Todo", todoPanel);
        tabs.addTab("Notes", notesPanel);

        JButton settingsButton = new JButton("Settings");
        settingsButton.addActionListener(event ->
                new SettingsDialog(this, settingsController).setVisible(true));
        JPanel topBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 4));
        topBar.add(settingsButton);

        JPanel root = new JPanel(new BorderLayout());
        root.add(topBar, BorderLayout.NORTH);
        root.add(tabs, BorderLayout.CENTER);
        setContentPane(root);
        pack();
        setMinimumSize(new Dimension(1000, 600));
        setLocationRelativeTo(null);
    }
}
