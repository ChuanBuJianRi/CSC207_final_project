package data_access.agent;

import org.json.JSONException;
import org.json.JSONObject;

/** Converts model service errors into user-facing text. */
public final class ModelServiceErrors {
    private ModelServiceErrors() { }

    public static String message(String body, int status) {
        try {
            JSONObject root = new JSONObject(body);
            Object error = root.opt("error");
            if (error instanceof JSONObject) {
                String message = ((JSONObject) error).optString("message", "");
                if (!message.isBlank()) {
                    return message;
                }
            } else if (error instanceof String && !((String) error).isBlank()) {
                return (String) error;
            }
            String message = root.optString("message", "");
            if (!message.isBlank()) {
                return message;
            }
        } catch (JSONException exception) {
            // Fall through to the status message.
        }
        return "The model request failed with status " + status + ".";
    }
}
