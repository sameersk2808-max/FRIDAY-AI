package com.friday.ai;

import android.content.Context;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Sends explicit user capability requests to the PR-only Worker. */
final class FridaySelfDevelopmentClient {
    private FridaySelfDevelopmentClient() {}

    static boolean route(Context context, String command, Consumer<String> reply) {
        if (command == null) return false;
        String task = command.trim();
        java.util.regex.Matcher match = java.util.regex.Pattern.compile("(?is)^(?:friday\\s+)?(?:implement|build|add|self develop|improve yourself)\\s+(.+)$").matcher(task);
        if (!match.matches()) return false;
        task = match.group(1).trim();
        if (task.isEmpty() || task.length() > 2000) { reply.accept("Give a capability request up to 2,000 characters."); return true; }
        final String requested = task;
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                String base = context.getSharedPreferences("friday_pairing", Context.MODE_PRIVATE).getString("service_url", "");
                String token = FridaySecureStore.readDeviceToken(context);
                if (!base.startsWith("https://") || token.isEmpty()) throw new Exception("Pair this device with the deployed FRIDAY Worker first.");
                connection = (HttpURLConnection) new URL(base + "/v1/capability-requests").openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000); connection.setReadTimeout(45000); connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("Authorization", "Bearer " + token);
                byte[] body = new JSONObject().put("task", requested).toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = connection.getOutputStream()) { out.write(body); }
                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                if (stream != null) try (InputStream in = stream) { byte[] buffer = new byte[2048]; int n; while ((n = in.read(buffer)) != -1 && bytes.size() < 20000) bytes.write(buffer, 0, n); }
                JSONObject result = new JSONObject(bytes.toString("UTF-8"));
                if (status < 200 || status >= 300) throw new Exception(result.optString("error", "Worker request failed"));
                String state = result.optString("status", "request complete");
                String summary = result.optString("summary", "No implementation summary returned.");
                String pr = result.optString("pull_request", "");
                String message = "FRIDAY development: " + state + ". " + summary + (pr.isEmpty() ? "" : "\\nReview PR: " + pr)
                        + "\\nCode proposals are not auto-merged; CI and human review are required.";
                reply.accept(message);
            } catch (Exception e) {
                reply.accept("FRIDAY development request failed: " + (e.getMessage() == null ? "unknown error" : e.getMessage()));
            } finally { if (connection != null) connection.disconnect(); }
        }).start();
        reply.accept("Sending a development proposal request to the paired Worker…");
        return true;
    }
}