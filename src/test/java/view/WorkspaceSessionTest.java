package view;

import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class WorkspaceSessionTest {
    @Test void nestedFoldersKeepStableMembershipAndAllowNamesInDifferentParents() {
        WorkspaceSession s = new WorkspaceSession();
        String school = s.createFolder("School");
        String personal = s.createFolder("Personal");
        String course = s.createFolder(school, "CSC236");
        String lectures = s.createFolder(course, "Lectures");
        String other = s.createFolder(personal, "Lectures");
        s.moveNote("note", lectures);
        assertEquals(java.util.List.of(course), s.children(school));
        assertEquals(course, s.parentFolder(lectures));
        assertThrows(IllegalArgumentException.class, () -> s.createFolder(course, " lectures "));
        s.renameFolder(school, "University");
        assertEquals("University / CSC236 / Lectures", s.folderPath(lectures));
        assertTrue(s.includes(lectures, "note"));
        assertFalse(s.includes(course, "note"));
        s.deleteFolder(school);
        assertTrue(s.includes(WorkspaceSession.INBOX, "note"));
        assertFalse(s.folders().contains(lectures));
        assertTrue(s.folders().contains(other));
    }
    @Test void folderRenameAndDeletePreserveNoteMembershipWithoutDeletingNotes() {
        WorkspaceSession s = new WorkspaceSession();
        String folder = s.createFolder("Class"); s.moveNote("note-1", folder);
        s.renameFolder(folder, "University");
        assertEquals("University", s.folderName(folder));
        assertTrue(s.includes(folder, "note-1"));
        assertFalse(s.includes(WorkspaceSession.INBOX, "note-1"));
        s.deleteFolder(folder);
        assertTrue(s.includes(WorkspaceSession.INBOX, "note-1"));
        assertTrue(s.includes(WorkspaceSession.ALL, "note-1"));
        assertThrows(IllegalArgumentException.class, () -> s.deleteFolder(WorkspaceSession.INBOX));
        assertThrows(IllegalArgumentException.class, () -> s.createFolder("  "));
        assertThrows(IllegalArgumentException.class, () -> s.createFolder(WorkspaceSession.ALL));
    }
    @Test void completionMoodsUseTheRecordedCompletionTimeAndExact24HourBoundary() {
        WorkspaceSession s = new WorkspaceSession();
        LocalDateTime due = LocalDateTime.of(2026, 11, 28, 15, 0);
        s.setDue("early", due); s.completed("early", due.minusDays(7));
        s.setDue("on-time", due); s.completed("on-time", due);
        s.setDue("slightly-late", due); s.completed("slightly-late", due.plusHours(24));
        s.setDue("late", due); s.completed("late", due.plusHours(24).plusSeconds(1));
        assertEquals("happy", s.mood("on-time"));
        assertEquals("happy", s.mood("early"));
        assertEquals("neutral", s.mood("slightly-late"));
        assertEquals("sad", s.mood("late"));
        s.completed("on-time", due.plusDays(5));
        assertEquals("happy", s.mood("on-time"));
        s.setDue("on-time", null);
        assertEquals("", s.mood("on-time"));
        s.setDue("unknown-completion", due);
        assertEquals("", s.mood("unknown-completion"));
    }
    @Test void prototypeStateDoesNotSurviveNewWorkspaceInstances() {
        WorkspaceSession first = new WorkspaceSession(); String id = first.createFolder("Temporary");
        assertFalse(new WorkspaceSession().folders().contains(id));
    }
}
