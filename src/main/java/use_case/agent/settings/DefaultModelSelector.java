package use_case.agent.settings;

/** Selects the initial model without coupling settings persistence to a provider list. */
@FunctionalInterface
public interface DefaultModelSelector {
    String select(String baseUrl);
}
