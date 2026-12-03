package use_case.preferences;

public interface PreferenceDataAccess {
    String get(String key);
    void put(String key, String value);
}
