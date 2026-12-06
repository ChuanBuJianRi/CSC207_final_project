package use_case.calendar.create_event;

import java.util.UUID;

import entity.Event;
import use_case.calendar.EventDataAccessInterface;

/**
 * Use-case interactor to create a new calendar/to-do event.
 * Validates the input by constructing an {@link Event}, persists it via
 * {@link EventDataAccessInterface}, and reports the outcome to {@link CreateEventOutputBoundary}.
 */
public final class CreateEventInteractor implements CreateEventInputBoundary {
    private final EventDataAccessInterface eventDataAccess;
    private final CreateEventOutputBoundary presenter;

    /**
     * Constructs a {@code CreateEventInteractor} with its required gateway and output boundary.
     *
     * @param eventDataAccess persistence gateway used to save created events
     * @param presenter       output boundary notified on validation, save failure, or success
     */
    public CreateEventInteractor(EventDataAccessInterface eventDataAccess,
                                 CreateEventOutputBoundary presenter) {
        this.eventDataAccess = eventDataAccess;
        this.presenter = presenter;
    }

    @Override
    public void execute(CreateEventInputData input) {
        if (input == null) {
            presenter.prepareFailView("Enter a to do title, date and hour.");
            return;
        }
        Event event;
        try {
            // Event construction enforces domain validation (e.g., non-blank title / valid time).
            event = new Event(UUID.randomUUID().toString(), input.getTitle(), input.getTime());
        } catch (IllegalArgumentException exception) {
            presenter.prepareFailView(exception.getMessage());
            return;
        }
        try {
            eventDataAccess.save(event);
        } catch (IllegalStateException exception) {
            presenter.prepareFailView("To do not saved. Please try again.");
            return;
        }
        presenter.prepareSuccessView(new CreateEventOutputData(event));
    }
}
