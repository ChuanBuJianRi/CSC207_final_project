package data_access;

import entity.Memory;
import use_case.agent.AgentDataAccessInterface;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class SqliteDataAccess implements AgentDataAccessInterface {
    private final String url;

    public SqliteDataAccess(Path databasePath) {
        Path absolutePath = databasePath.toAbsolutePath().normalize();
        this.url = "jdbc:sqlite:" + absolutePath;
        try {
            Files.createDirectories(absolutePath.getParent());
            try (Connection connection = connect();
                 Statement statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE IF NOT EXISTS memory ("
                        + "id TEXT PRIMARY KEY NOT NULL,"
                        + "content TEXT NOT NULL,"
                        + "source TEXT)");
            }
        } catch (IOException | SQLException exception) {
            throw new IllegalStateException("Could not initialize the SQLite database.", exception);
        }
    }

    public static SqliteDataAccess fromEnvironment() {
        return new SqliteDataAccess(SqliteDatabase.fromEnvironment().getPath());
    }

    @Override
    public void save(Memory memory) {
        String sql =
                "INSERT INTO memory (id, content, source) VALUES (?, ?, ?) ON CONFLICT(id) DO"
                    + " UPDATE SET content = excluded.content, source = excluded.source";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, memory.getId());
            statement.setString(2, memory.getContent());
            statement.setString(3, memory.getSource());
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not save the memory to SQLite.", exception);
        }
    }

    @Override
    public List<Memory> findRelevant(String query) {
        String sql =
                "SELECT id, content, source FROM memory WHERE id = ? OR content LIKE ? ESCAPE '!'"
                    + " ORDER BY id";
        List<Memory> memories = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, query);
            statement.setString(
                    2, "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) {
                    memories.add(
                            new Memory(
                                    results.getString("id"),
                                    results.getString("content"),
                                    results.getString("source")));
                }
            }
            return memories;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not search memories in SQLite.", exception);
        }
    }

    public Memory findById(String id) {
        String sql = "SELECT id, content, source FROM memory WHERE id = ?";
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, id);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) {
                    return null;
                }
                return new Memory(
                        results.getString("id"),
                        results.getString("content"),
                        results.getString("source"));
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not read the memory from SQLite.", exception);
        }
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url);
    }

}
