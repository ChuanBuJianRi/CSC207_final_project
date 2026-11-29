package view;

import entity.Task;
import entity.TaskDate;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;

/**
 * Date-based views and the relative time shown next to tasks.
 */
final class TodoSchedule {
    enum View {
        ALL("All tasks"),
        TODAY("Today"),
        UPCOMING("Upcoming"),
        OVERDUE("Overdue"),
        COMPLETED("Completed");

        private final String label;

        View(String label) {
            this.label = label;
        }

        boolean matches(Task task, ZonedDateTime now) {
            if (this == ALL) {
                return true;
            }
            if (task.isCompleted()) {
                return this == COMPLETED;
            }

            TaskDate start = task.getDetails().getPlannedStart();
            TaskDate target = target(task);
            LocalDate today = now.toLocalDate();
            boolean overdue = target != null && !now.isBefore(target.asEnd().atZone(now.getZone()));
            switch (this) {
                case TODAY:
                    return overdue || isOn(start, today) || isOn(target, today);
                case UPCOMING:
                    return !overdue && (isAfter(start, today) || isAfter(target, today));
                case OVERDUE:
                    return overdue;
                default:
                    return false;
            }
        }

        @Override
        public String toString() {
            return label;
        }
    }

    enum Order {
        ADDED("Creation order", (first, second) -> 0),
        DUE("Nearest due date", Comparator.comparing(TodoSchedule::targetEnd,
                Comparator.nullsLast(Comparator.naturalOrder()))),
        PRIORITY("Priority", Comparator.comparing(task -> task.getDetails().getPriority())),
        TITLE("Title", Comparator.comparing(Task::getTitle, String.CASE_INSENSITIVE_ORDER));

        private final String label;
        private final Comparator<Task> comparator;

        Order(String label, Comparator<Task> comparator) {
            this.label = label;
            this.comparator = comparator;
        }

        Comparator<Task> comparator() {
            return comparator;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private TodoSchedule() {
    }

    static String timeLabel(Task task, ZonedDateTime now) {
        if (task.isCompleted()) {
            return "";
        }
        TaskDate target = target(task);
        if (target != null) {
            boolean deadline = task.getDetails().getDeadline() != null;
            boolean overdue = !now.isBefore(target.asEnd().atZone(now.getZone()));
            String prefix = deadline ? (overdue ? "Overdue " : "Due in ") : (overdue ? "Behind plan " : "Planned in ");
            if (!target.hasTime()) {
                long days = ChronoUnit.DAYS.between(now.toLocalDate(), target.getDate());
                if (days == 0) {
                    return deadline ? "Due today" : "Planned finish today";
                }
                return prefix + Math.abs(days) + "d";
            }
            Duration remaining = Duration.between(now, target.asEnd().atZone(now.getZone())).abs();
            return prefix + durationLabel(remaining);
        }
        TaskDate start = task.getDetails().getPlannedStart();
        return start != null && now.isBefore(start.asStart().atZone(now.getZone())) ? "Starts " + start.toString().replace('T', ' ') : "";
    }

    static String durationLabel(Duration duration) {
        long minutes = duration.toMinutes();
        if (minutes == 0) {
            return "<1m";
        }
        long days = minutes / 1440;
        long hours = (minutes % 1440) / 60;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        return hours > 0 ? hours + "h " + minutes % 60 + "m" : minutes + "m";
    }

    private static TaskDate target(Task task) {
        TaskDate deadline = task.getDetails().getDeadline();
        return deadline == null ? task.getDetails().getPlannedEnd() : deadline;
    }

    private static LocalDateTime targetEnd(Task task) {
        TaskDate target = target(task);
        return target == null ? null : target.asEnd();
    }

    private static boolean isOn(TaskDate date, LocalDate day) {
        return date != null && date.getDate().equals(day);
    }

    private static boolean isAfter(TaskDate date, LocalDate day) {
        return date != null && date.getDate().isAfter(day);
    }
}
