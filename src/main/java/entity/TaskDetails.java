package entity;

import java.util.Locale;
import java.util.Objects;

/**
 * Optional planning and organization fields for a task.
 */
public final class TaskDetails {
    public enum Priority {
        HIGH("High"),
        NORMAL("Normal"),
        LOW("Low");

        private final String label;

        Priority(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final TaskDate plannedStart;
    private final TaskDate plannedEnd;
    private final TaskDate deadline;
    private final Integer estimateMinutes;
    private final Priority priority;
    private final String tags;
    private final String notes;

    public TaskDetails(TaskDate plannedStart, TaskDate plannedEnd, TaskDate deadline, Integer estimateMinutes,
                       Priority priority, String tags, String notes) {
        this.plannedStart = plannedStart;
        this.plannedEnd = plannedEnd;
        this.deadline = deadline;
        this.estimateMinutes = estimateMinutes;
        this.priority = Objects.requireNonNull(priority);
        this.tags = Objects.requireNonNull(tags);
        this.notes = Objects.requireNonNull(notes);
    }

    public static TaskDetails empty() {
        return new TaskDetails(null, null, null, null, Priority.NORMAL, "", "");
    }

    public TaskDetails withEstimatedEnd() {
        if (plannedEnd != null || plannedStart == null || !plannedStart.hasTime() || estimateMinutes == null) {
            return this;
        }
        return new TaskDetails(plannedStart, plannedStart.plusMinutes(estimateMinutes), deadline,
                estimateMinutes, priority, tags, notes);
    }

    public TaskDate getPlannedStart() {
        return plannedStart;
    }

    public TaskDate getPlannedEnd() {
        return plannedEnd;
    }

    public TaskDate getDeadline() {
        return deadline;
    }

    public Integer getEstimateMinutes() {
        return estimateMinutes;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getTags() {
        return tags;
    }

    public String getNotes() {
        return notes;
    }

    public boolean hasTag(String tag) {
        for (String value : tags.split(",")) {
            if (value.strip().toLowerCase(Locale.ROOT).equals(tag.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
