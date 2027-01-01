package com.friday.ai;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Reads the authenticated OpenRouter key's usage and remaining limit. */
final class FridayProviderMonitor {
    private FridayProviderMonitor() {}

    static String checkOpenRouter(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            return "OpenRouter API key is not configured.";
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("https://openrouter.ai/api/v1/key").openConnection();
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(15000);
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) return "OpenRouter usage check failed (HTTP " + status + ").";
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (InputStream input = stream) {
                byte[] buffer = new byte[2048];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            String raw = output.toString("UTF-8");
            if (status < 200 || status >= 300) {
                String message = raw;
                try {
                    JSONObject error = new JSONObject(raw).optJSONObject("error");
                    if (error != null) message = error.optString("message", raw);
                } catch (Exception ignored) { }
                return "OpenRouter usage check failed (HTTP " + status + "): " + message;
            }
            JSONObject root = new JSONObject(raw);
            JSONObject data = root.optJSONObject("data");
            if (data == null) return "OpenRouter returned an unexpected usage response.";
            double usage = data.optDouble("usage", -1);
            double limit = data.optDouble("limit", -1);
            double remaining = data.optDouble("limit_remaining", -1);
            boolean freeTier = data.optBoolean("is_free_tier", false);
            StringBuilder report = new StringBuilder("OpenRouter key status");
            if (usage >= 0) report.append("\nUsage: $").append(String.format(java.util.Locale.US, "%.4f", usage));
            if (limit >= 0) report.append("\nKey limit: $").append(String.format(java.util.Locale.US, "%.4f", limit));
            if (remaining >= 0) report.append("\nRemaining: $").append(String.format(java.util.Locale.US, "%.4f", remaining));
            if (freeTier) report.append("\nFree-tier key");
            if (usage < 0 && limit < 0 && remaining < 0) {
                report.append("\nUsage values were not supplied by the API for this key.");
            }
            report.append("\nNote: this is key-level usage, not a guarantee that every free model/provider route is available.");
            return report.toString();
        } catch (Exception error) {
            return "OpenRouter usage check failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " — " + error.getMessage());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}