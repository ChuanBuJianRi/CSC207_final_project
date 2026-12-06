package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import use_case.agent.AgentToolCall;
import use_case.agent.AgentToolResult;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;

class AgentDraftCardTest {
    @Test void taskDateIsSeparateEditableAndValidated() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AgentDraftCard card = new AgentDraftCard(new AgentToolCall("c1", "add_task",
                    "{\"title\":\"CSC 236 review\",\"dueAt\":\"2026-12-18T23:59\"}"));
            assertEquals("CSC 236 review", card.titleField.getText());
            assertEquals("2026-12-18 23:59", card.dueField.valueText());
            card.dueField.load("2026-12-17 20:00");
            card.confirm.doClick(0);
            JSONObject approved = new JSONObject(card.decision.join().getArgumentsJson());
            assertEquals("CSC 236 review", approved.getString("title"));
            assertEquals("2026-12-17T20:00", approved.getString("dueAt"));
            assertFalse(card.dueField.isEnabled());
        });
    }

    @Test void sharedDeadlineValidationKeepsInvalidDraftEditableAndDisplaysTheReason() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AgentDraftCard card = new AgentDraftCard(new AgentToolCall("c1", "add_task",
                    "{\"title\":\"Review\",\"dueAt\":\"0000-12-18\"}"));
            card.confirm.doClick(0);
            assertFalse(card.decision.isDone());
            assertTrue(card.dueField.isEnabled());
            assertEquals("Choose a valid due date or Clear before creating.", card.status.getText());
            card.dueField.load("2026-12-18");
            card.confirm.doClick(0);
            JSONObject approved = new JSONObject(card.decision.join().getArgumentsJson());
            assertEquals("2026-12-18T23:59", approved.getString("dueAt"));
        });
    }

    @Test void clearingDeadlineKeepsOnlyTheTaskNameAndDateOnlyUsesEndOfDay() throws Exception {
        assertEquals(java.time.LocalDateTime.of(2026, 12, 18, 23, 59), AgentDraftCard.parseDue("2026-12-18"));
        SwingUtilities.invokeAndWait(() -> {
            AgentDraftCard card = new AgentDraftCard(new AgentToolCall("c1", "add_task",
                    "{\"title\":\"CSC 236 review\",\"dueAt\":\"2026-12-18T23:59\"}"));
            card.clearDue.doClick(0);
            card.confirm.doClick(0);
            assertFalse(new JSONObject(card.decision.join().getArgumentsJson()).has("dueAt"));
            assertNull(card.confirmedDue());
        });
    }

    @Test void confirmUsesEditedFieldsAndLocksAgainstDuplicateClicks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AgentDraftCard card = new AgentDraftCard(new AgentToolCall("c1", "create_note",
                    "{\"title\":\"Original\",\"markdown\":\"AI body\",\"tags\":[\"Old\"]}"));
            assertFalse(card.decision.isDone());
            card.titleField.setText("My title");
            card.bodyField.setText("# My edited body\n\u4e2d\u82f1 notes");
            card.tagsField.setText("Study, Class, Study");
            card.confirm.doClick(0);
            AgentToolCall approved = card.decision.join();
            JSONObject fields = new JSONObject(approved.getArgumentsJson());
            assertEquals("My title", fields.getString("title"));
            assertEquals("# My edited body\n\u4e2d\u82f1 notes", fields.getString("markdown"));
            assertEquals(2, fields.getJSONArray("tags").length());
            assertEquals("c1", approved.getId());
            assertFalse(card.confirm.isEnabled());
            assertEquals("Creating…", card.status.getText());
            card.confirm.doClick(0);
            assertSame(approved, card.decision.join());
            card.showResult(AgentToolResult.success("c1", "create_note", "saved"));
            assertEquals("Note created.", card.status.getText());
        });
    }

    @Test void blankTitleStaysEditableAndDiscardReturnsNoCreation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AgentDraftCard card = new AgentDraftCard(new AgentToolCall("c1", "add_task", "{\"title\":\"Task\"}"));
            card.titleField.setText("  ");
            card.confirm.doClick(0);
            assertFalse(card.decision.isDone());
            assertTrue(card.titleField.isEditable());
            card.discard.doClick(0);
            assertNull(card.decision.join());
            assertFalse(card.confirm.isEnabled());
            assertTrue(card.status.getText().contains("Nothing was saved"));
        });
    }

    @Test void clearingChatReleasesWorkerWithoutCreatingAnything() throws Exception {
        FutureTask<MarkdownTranscript> build = new FutureTask<>(MarkdownTranscript::new);
        SwingUtilities.invokeAndWait(build);
        MarkdownTranscript transcript = build.get();
        FutureTask<use_case.agent.AgentCreationReview> start = new FutureTask<>(transcript::newCreationReview);
        SwingUtilities.invokeAndWait(start);
        FutureTask<AgentToolCall> worker = new FutureTask<>(() -> start.get().review(
                new AgentToolCall("c1", "add_task", "{\"title\":\"Task\"}")));
        Thread thread = new Thread(worker);
        thread.setDaemon(true);
        thread.start();
        SwingUtilities.invokeAndWait(transcript::clear);
        assertNull(worker.get(3, TimeUnit.SECONDS));
    }

    @Test void failedSaveKeepsDraftReadableAndNeverClaimsSuccess() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AgentDraftCard card = new AgentDraftCard(new AgentToolCall("c1", "add_task", "{\"title\":\"Keep this\"}"));
            card.confirm.doClick(0);
            card.showResult(AgentToolResult.failure("c1", "add_task", "Storage failed."));
            assertEquals("Keep this", card.titleField.getText());
            assertTrue(card.status.getText().startsWith("Not created."));
            assertEquals("Storage failed.", card.status.getToolTipText());
        });
    }
}
