package use_case.preferences;

import java.util.List;

public enum WorkspacePreference {
    TASK_SORT("NEWEST", "OLDEST", "TITLE", "DUE", "PRIORITY"),
    NOTE_SORT("UPDATED", "CREATED", "TITLE"),
    TASK_FILTER("ALL", "PENDING", "DONE"),
    LAST_PAGE("Todo", "Notes", "Calendar"),
    ONBOARDING("PENDING", "DISMISSED");

    private final List<String> values;
    WorkspacePreference(String... values) { this.values = List.of(values); }
    public String defaultValue() { return values.get(0); }
    public boolean accepts(String value) { return value != null && values.contains(value); }
}
