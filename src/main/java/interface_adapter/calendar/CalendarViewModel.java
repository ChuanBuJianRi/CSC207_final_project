package interface_adapter.calendar;

import entity.Event;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

public final class CalendarViewModel {
    public static final String EVENTS_LOADED = "eventsLoaded";
    public static final String EVENT_CREATED = "eventCreated";
    public static final String EVENT_DELETED = "eventDeleted";
    public static final String ERROR = "error";

    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private final List<Event> events = new ArrayList<>();

    public List<Event> getEvents() {
        return List.copyOf(events);
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }

    void eventCreated(Event event) {
        events.add(event);
        sortEvents();
        changes.firePropertyChange(EVENT_CREATED, null, event);
    }

    void replaceEvents(List<Event> loadedEvents) {
        events.clear();
        events.addAll(loadedEvents);
        sortEvents();
        changes.firePropertyChange(EVENTS_LOADED, null, loadedEvents);
    }

    void eventDeleted(String eventId) {
        events.removeIf(event -> event.getId().equals(eventId));
        changes.firePropertyChange(EVENT_DELETED, null, eventId);
    }

    void showError(String message) {
        changes.firePropertyChange(ERROR, null, message);
    }

    private void sortEvents() {
        events.sort(
                Comparator.comparing(
                                Event::getDateTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Event::getId));
    }
}
