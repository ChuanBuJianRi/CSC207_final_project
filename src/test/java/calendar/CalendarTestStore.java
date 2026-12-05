package calendar;

import entity.Event;
import use_case.calendar.EventDataAccessInterface;
import java.util.ArrayList;
import java.util.List;

final class CalendarTestStore implements EventDataAccessInterface {
    final List<Event> events = new ArrayList<>();
    boolean fail;

    private void check() {
        if (fail) {
            throw new IllegalStateException("Simulated storage failure");
        }
    }

    @Override
    public void save(Event event) {
        check();
        events.add(event);
    }

    @Override
    public List<Event> findAll() {
        check();
        return List.copyOf(events);
    }

    @Override
    public boolean delete(String id) {
        check();
        return events.removeIf(event -> event.getId().equals(id));
    }
}
