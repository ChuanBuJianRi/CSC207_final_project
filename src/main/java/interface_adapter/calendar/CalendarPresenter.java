package interface_adapter.calendar;

import use_case.calendar.create_event.CreateEventOutputBoundary;
import use_case.calendar.create_event.CreateEventOutputData;
import use_case.calendar.delete_event.DeleteEventOutputBoundary;
import use_case.calendar.delete_event.DeleteEventOutputData;
import use_case.calendar.list_events.ListEventsOutputBoundary;
import use_case.calendar.list_events.ListEventsOutputData;
import java.util.function.Consumer;

public final class CalendarPresenter implements CreateEventOutputBoundary, ListEventsOutputBoundary,
        DeleteEventOutputBoundary {
    private final CalendarViewModel viewModel;
    private final Consumer<Runnable> dispatch;

    public CalendarPresenter(CalendarViewModel viewModel) {
        this(viewModel, Runnable::run);
    }

    public CalendarPresenter(CalendarViewModel viewModel, Consumer<Runnable> dispatch) {
        this.viewModel = viewModel;
        this.dispatch = dispatch;
    }

    @Override
    public void prepareSuccessView(CreateEventOutputData output) {
        dispatch.accept(() -> viewModel.eventCreated(output.getEvent()));
    }

    @Override
    public void prepareSuccessView(ListEventsOutputData output) {
        dispatch.accept(() -> viewModel.replaceEvents(output.getEvents()));
    }

    @Override
    public void prepareSuccessView(DeleteEventOutputData output) {
        dispatch.accept(() -> viewModel.eventDeleted(output.getEventId()));
    }

    @Override
    public void prepareFailView(String errorMessage) {
        dispatch.accept(() -> viewModel.showError(errorMessage));
    }
}
