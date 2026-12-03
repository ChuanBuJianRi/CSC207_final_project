package data_access.agent;

/** Resolves a nonblank model identifier to its wire protocol. */
@FunctionalInterface
public interface ModelProtocolResolver {
    ModelProtocol resolve(String model);
}
