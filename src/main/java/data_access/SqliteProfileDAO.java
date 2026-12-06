package data_access;

import entity.UserProfile;
import use_case.profile.ProfileDataAccess;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public final class SqliteProfileDAO implements ProfileDataAccess {
    private final SqliteDatabase database;
    public SqliteProfileDAO(SqliteDatabase database) { this.database = database; }
    @Override public UserProfile load() {
        try (Connection connection = database.connect();
                PreparedStatement query =
                        connection.prepareStatement(
                                "SELECT name, city, region, country FROM user_profile WHERE id ="
                                    + " 1");
                ResultSet rows = query.executeQuery()) {
            return rows.next()
                    ? new UserProfile(
                            rows.getString(1),
                            rows.getString(2),
                            rows.getString(3),
                            rows.getString(4))
                    : UserProfile.empty();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not load your profile.", error);
        }
    }
    @Override public void save(UserProfile profile) {
        try (Connection connection = database.connect();
                PreparedStatement query =
                        connection.prepareStatement(
                                "INSERT INTO user_profile (id, name, city, region, country) VALUES"
                                    + " (1, ?, ?, ?, ?) ON CONFLICT(id) DO UPDATE SET"
                                    + " name=excluded.name, city=excluded.city,"
                                    + " region=excluded.region, country=excluded.country")) {
            query.setString(1, profile.getName());
            query.setString(2, profile.getCity());
            query.setString(3, profile.getRegion());
            query.setString(4, profile.getCountry());
            query.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException(
                    "Could not save your profile. Please try again.", error);
        }
    }
    @Override public void clear() {
        try (Connection connection = database.connect();
                PreparedStatement query =
                        connection.prepareStatement("DELETE FROM user_profile WHERE id = 1")) {
            query.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("Could not clear your profile.", error);
        }
    }
}
