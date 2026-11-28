package interface_adapter.calendar;

import use_case.calendar.create_event.CreateEventOutputBoundary;
import use_case.calendar.create_event.CreateEventOutputData;
import use_case.calendar.delete_event.DeleteEventOutputBoundary;
import use_case.calendar.delete_event.DeleteEventOutputData;
import use_case.calendar.list_events.ListEventsOutputBoundary;
import use_case.calendar.list_events.ListEventsOutputData;

public final class CalendarPresenter implements CreateEventOutputBoundary, ListEventsOutputBoundary,
        DeleteEventOutputBoundary {
    private final CalendarViewModel viewModel;

    public CalendarPresenter(CalendarViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(CreateEventOutputData output) {
        viewModel.eventCreated(output.getEvent());
    }

    @Override
    public void prepareSuccessView(ListEventsOutputData output) {
        viewModel.replaceEvents(output.getEvents());
    }

    @Override
    public void prepareSuccessView(DeleteEventOutputData output) {
        viewModel.eventDeleted(output.getEventId());
    }

    @Override
    public void prepareFailView(String errorMessage) {
        viewModel.showError(errorMessage);
    }
}
