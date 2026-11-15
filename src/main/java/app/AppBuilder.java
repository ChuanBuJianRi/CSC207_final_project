package app;

import data_access.OpenaiClient;
import data_access.SqliteVectorDataAccess;
import interface_adapter.agent.AgentController;
import interface_adapter.agent.AgentPresenter;
import interface_adapter.agent.AgentViewModel;
import use_case.agent.AgentInteractor;
import view.AgentPanel;
import view.MainFrame;

public class AppBuilder {
    public MainFrame build() {
        AgentViewModel agentViewModel = new AgentViewModel();
        AgentPresenter agentPresenter = new AgentPresenter(agentViewModel);
        SqliteVectorDataAccess memoryStore = SqliteVectorDataAccess.fromEnvironment();
        Runtime.getRuntime().addShutdownHook(new Thread(memoryStore::close, "close-local-search"));
        AgentInteractor agentInteractor = new AgentInteractor(
                OpenaiClient.fromEnvironment(),
                agentPresenter,
                memoryStore);
        AgentController agentController = new AgentController(agentInteractor);
        AgentPanel agentPanel = new AgentPanel(agentController, agentViewModel);
        return new MainFrame(agentPanel);
    }
}
