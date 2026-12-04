package interface_adapter.calendar;

import use_case.calendar.create_event.CreateEventInputBoundary;
import use_case.calendar.create_event.CreateEventInputData;
import use_case.calendar.delete_event.DeleteEventInputBoundary;
import use_case.calendar.delete_event.DeleteEventInputData;
import use_case.calendar.list_events.ListEventsInputBoundary;
import use_case.calendar.list_events.ListEventsInputData;

public class CalendarController {
    private final CreateEventInputBoundary createEvent;
    private final ListEventsInputBoundary listEvents;
    private final DeleteEventInputBoundary deleteEvent;

    public CalendarController(CreateEventInputBoundary createEvent, ListEventsInputBoundary listEvents,
                          DeleteEventInputBoundary deleteEvent) {
        this.createEvent = createEvent;
        this.listEvents = listEvents;
        this.deleteEvent = deleteEvent;
    }

    public void loadEvents() {
        listEvents.execute(new ListEventsInputData());
    }

    /** Compatibility alias for the original calendar controller. */
    public void loadTasks() {
        loadEvents();
    }

    public void createEvent(String title, String time) {
        createEvent.execute(new CreateEventInputData(title, time));
    }

    public void deleteEvent(String eventId) {
        deleteEvent.execute(new DeleteEventInputData(eventId));
    }
}
