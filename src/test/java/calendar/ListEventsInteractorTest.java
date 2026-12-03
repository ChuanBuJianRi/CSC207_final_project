package calendar;

import entity.Event;
import interface_adapter.calendar.CalendarPresenter;
import interface_adapter.calendar.CalendarViewModel;
import org.junit.jupiter.api.Test;
import use_case.calendar.list_events.ListEventsInputData;
import use_case.calendar.list_events.ListEventsInteractor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListEventsInteractorTest {
    @Test
    void sortsSnapshotsAndRetainsThemOnLoadFailure() {
        CalendarTestStore store = new CalendarTestStore();
        store.save(new Event("later", "Later", "2026-12-02T09:00"));
        store.save(new Event("earlier", "Earlier", "2026-12-01T09:00"));
        CalendarViewModel model = new CalendarViewModel();
        AtomicReference<String> error = new AtomicReference<>();
        model.addPropertyChangeListener(event -> {
            if (CalendarViewModel.ERROR.equals(event.getPropertyName())) {
                error.set((String) event.getNewValue());
            }
        });
        ListEventsInteractor interactor = new ListEventsInteractor(store, new CalendarPresenter(model));
        interactor.execute(new ListEventsInputData());
        assertEquals("earlier", model.getEvents().get(0).getId());
        assertThrows(UnsupportedOperationException.class, () -> model.getEvents().clear());
        store.fail = true;
        interactor.execute(new ListEventsInputData());
        assertEquals("To dos not loaded. Please try again.", error.get());
        assertEquals(2, model.getEvents().size());
    }

    @Test
    void presenterPublishesThroughInjectedDispatcher() {
        CalendarTestStore store = new CalendarTestStore();
        store.save(new Event("one", "Study", "2026-12-01T09:00"));
        CalendarViewModel model = new CalendarViewModel();
        List<Runnable> pending = new ArrayList<>();
        ListEventsInteractor interactor = new ListEventsInteractor(store, new CalendarPresenter(model, pending::add));
        interactor.execute(new ListEventsInputData());
        assertTrue(model.getEvents().isEmpty());
        pending.get(0).run();
        assertEquals(1, model.getEvents().size());
    }
}
