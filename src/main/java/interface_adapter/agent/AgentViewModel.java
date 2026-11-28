package interface_adapter.agent;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;

public class AgentViewModel {
    public static final String STREAM_CHUNK = "streamChunk";

    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private String response = "";
    private String model = "";
    private String errorMessage = "";

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }

    public void streamChunk(String chunk) {
        changes.firePropertyChange(STREAM_CHUNK, null, chunk);
    }

    public String getResponse() {
        return response;
    }

    public void setResponse(String response) {
        this.response = response;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
}
