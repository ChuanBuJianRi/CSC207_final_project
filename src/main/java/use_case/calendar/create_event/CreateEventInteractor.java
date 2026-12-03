package use_case.calendar.create_event;

import entity.Event;
import use_case.calendar.EventDataAccessInterface;

import java.util.UUID;

public final class CreateEventInteractor implements CreateEventInputBoundary {
    private final EventDataAccessInterface eventDataAccess;
    private final CreateEventOutputBoundary presenter;

    public CreateEventInteractor(EventDataAccessInterface eventDataAccess, CreateEventOutputBoundary presenter) {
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
