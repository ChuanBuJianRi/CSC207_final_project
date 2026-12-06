package view;

import java.awt.BorderLayout;
import java.awt.GridLayout;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** First-run/profile editor. The caller saves accepted changes through the profile use case. */
final class ProfileDialog {
    static final class Profile {
        String name = "";
        String city = "";
        String province = "";
        String country = "";
    }
    static boolean show(JFrame owner, Profile profile, boolean first) {
        JTextField name = new JTextField(profile.name, 22);
        LocationPicker location = new LocationPicker(profile.country, profile.province, profile.city);
        JPanel panel = WorkspaceTheme.transparent(new BorderLayout(0, 20));
        JPanel heading = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 6));
        heading.add(
                WorkspaceTheme.label(
                        first ? "Set up your profile" : "Your workspace", 24, WorkspaceTheme.INK));
        heading.add(new JLabel("Choose a name and a location for your weather."));
        JPanel fields = WorkspaceTheme.transparent(new GridLayout(0, 2, 12, 12));
        fields.add(new JLabel("Display name"));
        fields.add(name);
        JPanel form = WorkspaceTheme.transparent(new BorderLayout(0, 12));
        form.add(fields, BorderLayout.NORTH);
        form.add(location, BorderLayout.CENTER);
        panel.add(heading, BorderLayout.NORTH);
        panel.add(form, BorderLayout.CENTER);
        JPanel footnotes = WorkspaceTheme.transparent(new GridLayout(0, 1, 0, 5));
        footnotes.add(
                WorkspaceTheme.label(
                        "Local profile · saved on this computer", 12, WorkspaceTheme.MUTED));
        footnotes.add(
                WorkspaceTheme.label(
                        "Location data: Countries States Cities Database · ODbL 1.0",
                        10,
                        WorkspaceTheme.MUTED));
        panel.add(footnotes, BorderLayout.SOUTH);
        while (true) {
            int choice =
                    JOptionPane.showOptionDialog(
                            owner,
                            panel,
                            first ? "Welcome to " + AppBranding.NAME : "User settings",
                            JOptionPane.DEFAULT_OPTION,
                            JOptionPane.PLAIN_MESSAGE,
                            null,
                            new String[] {"Apply", first ? "Continue as guest" : "Cancel"},
                            "Apply");
            if (choice != 0) {
                return false;
            }
            if (name.getText().isBlank() || !location.isCompleteOrEmpty()) {
                JOptionPane.showMessageDialog(
                        owner,
                        "Enter a display name. Select Country, Province / State, then City, or"
                            + " clear location. Wait for the location list to finish loading.");
                continue;
            }
            profile.name = name.getText().strip();
            profile.city = location.cityName();
            profile.province = location.regionCode();
            profile.country = location.countryCode();
            return true;
        }
    }
}
