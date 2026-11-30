package entity;

import java.time.Duration;
import java.time.Instant;

/** Immutable task state. Unknown legacy timestamps remain null. */
public final class Task {
    private final String id;
    private final String title;
    private final boolean completed;
    private final Instant createdAt;
    private final Instant dueAt;
    private final Instant completedAt;

    public Task(String id, String title, boolean completed) {
        this(id, title, completed, null, null, null);
    }

    public Task(String id, String title, boolean completed, Instant createdAt, Instant dueAt, Instant completedAt) {
        this.id = id;
        this.title = title;
        this.completed = completed;
        this.createdAt = createdAt;
        this.dueAt = dueAt;
        this.completedAt = completed ? completedAt : null;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public boolean isCompleted() { return completed; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDueAt() { return dueAt; }
    public Instant getCompletedAt() { return completedAt; }

    public Task withTitle(String value) {
        return new Task(id, value, completed, createdAt, dueAt, completedAt);
    }

    public Task withDueAt(Instant value) {
        return new Task(id, title, completed, createdAt, value, completedAt);
    }

    public Task withCompletion(boolean value, Instant at) {
        if (completed == value) return this;
        return new Task(id, title, value, createdAt, dueAt, value ? (completed ? completedAt : at) : null);
    }

    public CompletionTiming completionTiming() {
        if (!completed || dueAt == null || completedAt == null) return CompletionTiming.UNKNOWN;
        if (!completedAt.isAfter(dueAt)) return CompletionTiming.ON_TIME;
        return Duration.between(dueAt, completedAt).compareTo(Duration.ofHours(24)) <= 0
                ? CompletionTiming.WITHIN_ONE_DAY : CompletionTiming.LATE;
    }

    public enum CompletionTiming { UNKNOWN, ON_TIME, WITHIN_ONE_DAY, LATE }
}
