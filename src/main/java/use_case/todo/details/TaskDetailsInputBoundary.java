package use_case.todo.details;

import java.time.Instant;

public interface TaskDetailsInputBoundary {
    void setDueAt(String id, Instant dueAt);
    void setCompleted(String id, boolean completed);
}
