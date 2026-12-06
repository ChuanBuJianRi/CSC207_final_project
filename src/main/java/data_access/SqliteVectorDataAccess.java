package data_access;

import entity.Memory;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteConnection;
import use_case.agent.AgentDataAccessInterface;
import use_case.agent.MemoryEmbedding;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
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
import java.util.Locale;

/** SQLite text storage and sqlite-vec semantic retrieval in the same local file. */
public final class SqliteVectorDataAccess implements AgentDataAccessInterface, AutoCloseable {
    private final Path databasePath;
    private final Path extensionPath;
    private final MemoryEmbedding embedding;
    private final int topK;
    private boolean initialized;
    private boolean closed;

    public SqliteVectorDataAccess(Path databasePath, Path extensionPath, MemoryEmbedding embedding, int topK) {
        if (topK < 1 || embedding.dimensions() < 1 || embedding.dimensions() > 8192) {
            throw new IllegalArgumentException("Invalid search limit or embedding dimensions.");
        }
        this.databasePath = databasePath.toAbsolutePath().normalize();
        this.extensionPath = extensionPath.toAbsolutePath().normalize();
        this.embedding = embedding;
        this.topK = topK;
    }

    public static SqliteVectorDataAccess fromEnvironment() {
        return fromDatabase(SqliteDatabase.fromEnvironment());
    }

    public static SqliteVectorDataAccess fromDatabase(SqliteDatabase database) {
        Path directory = Path.of(DatabaseSettings.get("LOCAL_SEARCH_DIR", "database/local-search"));
        return new SqliteVectorDataAccess(
                database.getPath(),
                extensionIn(directory), new LocalE5Embedding(directory), 5);
    }

    public static Path extensionIn(Path directory) {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String suffix = os.contains("mac") ? "dylib" : os.contains("win") ? "dll" : "so";
        return directory.resolve("vec0." + suffix);
    }

    @Override
    public synchronized void save(Memory memory) {
        initialize();
        byte[] vector = vectorBytes(embedding.embedPassage(memory.getContent()));
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement =
                    connection.prepareStatement(
                            "INSERT INTO memory(id, content, source) VALUES (?, ?, ?) ON"
                                + " CONFLICT(id) DO UPDATE SET content=excluded.content,"
                                + " source=excluded.source")) {
                statement.setString(1, memory.getId());
                statement.setString(2, memory.getContent());
                statement.setString(3, memory.getSource());
                statement.executeUpdate();
                replaceVector(connection, memory.getId(), vector);
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException(
                    "Could not save the memory and its vector to SQLite.", exception);
        }
    }

    @Override
    public synchronized List<Memory> findRelevant(String query) {
        initialize();
        if (query == null || query.isBlank()) {
            return List.of();
        }
        byte[] vector = vectorBytes(embedding.embedQuery(query));
        String sql = "WITH matches AS (SELECT memory_id, distance FROM memory_vectors "
                + "WHERE embedding MATCH ? AND k = ?) "
                + "SELECT m.id, m.content, m.source FROM matches v "
                + "JOIN memory m ON m.id = v.memory_id ORDER BY v.distance, m.id";
        List<Memory> memories = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBytes(1, vector);
            statement.setInt(2, topK);
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) {
                    memories.add(new Memory(results.getString("id"), results.getString("content"),
                            results.getString("source")));
                }
            }
            return memories;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not search local memory vectors.", exception);
        }
    }

    private void initialize() {
        if (closed) {
            throw new IllegalStateException("The memory store is closed.");
        }
        if (initialized) {
            return;
        }
        if (!Files.isRegularFile(extensionPath)) {
            throw new IllegalStateException("Local search extension is missing. "
                    + "Run java database/SetupLocalSearch.java first (see database/README.md).");
        }
        new SqliteDatabase(databasePath).initializeSchema();
        try (Connection connection = connect()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(
                        "CREATE TABLE IF NOT EXISTS memory_embedding_config (id INTEGER PRIMARY KEY"
                            + " CHECK(id=1), model TEXT NOT NULL, dimensions INTEGER NOT NULL)");
                try (ResultSet config =
                        statement.executeQuery(
                                "SELECT model, dimensions FROM memory_embedding_config")) {
                    if (config.next() && (!embedding.modelId().equals(config.getString(1))
                            || embedding.dimensions() != config.getInt(2))) {
                        throw new IllegalStateException(
                                "Stored embeddings use another model. Rebuild the vector index"
                                    + " before changing models (see database/README.md).");
                    }
                }
                try (PreparedStatement config =
                        connection.prepareStatement(
                                "INSERT OR IGNORE INTO memory_embedding_config(id, model,"
                                    + " dimensions) VALUES (1, ?, ?)")) {
                    config.setString(1, embedding.modelId());
                    config.setInt(2, embedding.dimensions());
                    config.executeUpdate();
                }
                statement.executeUpdate(
                        "CREATE VIRTUAL TABLE IF NOT EXISTS memory_vectors USING vec0("
                                + "memory_id TEXT PRIMARY KEY, embedding FLOAT["
                                + embedding.dimensions()
                                + "] distance_metric=cosine)");
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
            backfill(connection);
            initialized = true;
        } catch (SQLException exception) {
            throw new IllegalStateException("Could not initialize sqlite-vec.", exception);
        }
    }

    private void backfill(Connection connection) throws SQLException {
        List<Memory> missing = new ArrayList<>();
        try (Statement statement = connection.createStatement();
                ResultSet results =
                        statement.executeQuery(
                                "SELECT m.id, m.content, m.source FROM memory m LEFT JOIN"
                                    + " memory_vectors v ON m.id = v.memory_id WHERE v.memory_id IS"
                                    + " NULL")) {
            while (results.next()) {
                missing.add(new Memory(results.getString(1), results.getString(2), results.getString(3)));
            }
        }
        // End the read transaction before doing potentially slow model inference.
        connection.commit();
        for (Memory memory : missing) {
            byte[] vector = vectorBytes(embedding.embedPassage(memory.getContent()));
            try {
                replaceVector(connection, memory.getId(), vector);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    private void replaceVector(Connection connection, String id, byte[] vector) throws SQLException {
        try (PreparedStatement delete =
                        connection.prepareStatement(
                                "DELETE FROM memory_vectors WHERE memory_id=?");
                PreparedStatement insert =
                        connection.prepareStatement(
                                "INSERT INTO memory_vectors(memory_id, embedding) VALUES (?, ?)")) {
            delete.setString(1, id);
            delete.executeUpdate();
            insert.setString(1, id);
            insert.setBytes(2, vector);
            insert.executeUpdate();
        }
    }

    private byte[] vectorBytes(float[] vector) {
        if (vector == null || vector.length != embedding.dimensions()) {
            throw new IllegalArgumentException("Embedding dimensions do not match the model.");
        }
        ByteBuffer bytes = ByteBuffer.allocate(vector.length * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        boolean nonzero = false;
        for (float value : vector) {
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Embedding values must be finite.");
            }
            nonzero |= value != 0;
            bytes.putFloat(value);
        }
        if (!nonzero) {
            throw new IllegalArgumentException("Embedding must not be a zero vector.");
        }
        return bytes.array();
    }

    private Connection connect() throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.enableLoadExtension(true);
        config.setBusyTimeout(5000);
        config.enforceForeignKeys(true);
        Connection connection =
                DriverManager.getConnection("jdbc:sqlite:" + databasePath, config.toProperties());
        try (PreparedStatement statement =
                connection.prepareStatement("SELECT load_extension(?)")) {
            statement.setString(1, extensionPath.toString());
            statement.execute();
            ((SQLiteConnection) connection).getDatabase().enable_load_extension(false);
            return connection;
        } catch (SQLException exception) {
            connection.close();
            throw exception;
        }
    }

    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            embedding.close();
        }
    }
}
