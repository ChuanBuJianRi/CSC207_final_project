package entity;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/** Immutable task state. Unknown legacy timestamps remain null. */
public final class Task {
    private final String id;
    private final String title;
    private final boolean completed;
    private final Instant createdAt;
    private final Instant dueAt;
    private final Instant completedAt;
    private final Instant startedAt;
    private final TaskDetails details;

    public Task(String id, String title, boolean completed) {
        this(id, title, completed, null, null, null);
    }

    public Task(String id, String title, boolean completed, Instant createdAt, Instant dueAt, Instant completedAt) {
        this(id, title, completed, createdAt, dueAt, completedAt, null, TaskDetails.empty());
    }

    public Task(String id, String title, boolean completed, Instant createdAt, Instant dueAt, Instant completedAt,
                Instant startedAt, TaskDetails details) {
        this.id = id;
        this.title = title;
        this.completed = completed;
        this.createdAt = createdAt;
        this.dueAt = dueAt;
        this.completedAt = completed ? completedAt : null;
        this.startedAt = startedAt;
        this.details = Objects.requireNonNull(details);
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public boolean isCompleted() { return completed; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDueAt() { return dueAt; }
    public Instant getCompletedAt() { return completedAt; }

    public Instant getStartedAt() { return startedAt; }
    public TaskDetails getDetails() { return details; }

    public Task withStartedAt(Instant at) {
        if (completed || startedAt != null) {
            return this;
        }
        return new Task(id, title, completed, createdAt, dueAt, completedAt, at, details);
    }

    public Task withDetails(TaskDetails value, Instant deadline, String editedTitle) {
        return new Task(id, editedTitle == null ? title : editedTitle, completed, createdAt, deadline,
                completedAt, startedAt, value);
    }

    public Task withTitle(String value) {
        return new Task(id, value, completed, createdAt, dueAt, completedAt, startedAt, details);
    }

    public Task withDueAt(Instant value) {
        return new Task(id, title, completed, createdAt, value, completedAt, startedAt, details);
    }

    public Task withCompletion(boolean value, Instant at) {
        if (completed == value) {
            return this;
        }
        return new Task(id, title, value, createdAt, dueAt, value ? at : null, startedAt, details);
    }

    public CompletionTiming completionTiming() {
        if (!completed || dueAt == null || completedAt == null) {
            return CompletionTiming.UNKNOWN;
        }
        if (!completedAt.isAfter(dueAt)) {
            return CompletionTiming.ON_TIME;
        }
        return Duration.between(dueAt, completedAt).compareTo(Duration.ofHours(24)) <= 0
                ? CompletionTiming.WITHIN_ONE_DAY : CompletionTiming.LATE;
    }

    public enum CompletionTiming { UNKNOWN, ON_TIME, WITHIN_ONE_DAY, LATE }
}
