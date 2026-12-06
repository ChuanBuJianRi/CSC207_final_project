package data_access.agent;

import java.util.Locale;
import org.json.JSONObject;

/** Opts known models into fast inference and recognizes explicit parameter rejection. */
public final class FastMode {
    private FastMode() { }

    static void openAi(JSONObject body, String model, boolean reasoning) {
        if (reasoning && (model.startsWith("gpt-5") || model.startsWith("gpt-6"))) {
            body.put("service_tier", "priority");
        }
    }

    static void claude(JSONObject body, String model) {
        if (model.equals("claude-opus-5-5") || model.startsWith("claude-opus-5-5-")
                || model.equals("claude-fable-5-2") || model.equals("claude-mythos-5-2")) {
            body.put("speed", "fast");
        }
    }

    /** Returns a standard-speed body only for a clearly rejected fast setting, before any output. */
    public static String fallbackBody(String requestBody, int status, String errorBody) {
        if (status != 400 && status != 403 && status != 422) {
            return null;
        }
        String error = errorBody.toLowerCase(Locale.ROOT);
        boolean rejected =
                error.contains("not support")
                        || error.contains("unsupported")
                        || error.contains("unknown")
                        || error.contains("unrecognized")
                        || error.contains("invalid")
                        || error.contains("not allowed")
                        || error.contains("not enabled")
                        || error.contains("unavailable");
        if (!rejected) {
            return null;
        }
        JSONObject body = new JSONObject(requestBody);
        if (body.has("service_tier") && error.contains("service_tier")) {
            body.remove("service_tier");
        } else if ("fast".equals(body.optString("speed"))
                && (error.contains("speed") || error.contains("fast mode"))) {
            body.remove("speed");
        } else {
            return null;
        }
        return body.toString();
    }
}
