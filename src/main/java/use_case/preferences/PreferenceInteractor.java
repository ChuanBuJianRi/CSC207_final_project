package use_case.preferences;

public final class PreferenceInteractor implements PreferenceInputBoundary {
    private final PreferenceDataAccess preferences;
    public PreferenceInteractor(PreferenceDataAccess preferences) { this.preferences = preferences; }
    @Override public String get(WorkspacePreference preference) {
        String stored = preferences.get(preference.name());
        return preference.accepts(stored) ? stored : preference.defaultValue();
    }
    @Override public void set(WorkspacePreference preference, String value) {
        if (!preference.accepts(value)) {
            throw new IllegalArgumentException("Unknown workspace preference value.");
        }
        preferences.put(preference.name(), value);
    }
}
