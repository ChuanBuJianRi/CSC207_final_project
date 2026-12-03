package data_access;

import entity.Event;
import use_case.calendar.EventDataAccessInterface;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Calendar persistence in the same SQLite file as notes and tasks. */
public final class SqliteEventDAO implements EventDataAccessInterface {
    private final SqliteDatabase database;

    public SqliteEventDAO(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public void save(Event event) {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO calendar_event (id, title, local_time) VALUES (?, ?, ?)")) {
            statement.setString(1, event.getId());
            statement.setString(2, event.getTitle());
            statement.setString(3, event.getTime());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save the event.", exception);
        }
    }

    @Override
    public List<Event> findAll() {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, title, local_time FROM calendar_event ORDER BY local_time, id");
             ResultSet rows = statement.executeQuery()) {
            List<Event> events = new ArrayList<>();
            while (rows.next()) {
                events.add(new Event(rows.getString("id"), rows.getString("title"), rows.getString("local_time")));
            }
            return List.copyOf(events);
        } catch (SQLException | IllegalArgumentException exception) {
            throw new IllegalStateException("Could not load calendar events.", exception);
        }
    }

    @Override
    public boolean delete(String eventId) {
        try (Connection connection = database.connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM calendar_event WHERE id = ?")) {
            statement.setString(1, eventId);
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not delete the event.", exception);
        }
    }
}
