package app;

import data_access.AppSettings;
import data_access.OpenaiClient;
import data_access.SqliteDatabase;
import data_access.SqliteNoteDAO;
import data_access.SqliteTaskDAO;
import data_access.SqliteVectorDataAccess;
import data_access.XweatherWeatherClient;

import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentPresenter;
import interface_adapter.agent.AgentToolDispatcher;
import interface_adapter.agent.AgentViewModel;
import interface_adapter.calendar.CalendarController;
import interface_adapter.calendar.CalendarPresenter;
import interface_adapter.calendar.CalendarViewModel;
import interface_adapter.notes.CreateNoteTool;
import interface_adapter.notes.DeleteNoteTool;
import interface_adapter.notes.ListNotesTool;
import interface_adapter.notes.NotesController;
import interface_adapter.notes.NotesPresenter;
import interface_adapter.notes.NotesToolCaptures;
import interface_adapter.notes.NotesViewModel;
import interface_adapter.notes.ReadNoteTool;
import interface_adapter.notes.UpdateNoteTool;
import interface_adapter.settings.SettingsController;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import interface_adapter.weather.WeatherController;
import interface_adapter.weather.WeatherPresenter;
import interface_adapter.weather.WeatherViewModel;

import use_case.agent.AgentDataAccessInterface;
import use_case.agent.AgentInteractor;
import use_case.agent.AgentToolExecutor;
import use_case.agent.settings.AgentSettingsInteractor;
import use_case.calendar.create_event.CreateEventInteractor;
import use_case.calendar.delete_event.DeleteEventInteractor;
import use_case.calendar.list_events.ListEventsInteractor;
import use_case.notes.create_note.CreateNoteInteractor;
import use_case.notes.delete_note.DeleteNoteInteractor;
import use_case.notes.get_note.GetNoteInteractor;
import use_case.notes.list_notes.ListNotesInteractor;
import use_case.notes.update_note.UpdateNoteInteractor;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.weather.GetWeatherInputBoundary;
import use_case.weather.GetWeatherInteractor;

import view.AgentPanel;
import view.CalendarPanel;
import view.MainFrame;
import view.NotesPanel;
import view.TodoPanel;
import view.WeatherPanel;

import java.util.ArrayList;
import java.util.List;

import javax.swing.SwingUtilities;

public class AppBuilder {
    public MainFrame build() {
        SqliteDatabase database = SqliteDatabase.fromEnvironment();
        database.initializeSchema();
        SqliteNoteDAO noteDataAccess = new SqliteNoteDAO(database);
        SqliteVectorDataAccess memoryDataAccess = SqliteVectorDataAccess.fromDatabase(database);
        Runtime.getRuntime()
                .addShutdownHook(new Thread(memoryDataAccess::close, "close-local-search"));
        OpenaiClient openaiClient = OpenaiClient.fromEnvironment();
        AppSettings appSettings = AppSettings.load();
        if (!appSettings.getApiKey().isBlank()) {
            openaiClient.setApiKey(appSettings.getApiKey());
        }
        if (!appSettings.getBaseUrl().isBlank()) {
            openaiClient.setBaseUrl(appSettings.getBaseUrl());
        }
        SettingsController settingsController =
                new SettingsController(new AgentSettingsInteractor(openaiClient, appSettings));
        String defaultModel = settingsController.getDefaultModel();

        SqliteTaskDAO taskDataAccess = new SqliteTaskDAO(database);
        interface_adapter.preferences.PreferencesController preferences =
                new interface_adapter.preferences.PreferencesController(
                        new use_case.preferences.PreferenceInteractor(
                                new data_access.SqlitePreferenceDAO(database)));
        interface_adapter.profile.ProfileController profile = new interface_adapter.profile.ProfileController(
                new use_case.profile.ProfileInteractor(new data_access.SqliteProfileDAO(database)));
        TodoViewModel todoViewModel = new TodoViewModel();
        TodoController todoController = buildTodoController(taskDataAccess, todoViewModel);
        TodoPanel todoPanel = new TodoPanel(todoController, todoViewModel);
        todoPanel.setPreferences(preferences);
        List<AgentToolExecutor> todoTools = TodoAgentToolFactory.create(taskDataAccess,
                () -> SwingUtilities.invokeLater(todoController::loadTasks), todoPanel::confirmDeletion);

        NotesModule notes =
                buildNotesModule(
                        noteDataAccess,
                        memoryDataAccess,
                        openaiClient,
                        defaultModel,
                        todoTools,
                        new interface_adapter.notes.FolderController(
                                new use_case.notes.folders.FolderInteractor(
                                        new data_access.SqliteFolderDAO(database))));
        AgentPanel agentPanel = buildAgentPanel(
                memoryDataAccess, openaiClient, notes.dispatcher, defaultModel);
        notes.panel.setPreferences(preferences);
        return new MainFrame(buildWeatherPanel(), agentPanel, todoPanel, notes.panel, settingsController,
                profile, preferences, buildCalendarPanel(taskDataAccess, todoController, todoViewModel));
    }

    private CalendarPanel buildCalendarPanel(SqliteTaskDAO tasks, TodoController todoController, TodoViewModel todos) {
        use_case.calendar.TaskCalendarDataAccess store = new use_case.calendar.TaskCalendarDataAccess(
                tasks, java.time.Clock.systemUTC(), java.time.ZoneId.systemDefault());
        CalendarViewModel model = new CalendarViewModel();
        CalendarPresenter presenter = new CalendarPresenter(model, SwingUtilities::invokeLater);
        CalendarController controller = new CalendarController(new CreateEventInteractor(store, presenter),
                new ListEventsInteractor(store, presenter), new DeleteEventInteractor(store, presenter));
        CalendarPanel panel = new CalendarPanel(controller, model);
        panel.setCompletionAction(todoController::setCompleted);
        model.addPropertyChangeListener(event -> {
            if (CalendarViewModel.EVENT_CREATED.equals(event.getPropertyName())
                    || CalendarViewModel.EVENT_DELETED.equals(event.getPropertyName())) {
                SwingUtilities.invokeLater(todoController::loadTasks);
            }
        });
        todos.addPropertyChangeListener(
                event ->
                        SwingUtilities.invokeLater(
                                () -> {
                                    if (TodoViewModel.ERROR.equals(event.getPropertyName())) {
                                        presenter.prepareFailView(
                                                String.valueOf(event.getNewValue()));
                                    } else {
                                        panel.refresh();
                                    }
                                }));
        panel.refresh();
        return panel;
    }

    private WeatherPanel buildWeatherPanel() {
        WeatherViewModel viewModel = new WeatherViewModel();
        WeatherPresenter presenter = new WeatherPresenter(viewModel, SwingUtilities::invokeLater);
        GetWeatherInputBoundary interactor = new GetWeatherInteractor(
                XweatherWeatherClient.fromEnvironment(),
                presenter);

        WeatherController controller = new WeatherController(interactor);
        return new WeatherPanel(controller, viewModel);
    }

    private NotesModule buildNotesModule(
            SqliteNoteDAO noteDataAccess,
            AgentDataAccessInterface memoryDataAccess,
            OpenaiClient openaiClient,
            String defaultModel,
            List<AgentToolExecutor> todoTools,
            interface_adapter.notes.FolderController folders) {
        NotesViewModel viewModel = new NotesViewModel();
        NotesPresenter presenter = new NotesPresenter(viewModel);

        NotesController controller = new NotesController(
                new CreateNoteInteractor(noteDataAccess, presenter),
                new ListNotesInteractor(noteDataAccess, presenter),
                new UpdateNoteInteractor(noteDataAccess, presenter),
                new DeleteNoteInteractor(noteDataAccess, presenter));

        NotesToolCaptures.Create createCapture = new NotesToolCaptures.Create(presenter);
        NotesToolCaptures.List listCapture = new NotesToolCaptures.List(null);
        NotesToolCaptures.Get getCapture = new NotesToolCaptures.Get();
        NotesToolCaptures.Update updateCapture = new NotesToolCaptures.Update(presenter);
        NotesToolCaptures.Delete deleteCapture = new NotesToolCaptures.Delete(presenter);

        List<AgentToolExecutor> tools = new ArrayList<>(List.of(
                new ListNotesTool(new ListNotesInteractor(noteDataAccess, listCapture), listCapture),
                new ReadNoteTool(new GetNoteInteractor(noteDataAccess, getCapture), getCapture),
                new CreateNoteTool(new CreateNoteInteractor(noteDataAccess, createCapture), createCapture),
                new UpdateNoteTool(new UpdateNoteInteractor(noteDataAccess, updateCapture), updateCapture),
                new DeleteNoteTool(new DeleteNoteInteractor(noteDataAccess, deleteCapture), deleteCapture)));
        tools.addAll(todoTools);
        AgentToolDispatcher dispatcher = new AgentToolDispatcher(tools);

        AgentViewModel notesAgentViewModel = new AgentViewModel();
        AgentPresenter notesAgentPresenter = new AgentPresenter(notesAgentViewModel);
        AgentInteractor notesAgentInteractor = new AgentInteractor(
                openaiClient, notesAgentPresenter, memoryDataAccess, dispatcher);

        NotesPanel panel = new NotesPanel(controller, viewModel,
                new AgentController(notesAgentInteractor), notesAgentViewModel,
                defaultModel, null, folders);
        panel.refresh();
        return new NotesModule(panel, dispatcher);
    }

    private AgentPanel buildAgentPanel(AgentDataAccessInterface memoryDataAccess,
                                       OpenaiClient openaiClient,
                                       AgentToolDispatcher dispatcher,
                                       String defaultModel) {
        AgentViewModel viewModel = new AgentViewModel();
        AgentPresenter presenter = new AgentPresenter(viewModel);
        AgentInteractor interactor = new AgentInteractor(
                openaiClient, presenter, memoryDataAccess, dispatcher);
        return new AgentPanel(new AgentController(interactor), viewModel, defaultModel);
    }

    private TodoController buildTodoController(SqliteTaskDAO taskDataAccess, TodoViewModel viewModel) {
        TodoPresenter presenter = new TodoPresenter(viewModel);
        AddTaskInteractor addTask = new AddTaskInteractor(taskDataAccess, presenter);
        ListTasksInteractor listTasks = new ListTasksInteractor(taskDataAccess, presenter);
        CompleteTaskInteractor completeTask = new CompleteTaskInteractor(taskDataAccess, presenter);
        return new TodoController(addTask, listTasks, completeTask,
                new EditTaskInteractor(taskDataAccess, presenter), new DeleteTaskInteractor(taskDataAccess, presenter),
                new use_case.todo.details.TaskDetailsInteractor(taskDataAccess, presenter),
                new use_case.todo.plan_task.PlanTaskInteractor(taskDataAccess, presenter));
    }

    private static final class NotesModule {
        private final NotesPanel panel;
        private final AgentToolDispatcher dispatcher;

        private NotesModule(NotesPanel panel, AgentToolDispatcher dispatcher) {
            this.panel = panel;
            this.dispatcher = dispatcher;
        }
    }
}
