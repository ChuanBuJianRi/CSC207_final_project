package interface_adapter.agent;

import entity.TaskDate;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import use_case.agent.AgentToolCall;

/** Translates editable creation fields to/from tool JSON independently of Swing. */
public final class CreationDraft {
    private final AgentToolCall proposed;
    private final JSONObject arguments;
    private final boolean note;

    public CreationDraft(AgentToolCall proposed) {
        this.proposed = proposed;
        note = "create_note".equals(proposed.getName());
        if (!note && !"add_task".equals(proposed.getName())) {
            throw new IllegalArgumentException("This tool does not support a creation draft.");
        }
        arguments = new JSONObject(proposed.getArgumentsJson());
    }

    public boolean isNote() { return note; }

    public String title() { return text("title"); }

    public String markdown() { return text("markdown"); }

    public String dueText() { return arguments.isNull("dueAt") ? "" : text("dueAt").replace('T', ' '); }

    public String timingNote() { return arguments.isNull("timingNote") ? "" : text("timingNote"); }

    public String tagsText() {
        JSONArray tags = arguments.optJSONArray("tags");
        if (arguments.has("tags") && tags == null) {
            throw new IllegalArgumentException("Tags must be an array.");
        }
        List<String> values = new ArrayList<>();
        if (tags != null) {
            for (int index = 0; index < tags.length(); index++) {
                values.add(tags.getString(index));
            }
        }
        return String.join(", ", values);
    }

    public AgentToolCall approve(String title, String markdown, String tagsText, LocalDateTime due) {
        String normalized = title == null ? "" : title.strip();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Enter a title before creating.");
        }
        JSONObject edited = new JSONObject().put("title", normalized);
        if (note) {
            Set<String> tags = new LinkedHashSet<>();
            for (String tag : tagsText.split(",")) {
                if (!tag.isBlank()) {
                    tags.add(tag.strip());
                }
            }
            edited.put("markdown", markdown).put("tags", new JSONArray(tags));
        } else if (due != null) {
            edited.put("dueAt", due.toString());
        }
        return new AgentToolCall(proposed.getId(), proposed.getName(), edited.toString());
    }

    public static LocalDateTime parseDue(String value) {
        ZoneId zone = ZoneId.systemDefault();
        Instant due = TaskDate.parseDeadline(value, zone);
        return due == null ? null : LocalDateTime.ofInstant(due, zone);
    }

    private String text(String name) {
        if (!arguments.has(name)) {
            return "";
        }
        Object value = arguments.get(name);
        if (!(value instanceof String)) {
            throw new IllegalArgumentException(name + " must be text.");
        }
        return (String) value;
    }
}
