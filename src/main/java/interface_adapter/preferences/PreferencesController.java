package interface_adapter.preferences;

import use_case.preferences.PreferenceInputBoundary;
import use_case.preferences.WorkspacePreference;

public final class PreferencesController {
    private final PreferenceInputBoundary preferences;
    public PreferencesController(PreferenceInputBoundary preferences) { this.preferences = preferences; }
    public String get(WorkspacePreference key) { return preferences.get(key); }
    public void set(WorkspacePreference key, String value) { preferences.set(key, value); }
}
