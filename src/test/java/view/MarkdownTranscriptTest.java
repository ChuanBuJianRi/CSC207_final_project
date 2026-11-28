package view;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownTranscriptTest {
    @Test
    void rendersAssistantMarkdownAsHtml() throws Exception {
        MarkdownTranscript transcript = onEdtValue(() -> new MarkdownTranscript());
        onEdt(() -> {
            transcript.addUserMessage("What is this?");
            transcript.beginAssistantMessage();
            transcript.appendChunk("**bold** and `code`");
            transcript.finishAssistantMessage("**bold** and `code`", "");
        });

        String html = transcript.getHtml();
        assertTrue(html.contains("<strong>bold</strong>"));
        assertTrue(html.contains("<code>code</code>"));
        assertEquals(1, count(transcript.getText(), "bold"));
    }

    @Test
    void streamsChunksAndDoesNotDuplicateTheFinalResponse() throws Exception {
        MarkdownTranscript transcript = onEdtValue(() -> new MarkdownTranscript());
        onEdt(() -> {
            transcript.beginAssistantMessage();
            transcript.appendChunk("Hel");
            transcript.appendChunk("lo");
            transcript.finishAssistantMessage("Hello", "");
        });

        assertEquals("Agent: Hello\n\n", transcript.getText());
        assertEquals(1, count(transcript.getText(), "Hello"));
    }

    @Test
    void showsFinalContentWhenNothingWasStreamed() throws Exception {
        MarkdownTranscript transcript = onEdtValue(() -> new MarkdownTranscript());
        onEdt(() -> {
            transcript.beginAssistantMessage();
            transcript.finishAssistantMessage("# Heading", "");
        });

        assertTrue(transcript.getText().contains("# Heading"));
        assertTrue(transcript.getHtml().contains("<h1>"));
        assertTrue(transcript.getHtml().contains("Heading"));
    }

    @Test
    void rendersQuotedMessagesAndErrors() throws Exception {
        MarkdownTranscript transcript = onEdtValue(() -> new MarkdownTranscript());
        onEdt(() -> {
            transcript.addQuotedMessage("Calculus", "the chain rule");
            transcript.beginAssistantMessage();
            transcript.finishAssistantMessage(null, "Note not found.");
        });

        String text = transcript.getText();
        assertTrue(text.contains("Quoted: From \"Calculus\":"));
        assertTrue(text.contains("the chain rule"));
        assertTrue(text.contains("Note not found."));
        assertFalse(transcript.getHtml().isEmpty());
    }

    private static <T> T onEdtValue(java.util.concurrent.Callable<T> callable) throws Exception {
        FutureTask<T> task = new FutureTask<>(callable);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void onEdt(Runnable runnable) throws Exception {
        SwingUtilities.invokeAndWait(runnable);
    }

    private static int count(String text, String needle) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(needle, index)) >= 0) {
            count++;
            index += needle.length();
        }
        return count;
    }
}
