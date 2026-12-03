package calendar;

import entity.Event;
import interface_adapter.calendar.CalendarPresenter;
import interface_adapter.calendar.CalendarViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.calendar.delete_event.DeleteEventInputData;
import use_case.calendar.delete_event.DeleteEventInteractor;
import use_case.calendar.list_events.ListEventsOutputData;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class DeleteEventInteractorTest {
    private final CalendarTestStore store = new CalendarTestStore();
    private final CalendarViewModel model = new CalendarViewModel();
    private final CalendarPresenter presenter = new CalendarPresenter(model);
    private final DeleteEventInteractor interactor = new DeleteEventInteractor(store, presenter);
    private final AtomicReference<String> error = new AtomicReference<>();

    DeleteEventInteractorTest() {
        store.save(new Event("first", "Same name", "2026-12-01T09:00"));
        store.save(new Event("second", "Same name", "2026-12-01T09:00"));
        presenter.prepareSuccessView(new ListEventsOutputData(store.findAll()));
        model.addPropertyChangeListener(event -> {
            if (CalendarViewModel.ERROR.equals(event.getPropertyName())) {
                error.set((String) event.getNewValue());
            }
        });
    }

    @Test
    void deletesOnlyTheSelectedId() {
        interactor.execute(new DeleteEventInputData(" first "));
        assertNull(error.get());
        assertEquals(1, model.getEvents().size());
        assertEquals("second", store.events.get(0).getId());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "missing"})
    void invalidOrMissingIdsPreserveOtherEvents(String id) {
        interactor.execute(new DeleteEventInputData(id));
        assertNotNull(error.get());
        assertEquals(2, store.events.size());
        assertEquals(2, model.getEvents().size());
    }

    @Test
    void storageFailureDoesNotRemoveDisplayedEvent() {
        store.fail = true;
        interactor.execute(new DeleteEventInputData("first"));
        assertEquals("Deletion failed. Please try again.", error.get());
        assertEquals(2, model.getEvents().size());
    }

    @Test
    void nullInputIsReported() {
        interactor.execute(null);
        assertEquals("Please pick a to do.", error.get());
    }
}
