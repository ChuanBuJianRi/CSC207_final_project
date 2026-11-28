package app;

import data_access.InMemoryTaskDAO;
import data_access.OpenaiClient;
import data_access.VectorDataAccess;
import data_access.XweatherWeatherClient;
import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentPresenter;
import interface_adapter.agent.AgentViewModel;
import interface_adapter.todo.TodoController;
import interface_adapter.todo.TodoPresenter;
import interface_adapter.todo.TodoViewModel;
import interface_adapter.weather.WeatherController;
import interface_adapter.weather.WeatherPresenter;
import interface_adapter.weather.WeatherViewModel;
import use_case.agent.AgentInteractor;
import use_case.todo.TaskDataAccessInterface;
import use_case.todo.add_task.AddTaskInteractor;
import use_case.todo.complete_task.CompleteTaskInteractor;
import use_case.todo.list_tasks.ListTasksInteractor;
import use_case.weather.GetWeatherInputBoundary;
import use_case.weather.GetWeatherInteractor;
import view.AgentPanel;
import view.MainFrame;
import view.TodoPanel;
import view.WeatherPanel;

/**
 * Creates and connects application components.
 */
public class AppBuilder {
    public MainFrame build() {
        WeatherPanel weatherPanel = buildWeatherPanel();
        AgentPanel agentPanel = buildAgentPanel();
        TodoPanel todoPanel = buildTodoPanel();

        return new MainFrame(weatherPanel, agentPanel, todoPanel);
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

    private AgentPanel buildAgentPanel() {
        AgentViewModel viewModel = new AgentViewModel();
        AgentPresenter presenter = new AgentPresenter(viewModel);
        AgentInteractor interactor = new AgentInteractor(
                OpenaiClient.fromEnvironment(),
                presenter,
                VectorDataAccess.fromEnvironment());

        AgentController controller = new AgentController(interactor);
        return new AgentPanel(controller, viewModel);
    }

    private TodoPanel buildTodoPanel() {
        TodoViewModel viewModel = new TodoViewModel();
        TodoPresenter presenter = new TodoPresenter(viewModel);
        TaskDataAccessInterface taskDataAccess = new InMemoryTaskDAO();

        AddTaskInteractor addTask = new AddTaskInteractor(taskDataAccess, presenter);
        ListTasksInteractor listTasks = new ListTasksInteractor(taskDataAccess, presenter);
        CompleteTaskInteractor completeTask =
                new CompleteTaskInteractor(taskDataAccess, presenter);

        TodoController controller = new TodoController(addTask, listTasks, completeTask);
        return new TodoPanel(controller, viewModel);
    }
}