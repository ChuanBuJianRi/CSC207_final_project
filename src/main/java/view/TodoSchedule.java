package view;

import entity.Task;
import entity.TaskDate;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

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
            ZonedDateTime target = target(task, now);
            LocalDate today = now.toLocalDate();
            LocalDate targetDate = targetDate(task, target);
            boolean overdue = target != null && now.isAfter(target);
            switch (this) {
                case TODAY:
                    return overdue || isOn(start, today) || today.equals(targetDate);
                case UPCOMING:
                    return !overdue && (isAfter(start, today) || (targetDate != null && targetDate.isAfter(today)));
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

    private TodoSchedule() {
    }

    static String timeLabel(Task task, ZonedDateTime now) {
        if (task.isCompleted()) {
            return "";
        }
        ZonedDateTime target = target(task, now);
        if (target != null) {
            boolean overdue = now.isAfter(target);
            if (task.getDueAt() != null) {
                return (overdue ? "Overdue " : "Due in ") + durationLabel(Duration.between(now, target).abs());
            }
            TaskDate finish = task.getDetails().getPlannedEnd();
            String prefix = overdue ? "Behind plan " : "Planned in ";
            if (!finish.hasTime()) {
                long days = ChronoUnit.DAYS.between(now.toLocalDate(), finish.getDate());
                return days == 0 ? "Planned finish today" : prefix + Math.abs(days) + "d";
            }
            return prefix + durationLabel(Duration.between(now, target).abs());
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

    private static ZonedDateTime target(Task task, ZonedDateTime now) {
        if (task.getDueAt() != null) {
            return task.getDueAt().atZone(now.getZone());
        }
        TaskDate finish = task.getDetails().getPlannedEnd();
        return finish == null ? null : finish.asEnd().atZone(now.getZone());
    }

    private static LocalDate targetDate(Task task, ZonedDateTime target) {
        if (task.getDueAt() != null) {
            return target.toLocalDate();
        }
        TaskDate finish = task.getDetails().getPlannedEnd();
        return finish == null ? null : finish.getDate();
    }

    private static boolean isOn(TaskDate date, LocalDate day) {
        return date != null && date.getDate().equals(day);
    }

    private static boolean isAfter(TaskDate date, LocalDate day) {
        return date != null && date.getDate().isAfter(day);
    }
}
