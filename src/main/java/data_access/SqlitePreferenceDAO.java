package data_access;

import use_case.preferences.PreferenceDataAccess;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class SqlitePreferenceDAO implements PreferenceDataAccess {
    private final SqliteDatabase database;
    public SqlitePreferenceDAO(SqliteDatabase database) { this.database = database; }
    @Override public String get(String key) {
        try (Connection connection = database.connect();
                PreparedStatement query =
                        connection.prepareStatement(
                                "SELECT value FROM workspace_preference WHERE key = ?")) {
            query.setString(1, key);
            try (ResultSet rows = query.executeQuery()) { return rows.next() ? rows.getString(1) : null; }
        } catch (SQLException error) {
            throw new IllegalStateException("Could not load workspace preferences.", error);
        }
    }
    @Override public void put(String key, String value) {
        try (Connection connection = database.connect();
                PreparedStatement query =
                        connection.prepareStatement(
                                "INSERT INTO workspace_preference (key, value) VALUES (?, ?)"
                                        + " ON CONFLICT(key) DO UPDATE SET value=excluded.value")) {
            query.setString(1, key);
            query.setString(2, value);
            query.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException(
                    "Could not save your preference. Please try again.", error);
        }
    }
}
