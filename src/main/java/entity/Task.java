package entity;

import java.time.Instant;
import java.util.Objects;

/**
 * One item in the todo list.
 */
public final class Task {
    private final String id;
    private final String title;
    private final boolean completed;
    private final TaskDetails details;
    private final Instant startedAt;
    private final Instant completedAt;

    public Task(String id, String title, boolean completed) {
        this(id, title, completed, TaskDetails.empty(), null, null);
    }

    public Task(String id, String title, boolean completed, TaskDetails details,
                Instant startedAt, Instant completedAt) {
        this.id = id;
        this.title = title;
        this.completed = completed;
        this.details = Objects.requireNonNull(details);
        this.startedAt = startedAt;
        this.completedAt = completedAt;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public boolean isCompleted() {
        return completed;
    }

    public TaskDetails getDetails() {
        return details;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
