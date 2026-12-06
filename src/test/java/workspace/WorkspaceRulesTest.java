package workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import data_access.InMemoryTaskDAO;

import entity.Task;
import entity.UserProfile;

import interface_adapter.profile.ProfileController;
import interface_adapter.todo.TaskSort;

import org.junit.jupiter.api.Test;

import use_case.profile.ProfileDataAccess;
import use_case.profile.ProfileInteractor;
import use_case.todo.add_task.AddTaskInputData;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.add_task.AddTaskOutputBoundary;
import use_case.todo.add_task.AddTaskOutputData;
import use_case.todo.details.TaskDetailsInteractor;
import use_case.todo.edit_task.EditTaskOutputBoundary;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

class WorkspaceRulesTest {
    private final Instant now = Instant.parse("2026-11-30T00:00:00Z");

    @Test void failedProfileSaveAndClearDoNotChangeDisplayedProfile() {
        ProfileController controller = new ProfileController(new ProfileInteractor(new ProfileDataAccess() {
            public UserProfile load() { return new UserProfile("Original", "Toronto", "ON", "CA"); }
            public void save(UserProfile profile) { throw new IllegalStateException("Disk full"); }
            public void clear() { throw new IllegalStateException("Disk full"); }
        }));
        assertThrows(IllegalArgumentException.class, () -> controller.save("  ", "", "", ""));
        assertThrows(
                IllegalArgumentException.class, () -> controller.save("Name", "Toronto", "", ""));
        assertThrows(IllegalStateException.class, () -> controller.save("Changed", "", "", ""));
        assertEquals("Original", controller.current().getName());
        assertThrows(IllegalStateException.class, controller::clear);
        assertEquals("Toronto", controller.current().getCity());
    }

    @Test void taskSortUsesDatesAndStableInputOrderWithoutMutatingSource() {
        Task old = new Task("old", "Zulu", false, now, null, null);
        Task recent =
                new Task("recent", "alpha", false, now.plusSeconds(1), now.plusSeconds(60), null);
        Task legacy = new Task("legacy", "Beta", false);
        List<Task> source = List.of(legacy, old, recent);
        assertEquals(List.of(recent, old, legacy), TaskSort.NEWEST.apply(source));
        assertEquals(List.of(old, recent, legacy), TaskSort.OLDEST.apply(source));
        assertEquals(List.of(recent, legacy, old), TaskSort.TITLE.apply(source));
        assertEquals(List.of(recent, old, legacy), TaskSort.DUE.apply(source));
        assertEquals(List.of(legacy, old, recent), source);
        assertEquals(
                List.of("legacy", "old", "recent"),
                source.stream().map(Task::getId).collect(java.util.stream.Collectors.toList()));
    }

    @Test void everyTaskSortKeepsCompletedTasksBelowPendingTasks() {
        Task pendingOld = new Task("p1", "Zulu", false, now, now.plusSeconds(20), null);
        Task pendingNew =
                new Task("p2", "Alpha", false, now.plusSeconds(1), now.plusSeconds(10), null);
        Task doneOld = new Task("d1", "Zulu", true, now, now.plusSeconds(20), now);
        Task doneNew = new Task("d2", "Alpha", true, now.plusSeconds(1), now.plusSeconds(10), now);
        List<Task> source = List.of(pendingOld, doneOld, pendingNew, doneNew);
        List<Task> newestFirst = List.of(pendingNew, pendingOld, doneNew, doneOld);
        assertEquals(newestFirst, TaskSort.NEWEST.apply(source));
        assertEquals(newestFirst, TaskSort.TITLE.apply(source));
        assertEquals(newestFirst, TaskSort.DUE.apply(source));
        assertEquals(List.of(pendingOld, pendingNew, doneOld, doneNew), TaskSort.OLDEST.apply(source));
        assertEquals(List.of(pendingOld, doneOld, pendingNew, doneNew), source);
    }

    @Test void completionTimingUsesExactBoundariesAndReopenClearsTimestamp() {
        Task task = new Task("t", "Study", false, now, now, null);
        assertEquals(Task.CompletionTiming.ON_TIME, task.withCompletion(true, now).completionTiming());
        assertEquals(
                Task.CompletionTiming.WITHIN_ONE_DAY,
                task.withCompletion(true, now.plusSeconds(86400)).completionTiming());
        assertEquals(Task.CompletionTiming.LATE, task.withCompletion(true, now.plusSeconds(86401)).completionTiming());
        Task finished = task.withCompletion(true, now);
        assertSame(finished, finished.withCompletion(true, now.plusSeconds(90000)));
        assertNull(finished.withCompletion(false, now).getCompletedAt());
        assertEquals(
                Task.CompletionTiming.UNKNOWN, new Task("old", "Legacy", true).completionTiming());
    }

    @Test void createCapturesClockAndDeadlineInOneSaveAndSupportsReopening() {
        InMemoryTaskDAO tasks = new InMemoryTaskDAO();
        new AddTaskInteractor(
                        tasks,
                        new AddTaskOutputBoundary() {
                            public void prepareSuccessView(AddTaskOutputData result) {}

                            public void prepareFailView(String error) {
                                fail(error);
                            }
                        },
                        Clock.fixed(now, ZoneOffset.UTC))
                .execute(new AddTaskInputData("  Study  ", now.plusSeconds(3600)));
        Task saved = tasks.findAll().get(0);
        assertEquals(now, saved.getCreatedAt());
        assertEquals(now.plusSeconds(3600), saved.getDueAt());
        assertEquals("Study", saved.getTitle());
        TaskDetailsInteractor details = new TaskDetailsInteractor(tasks, new EditTaskOutputBoundary() {
            public void prepareEditedTask(Task task) { }
            public void prepareFailView(String error) { fail(error); }
        }, Clock.fixed(now.plusSeconds(30), ZoneOffset.UTC));
        details.setCompleted(saved.getId(), true);
        assertEquals(now.plusSeconds(30), tasks.findAll().get(0).getCompletedAt());
        details.setCompleted(saved.getId(), false);
        assertFalse(tasks.findAll().get(0).isCompleted());
        assertNull(tasks.findAll().get(0).getCompletedAt());
        details.setDueAt(saved.getId(), null);
        assertNull(tasks.findAll().get(0).getDueAt());
    }
}
