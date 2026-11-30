package calendar;

import entity.Event;
import org.junit.jupiter.api.Test;
import use_case.calendar.EventDataAccessInterface;
import use_case.calendar.delete_event.DeleteEventInputData;
import use_case.calendar.delete_event.DeleteEventInteractor;
import use_case.calendar.delete_event.DeleteEventOutputBoundary;
import use_case.calendar.delete_event.DeleteEventOutputData;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class DeleteEventInteractorTest {
    @Test
    void deletesExistingEventAndReportsFailureWhenMissing() {
        List<Event> store = new ArrayList<>();
        store.add(new Event("e1", "Lab", "2026-12-01 10:00"));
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

        List<String> deletedIds = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        DeleteEventInteractor interactor = new DeleteEventInteractor(dao, new DeleteEventOutputBoundary() {
            @Override
            public void prepareSuccessView(DeleteEventOutputData output) {
                deletedIds.add(output.getEventId());
            }

            @Override
            public void prepareFailView(String errorMessage) {
                errors.add(errorMessage);
            }
        });

        interactor.execute(new DeleteEventInputData("e1"));
        assertEquals(List.of("e1"), deletedIds);
        assertTrue(store.isEmpty());

        interactor.execute(new DeleteEventInputData("e1"));
        assertEquals(List.of("Event not found."), errors);
    }
}
