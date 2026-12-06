package interface_adapter.todo;

import entity.Task;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Pending tasks first, with the chosen presentation order within each completion group. */
public enum TaskSort {
    NEWEST("Newest first"),
    OLDEST("Oldest first"),
    TITLE("Title A–Z"),
    DUE("Due soonest"),
    PRIORITY("Priority");
    private final String label;
    TaskSort(String label) { this.label = label; }
    public List<Task> apply(List<Task> input) {
        List<Task> tasks = new ArrayList<>(input);
        if (this != OLDEST) {
            Collections.reverse(tasks);
        }
        switch (this) {
            case NEWEST:
                tasks.sort(Comparator.comparing(Task::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
                break;
            case OLDEST:
                tasks.sort(Comparator.comparing(Task::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())));
                break;
            case TITLE:
                tasks.sort(Comparator.comparing(Task::getTitle, String.CASE_INSENSITIVE_ORDER));
                break;
            case DUE:
                tasks.sort(Comparator.comparing(Task::getDueAt, Comparator.nullsLast(Comparator.naturalOrder())));
                break;
            case PRIORITY:
                tasks.sort(Comparator.comparing(task -> task.getDetails().getPriority()));
                break;
            default: break;
        }
        // List.sort is stable, preserving the selected order inside both groups.
        tasks.sort(Comparator.comparing(Task::isCompleted));
        return tasks;
    }
    @Override public String toString() { return label; }
}
