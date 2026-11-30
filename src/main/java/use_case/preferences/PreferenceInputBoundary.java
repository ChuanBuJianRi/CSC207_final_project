package use_case.preferences;

public interface PreferenceInputBoundary {
    String get(WorkspacePreference preference);
    void set(WorkspacePreference preference, String value);
}
