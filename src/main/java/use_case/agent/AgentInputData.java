package use_case.agent;

public class AgentInputData {
    private final java.util.List<AgentImage> images;
    public java.util.List<AgentImage> getImages() { return images; }

    private final String userMessage;
    private final String model;
    private final String effort;
    private final AgentCreationReview creationReview;

    public AgentInputData(String userMessage, String model) {
        this(userMessage, model, "");
    }

    public AgentInputData(String userMessage, String model, String effort) {
        this(userMessage, model, effort, null);
    }

    public AgentInputData(String userMessage, String model, String effort,
                          AgentCreationReview creationReview) {
        this(userMessage, model, effort, creationReview, java.util.List.of());
    }

    public AgentInputData(String userMessage, String model, String effort,
                          AgentCreationReview creationReview, java.util.List<AgentImage> images) {
        this.images = AgentImage.checkedCopy(images);
        this.userMessage = userMessage;
        this.model = model;
        this.effort = effort;
        this.creationReview = creationReview;
    }

    public AgentCreationReview getCreationReview() { return creationReview; }

    public String getUserMessage() {
        return userMessage;
    }

    public String getModel() {
        return model;
    }

    public String getEffort() {
        return effort;
    }
}
