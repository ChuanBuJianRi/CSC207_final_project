package calendar;

import entity.Event;
import org.junit.jupiter.api.Test;
import use_case.calendar.EventDataAccessInterface;
import use_case.calendar.create_event.CreateEventInputData;
import use_case.calendar.create_event.CreateEventInteractor;
import use_case.calendar.create_event.CreateEventOutputBoundary;
import use_case.calendar.create_event.CreateEventOutputData;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

class CreateEventInteractorTest {
    @Test
    void createsAndPersistsValidEvent() {
        List<Event> store = new ArrayList<>();
        EventDataAccessInterface dao = new EventDataAccessInterface() {
            @Override
            public void save(Event event) {
                store.add(event);
            }

            @Override
            public List<Event> findAll() {
                return List.copyOf(store);
            }

            @Override
            public boolean delete(String eventId) {
                return store.removeIf(event -> event.getId().equals(eventId));
            }
        };

        List<Event> created = new ArrayList<>();
        CreateEventInteractor interactor = new CreateEventInteractor(dao, new CreateEventOutputBoundary() {
            @Override
            public void prepareSuccessView(CreateEventOutputData output) {
                created.add(output.getEvent());
            }

            @Override
            public void prepareFailView(String errorMessage) {
                fail(errorMessage);
            }
        });

        interactor.execute(new CreateEventInputData("  CSC207 Demo  ", "2026-12-01 15:00"));
        assertEquals(1, store.size());
        assertEquals(1, created.size());
        assertEquals("CSC207 Demo", created.get(0).getTitle());
        assertEquals("2026-12-01 15:00", created.get(0).getTime());
    }

    @Test
    void rejectsBlankTitle() {
        EventDataAccessInterface dao = new EventDataAccessInterface() {
            @Override
            public void save(Event event) {
                fail("Should not save blank event");
            }

            @Override
            public List<Event> findAll() {
                return List.of();
            }

            @Override
            public boolean delete(String eventId) {
                return false;
            }
        };

        String[] error = new String[1];
        CreateEventInteractor interactor = new CreateEventInteractor(dao, new CreateEventOutputBoundary() {
            @Override
            public void prepareSuccessView(CreateEventOutputData output) {
                fail("Expected validation failure");
            }

            @Override
            public void prepareFailView(String errorMessage) {
                error[0] = errorMessage;
            }
        });

        interactor.execute(new CreateEventInputData("   ", "2026-12-01 15:00"));
        assertEquals("Enter the title of your new event:", error[0]);
        assertNull(dao.findAll().isEmpty() ? null : "non-empty");
    }
}
