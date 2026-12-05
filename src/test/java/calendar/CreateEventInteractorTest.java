package calendar;

import interface_adapter.calendar.CalendarPresenter;
import interface_adapter.calendar.CalendarViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.calendar.create_event.CreateEventInputData;
import use_case.calendar.create_event.CreateEventInteractor;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateEventInteractorTest {
    private final CalendarTestStore store = new CalendarTestStore();
    private final CalendarViewModel model = new CalendarViewModel();
    private final AtomicReference<String> error = new AtomicReference<>();
    private final CreateEventInteractor interactor = new CreateEventInteractor(store, new CalendarPresenter(model));

    CreateEventInteractorTest() {
        model.addPropertyChangeListener(event -> {
            if (CalendarViewModel.ERROR.equals(event.getPropertyName())) {
                error.set((String) event.getNewValue());
            }
        });
    }

    @Test
    void trimsTitleRoundsToWholeHourAndGivesSameNamedTodosDifferentIds() {
        interactor.execute(new CreateEventInputData("  Study  ", "2028-02-29T09:05"));
        interactor.execute(new CreateEventInputData("Study", "2026-12-01T18:00"));
        assertNull(error.get());
        assertEquals(2, store.events.size());
        assertEquals("Study", store.events.get(0).getTitle());
        assertEquals("2028-02-29T09:00", store.events.get(0).getTime());
        assertNotEquals(store.events.get(0).getId(), store.events.get(1).getId());
        assertEquals("2026-12-01T18:00", model.getEvents().get(0).getTime());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void rejectsMissingTitles(String title) {
        interactor.execute(new CreateEventInputData(title, "2026-12-01T09:00"));
        assertNotNull(error.get());
        assertTrue(store.events.isEmpty());
        assertTrue(model.getEvents().isEmpty());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"2026-02-29T09:00", "2026-04-31T09:00", "2026-12-01T24:00",
            "2026-12-01T12:60", "2026-12-01", "2026-12-01T09:00Z", "0000-12-01T09:00",
            "2026-1-1T9:00", "2026-12-01T09:00:01"})
    void rejectsInvalidDatesAndUnsupportedTimeFormats(String time) {
        interactor.execute(new CreateEventInputData("Study", time));
        assertNotNull(error.get());
        assertTrue(store.events.isEmpty());
    }

    @Test
    void reportsStorageFailureWithoutPublishingCreatedEvent() {
        store.fail = true;
        interactor.execute(new CreateEventInputData("Study", "2026-12-01T09:00"));
        assertEquals("To do not saved. Please try again.", error.get());
        assertTrue(model.getEvents().isEmpty());
    }

    @Test
    void rejectsNullInputWithoutCrashing() {
        interactor.execute(null);
        assertNotNull(error.get());
        assertTrue(store.events.isEmpty());
    }
}
