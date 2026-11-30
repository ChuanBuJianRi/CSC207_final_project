package data_access;

import entity.Event;
import use_case.calendar.EventDataAccessInterface;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores calendar events in the shared local SQLite database.
 */
public final class SqliteEventDAO implements EventDataAccessInterface {
    private final SqliteDatabase database;

    public SqliteEventDAO(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public void save(Event event) {
        String sql = "INSERT INTO calendar_event (id, title, event_time) VALUES (?, ?, ?)";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, event.getId());
            statement.setString(2, event.getTitle());
            statement.setString(3, event.getTime() == null ? "" : event.getTime());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save the event.", exception);
        }
    }

    @Override
    public List<Event> findAll() {
        String sql = "SELECT id, title, event_time FROM calendar_event "
                + "ORDER BY event_time ASC, creation_order ASC";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<Event> events = new ArrayList<>();
            while (rows.next()) {
                events.add(new Event(
                        rows.getString("id"),
                        rows.getString("title"),
                        rows.getString("event_time")));
            }
            return List.copyOf(events);
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not load events.", exception);
        }
    }

    @Override
    public boolean delete(String eventId) {
        String sql = "DELETE FROM calendar_event WHERE id = ?";
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, eventId);
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not delete the event.", exception);
        }
    }
}
