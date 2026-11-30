package data_access;

import entity.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteEventDAOTest {
    @TempDir
    Path directory;

    @Test
    void savesListsChronologicallyAndDeletesEvents() {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("events.db"));
        database.initializeSchema();
        SqliteEventDAO dao = new SqliteEventDAO(database);

        dao.save(new Event("e2", "Final Exam", "2026-12-10 09:00"));
        dao.save(new Event("e1", "Study Group", "2026-12-01 14:30"));

        List<Event> loaded = dao.findAll();
        assertEquals(2, loaded.size());
        assertEquals("e1", loaded.get(0).getId());
        assertEquals("Study Group", loaded.get(0).getTitle());
        assertEquals("2026-12-01 14:30", loaded.get(0).getTime());
        assertEquals("e2", loaded.get(1).getId());

        assertTrue(dao.delete("e1"));
        assertFalse(dao.delete("missing"));
        assertEquals(1, dao.findAll().size());
        assertEquals("e2", dao.findAll().get(0).getId());
    }
}
