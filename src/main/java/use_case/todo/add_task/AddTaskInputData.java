package use_case.todo.add_task;

public final class AddTaskInputData {
    private final String title;
    private final java.time.Instant dueAt;

    public AddTaskInputData(String title) {
        this(title, null);
    }

    public AddTaskInputData(String title, java.time.Instant dueAt) {
        this.title = title;
        this.dueAt = dueAt;
    }

    public java.time.Instant getDueAt() { return dueAt; }

    public String getTitle() {
        return title;
    }
}
