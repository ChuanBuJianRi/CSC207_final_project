package interface_adapter.agent;

import entity.Note;

/** Adapts note commands and context into an Agent request without Swing dependencies. */
public final class NoteAgentPrompts {
    private NoteAgentPrompts() { }

    public static String summarizePrompt(Note note) {
        return note == null ? null : "Summarize note " + note.getId()
                + " (title: \"" + note.getTitle() + "\"). Use read_note first. "
                + "Return a concise summary for the user.";
    }

    public static String rewritePrompt(Note note) {
        return note == null ? null : "Rewrite note " + note.getId()
                + " (title: \"" + note.getTitle() + "\") to improve clarity and structure. "
                + "Use read_note, then update_note with the improved Markdown. Keep the title "
                + "and tags unless a small title improvement is clearly useful.";
    }

    public static String tagsPrompt(Note note) {
        return note == null ? null : "Read note " + note.getId()
                + " and update its tags with 3-5 relevant tags using update_note. "
                + "Do not change its title or markdown.";
    }

    public static String continuePrompt(Note note) {
        return note == null ? null : "Read note " + note.getId()
                + " and append a short, useful continuation to its Markdown using update_note. "
                + "Keep the existing content unchanged.";
    }

    public static String explainPrompt(Note note) {
        return note == null ? null : "Read note " + note.getId()
                + " and explain its main ideas in plain language for a student.";
    }

    public static String freeFormPrompt(Note note, String text) {
        if (note == null) {
            return text;
        }
        return "You are helping with note " + note.getId() + " (title: \""
                + note.getTitle() + "\"). " + text + " Use the notes tools when needed.";
    }
}
