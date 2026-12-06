package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import app.TodoAgentToolFactory;

import data_access.SqliteDatabase;
import data_access.SqliteNoteDAO;
import data_access.SqliteTaskDAO;

import entity.Memory;

import interface_adapter.agent.AgentPresenter;
import interface_adapter.agent.AgentToolDispatcher;
import interface_adapter.agent.AgentViewModel;
import interface_adapter.notes.CreateNoteTool;
import interface_adapter.notes.NotesToolCaptures;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import use_case.agent.AgentCreationReview;
import use_case.agent.AgentDataAccessInterface;
import use_case.agent.AgentInputData;
import use_case.agent.AgentInteractor;
import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolExecutor;
import use_case.agent.OpenAiGateway;
import use_case.agent.OpenAiResponse;
import use_case.notes.create_note.CreateNoteInteractor;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

class AgentCreationFlowTest {
    @TempDir Path directory;

    @ParameterizedTest
    @CsvSource({"add_task,true", "add_task,false", "create_note,true", "create_note,false"})
    void chatDraftPersistsOnlyTheConfirmedEdits(String tool, boolean confirm) throws Exception {
        SqliteDatabase database = new SqliteDatabase(directory.resolve("drafts.db"));
        database.initializeSchema();
        SqliteTaskDAO tasks = new SqliteTaskDAO(database);
        SqliteNoteDAO notes = new SqliteNoteDAO(database);
        NotesToolCaptures.Create capture = new NotesToolCaptures.Create(null);
        java.util.List<AgentToolExecutor> executors = new java.util.ArrayList<>(
                TodoAgentToolFactory.create(tasks, () -> { }, task -> false));
        executors.add(new CreateNoteTool(new CreateNoteInteractor(notes, capture), capture));
        AtomicInteger requests = new AtomicInteger();
        OpenAiGateway gateway = request -> requests.getAndIncrement() == 0
                ? OpenAiResponse.toolCalls("Review this draft.", List.of(
                        new AgentToolCall("draft-1", tool, "{\"title\":\"AI proposal\"}")))
                : OpenAiResponse.success("Finished reviewing the draft.");
        AgentDataAccessInterface memory = new AgentDataAccessInterface() {
            @Override public List<Memory> findRelevant(String query) { return List.of(); }
            @Override public void save(Memory item) { }
        };
        AgentInteractor agent = new AgentInteractor(gateway, new AgentPresenter(new AgentViewModel()),
                memory, new AgentToolDispatcher(executors));
        MarkdownTranscript transcript = onEdt(MarkdownTranscript::new);

        AgentCreationReview review = onEdt(transcript::newCreationReview);
        FutureTask<Void> work = new FutureTask<>(() -> {
            agent.execute(new AgentInputData("Create something", "test-model", "medium", review));
            return null;
        });
        Thread worker = new Thread(work);
        worker.setDaemon(true);
        worker.start();
        try {
            AgentDraftCard card = awaitCard(transcript);
            assertFalse(work.isDone());
            assertTrue(tasks.findAll().isEmpty());
            assertTrue(notes.search(null, null).isEmpty());
            onEdt(
                    () -> {
                        card.titleField.setText("My reviewed title");
                        card.bodyField.setText("# Edited content");
                        card.tagsField.setText("Study, Project");
                        card.dueField.load("2026-12-18 23:59");
                        if (confirm) {
                            card.confirm.doClick(0);
                            card.confirm.doClick(0);
                        } else {
                            card.discard.doClick(0);
                        }
                        return null;
                    });
            work.get(5, TimeUnit.SECONDS);
            onEdt(() -> null);
            int expected = confirm ? 1 : 0;
            if ("add_task".equals(tool)) {
                assertEquals(expected, new SqliteTaskDAO(database).findAll().size());
                if (confirm) {
                    assertEquals("My reviewed title", tasks.findAll().get(0).getTitle());
                    assertEquals(java.time.LocalDateTime.of(2026, 12, 18, 23, 59),
                            new SqliteTaskDAO(database).findAll().get(0).getDueAt()
                                    .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime());
                }
                assertTrue(notes.search(null, null).isEmpty());
            } else {
                assertEquals(expected, new SqliteNoteDAO(database).search(null, null).size());
                if (confirm) {
                    assertEquals("My reviewed title", notes.search(null, null).get(0).getTitle());
                    assertEquals("# Edited content", notes.search(null, null).get(0).getMarkdown());
                    assertEquals(
                            java.util.Set.of("Study", "Project"),
                            new java.util.HashSet<>(notes.search(null, null).get(0).getTags()));
                }
                assertTrue(tasks.findAll().isEmpty());
            }
            assertTrue(
                    onEdt(() -> card.status.getText())
                            .contains(confirm ? "created." : "Nothing was saved."));
        } finally {
            onEdt(
                    () -> {
                        transcript.clear();
                        return null;
                    });
            worker.interrupt();
        }
    }

    private static AgentDraftCard awaitCard(MarkdownTranscript transcript) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < until) {
            AgentDraftCard card =
                    onEdt(
                            () -> {
                                for (java.awt.Component child : transcript.getComponents()) {
                                    if (child instanceof AgentDraftCard) {
                                        return (AgentDraftCard) child;
                                    }
                                }
                                return null;
                            });
            if (card != null) {
                return card;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("No editable creation card appeared.");
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
