package calendar;

import entity.Event;
import org.junit.jupiter.api.Test;
import use_case.calendar.EventDataAccessInterface;
import use_case.calendar.list_events.ListEventsInputData;
import use_case.calendar.list_events.ListEventsInteractor;
import use_case.calendar.list_events.ListEventsOutputBoundary;
import use_case.calendar.list_events.ListEventsOutputData;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

class ListEventsInteractorTest {
    @Test
    void listsStoredEvents() {
        List<Event> stored = List.of(
                new Event("e1", "Lecture", "2026-11-30 10:00"),
                new Event("e2", "Tutorial", "2026-12-01 11:00"));
        EventDataAccessInterface dao = new EventDataAccessInterface() {
            @Override
            public void save(Event event) {
                throw new UnsupportedOperationException();
            }

            @Override
            public List<Event> findAll() {
                return stored;
            }

            @Override
            public boolean delete(String eventId) {
                return false;
            }
        };

        List<Event> loaded = new java.util.ArrayList<>();
        ListEventsInteractor interactor = new ListEventsInteractor(dao, new ListEventsOutputBoundary() {
            @Override
            public void prepareSuccessView(ListEventsOutputData output) {
                loaded.addAll(output.getEvents());
            }

            @Override
            public void prepareFailView(String errorMessage) {
                fail(errorMessage);
            }
        });

        interactor.execute(new ListEventsInputData());
        assertEquals(2, loaded.size());
        assertEquals("Lecture", loaded.get(0).getTitle());
        assertEquals("Tutorial", loaded.get(1).getTitle());
    }
}
