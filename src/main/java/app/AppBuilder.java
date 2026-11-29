package app;

import data_access.AppSettings;
import data_access.OpenaiClient;
import data_access.SqliteDatabase;
import data_access.SqliteVectorDataAccess;
import data_access.SqliteNoteDAO;
import data_access.SqliteTaskDAO;
import data_access.XweatherWeatherClient;
import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentPresenter;
import interface_adapter.agent.AgentToolDispatcher;
import interface_adapter.agent.AgentViewModel;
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
import interface_adapter.todo.TodoAgentTools;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import interface_adapter.weather.WeatherController;
import interface_adapter.weather.WeatherPresenter;
import interface_adapter.weather.WeatherViewModel;
import use_case.agent.AgentDataAccessInterface;
import use_case.agent.AgentInteractor;
import use_case.agent.AgentToolExecutor;
import use_case.notes.create_note.CreateNoteInteractor;
import use_case.notes.delete_note.DeleteNoteInteractor;
import use_case.notes.get_note.GetNoteInteractor;
import use_case.notes.list_notes.ListNotesInteractor;
import use_case.notes.update_note.UpdateNoteInteractor;
import use_case.todo.TaskDataAccessInterface;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.delete_task.DeleteTaskInteractor;
import use_case.todo.edit_task.EditTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.todo.plan_task.PlanTaskInteractor;
import use_case.weather.GetWeatherInputBoundary;
import use_case.weather.GetWeatherInteractor;
import view.AgentPanel;
import view.MainFrame;
import view.NotesPanel;
import view.TodoPanel;
import view.WeatherPanel;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;

public class AppBuilder {
    public MainFrame build() {
        SqliteDatabase database = SqliteDatabase.fromEnvironment();
        database.initializeSchema();
        SqliteNoteDAO noteDataAccess = new SqliteNoteDAO(database);
        SqliteVectorDataAccess memoryDataAccess = SqliteVectorDataAccess.fromDatabase(database);
        Runtime.getRuntime().addShutdownHook(new Thread(memoryDataAccess::close, "close-local-search"));
        OpenaiClient openaiClient = OpenaiClient.fromEnvironment();
        AppSettings appSettings = AppSettings.load();
        if (!appSettings.getApiKey().isBlank()) {
            openaiClient.setApiKey(appSettings.getApiKey());
        }
        if (!appSettings.getBaseUrl().isBlank()) {
            openaiClient.setBaseUrl(appSettings.getBaseUrl());
        }
        SettingsController settingsController = new SettingsController(openaiClient, appSettings);
        String defaultModel = settingsController.getDefaultModel();

        TaskDataAccessInterface taskDataAccess = new SqliteTaskDAO(database);
        TodoViewModel todoViewModel = new TodoViewModel();
        TodoController todoController = buildTodoController(taskDataAccess, todoViewModel);
        TodoPanel todoPanel = new TodoPanel(todoController, todoViewModel);
        List<AgentToolExecutor> todoTools = TodoAgentTools.create(taskDataAccess,
                () -> SwingUtilities.invokeLater(todoController::loadTasks), todoPanel::confirmDeletion);

        NotesModule notes = buildNotesModule(
                noteDataAccess, memoryDataAccess, openaiClient, defaultModel, todoTools);
        AgentPanel agentPanel = buildAgentPanel(
                memoryDataAccess, openaiClient, notes.dispatcher, defaultModel);
        return new MainFrame(buildWeatherPanel(), agentPanel, todoPanel, notes.panel, settingsController);
    }

    private WeatherPanel buildWeatherPanel() {
        WeatherViewModel viewModel = new WeatherViewModel();
        WeatherPresenter presenter = new WeatherPresenter(viewModel);
        GetWeatherInputBoundary interactor = new GetWeatherInteractor(
                XweatherWeatherClient.fromEnvironment(),
                presenter);

        WeatherController controller = new WeatherController(interactor);
        return new WeatherPanel(controller, viewModel);
    }

    private NotesModule buildNotesModule(SqliteNoteDAO noteDataAccess,
                                         AgentDataAccessInterface memoryDataAccess,
                                         OpenaiClient openaiClient,
                                         String defaultModel,
                                         List<AgentToolExecutor> todoTools) {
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
                defaultModel, null);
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

    private TodoController buildTodoController(TaskDataAccessInterface taskDataAccess, TodoViewModel viewModel) {
        TodoPresenter presenter = new TodoPresenter(viewModel);
        AddTaskInteractor addTask = new AddTaskInteractor(taskDataAccess, presenter);
        ListTasksInteractor listTasks = new ListTasksInteractor(taskDataAccess, presenter);
        CompleteTaskInteractor completeTask = new CompleteTaskInteractor(taskDataAccess, presenter);
        return new TodoController(addTask, listTasks, completeTask,
                new EditTaskInteractor(taskDataAccess, presenter), new DeleteTaskInteractor(taskDataAccess, presenter),
                new PlanTaskInteractor(taskDataAccess, presenter));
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
