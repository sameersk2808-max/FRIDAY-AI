package com.friday.ai;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;

/**
 * Phase 4: Gemini-backed intent planning with a strict local command allowlist.
 * The model may propose a plan; only locally validated navigation/search steps run.
 * Messaging, calls, payments, purchases, app force-stop, and arbitrary taps are excluded.
 */
final class FridayAgentBrain {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_STEPS = 8;
    private static final long TIMEOUT_MS = 45000L;
    private static long generation = 0;
    private static boolean planning = false;
    private static boolean paused = false;
    private static Runnable deferred = null;

    private FridayAgentBrain() {}

    static boolean handleControl(String command, Consumer<String> reply) {
        String q = command == null ? "" : command.trim().toLowerCase(Locale.ROOT);
        if (q.matches("pause|pause agent")) {
            paused = true;
            reply.accept("Agent paused. New plans will wait until you resume.");
            return true;
        }
        if (q.matches("resume|resume agent")) {
            paused = false;
            Runnable pending = deferred;
            deferred = null;
            reply.accept("Agent resumed.");
            if (pending != null) pending.run();
            return true;
        }
        if (q.matches("agent status|agent planning status")) {
            reply.accept(planning ? "Agent is planning." :
                    paused ? (deferred != null ? "Agent paused; a validated plan is waiting." : "Agent paused.") :
                    "Agent is idle. No pending plan.");
            return true;
        }
        if (q.matches("cancel agent|stop agent")) {
            if (planning || deferred != null) {
                generation++;
                planning = false;
                deferred = null;
                reply.accept("Pending agent plan cancelled. Already started actions cannot be undone.");
            } else reply.accept("No pending agent plan.");
            return true;
        }
        return false;
    }

    static void plan(Context context, String request, Consumer<String> reply) {
        if (request == null || request.trim().isEmpty()) {
            reply.accept("Tell FRIDAY what you want done.");
            return;
        }
        MainActivity activity = MainActivity.current;
        if (activity == null) {
            reply.accept("Open FRIDAY before starting an agent plan.");
            return;
        }
        String key = activity.getPreferences(0).getString("gemini_key", "");
        if (key.trim().isEmpty()) {
            reply.accept("Connect Gemini in FRIDAY AI settings first.");
            return;
        }

        final long id = ++generation;
        planning = true;
        deferred = null;
        reply.accept("FRIDAY is planning the task…");
        MAIN.postDelayed(() -> {
            if (planning && id == generation) {
                planning = false;
                generation++;
                reply.accept("Planning timed out. No actions were taken.");
            }
        }, TIMEOUT_MS);

        new Thread(() -> {
            List<String> steps = requestPlan(key, request.trim());
            MAIN.post(() -> {
                if (id != generation) return;
                planning = false;
                if (MainActivity.current != activity) {
                    reply.accept("FRIDAY closed before the plan was ready. No actions were taken.");
                    return;
                }
                if (steps == null || steps.isEmpty() || steps.size() > MAX_STEPS) {
                    reply.accept("Gemini did not return a supported plan. No actions were taken.");
                    return;
                }
                StringBuilder preview = new StringBuilder("Validated plan (").append(steps.size()).append(" steps):");
                for (int i = 0; i < steps.size(); i++) preview.append("\n").append(i + 1).append(". ").append(steps.get(i));
                reply.accept(preview.toString());

                Runnable execute = () -> {
                    if (id != generation) return;
                    if (steps.size() == 1) {
                        String step = steps.get(0);
                        boolean routed = FridayAccess.executeRankedSearch(context, step, reply);
                        MainActivity active = MainActivity.current;
                        if (!routed && active != null) routed = FridaySocial.route(active, step, reply);
                        if (!routed && active != null) routed = FridayDailyTools.route(active, step, reply);
                        if (!routed && active != null) routed = FridayLiveInfo.route(active, step, reply);
                        if (!routed && active != null) routed = FridayMailTools.route(active, step, reply);
                        if (!routed) routed = FridayPhase8.handle(context, step, reply);
                        if (!routed) routed = FridayPhase6.handle(context, step, reply);
                        if (!routed) routed = FridayPhase5.handle(context, step, reply);
                        if (!routed) routed = FridayWallpaper.handle(context, step, reply);
                        if (!routed) routed = FridayPhase3.handle(context, step, reply);
                        if (!routed) routed = FridayScreen.route(step, reply);
                        if (!routed) reply.accept("Validated step could not be routed. No action taken.");
                    } else {
                        String chain = String.join(" then ", steps);
                        if (!FridayTaskRunner.handle(context, chain, reply))
                            reply.accept("Task runner rejected the validated plan. No actions taken.");
                    }
                };
                if (paused) {
                    deferred = execute;
                    reply.accept("Plan is ready and paused. Say resume agent to run it.");
                } else {
                    execute.run();
                }
            });
        }, "Friday-AgentPlanner").start();
    }

    private static List<String> requestPlan(String key, String request) {
        HttpsURLConnection connection = null;
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent");
            connection = (HttpsURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("x-goog-api-key", key);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);

            String instruction =
                "You are FRIDAY's task planner. Convert the user's request into a JSON array of 1 to 8 short command strings. " +
                "Only plan reversible, low-risk phone navigation and search. Never plan sending messages, calls, payments, purchases, " +
                "logging in, entering passwords, deleting data, force-stopping apps, or tapping arbitrary screen controls. " +
                "Allowed command forms: 'open [exact installed app label]'; " +
                "'open [exact installed app label] and search [query]'; " +
                "'open chrome|youtube|google|spotify|play store|maps and search [query] and open first|second|third result'; " +
                "'search [query] in chrome|youtube|google|play store|maps'; " +
                "'scroll up'; 'scroll down'; 'go back'; 'go home'; 'open recent apps'; " +
                "'open notifications'; 'open quick settings'; 'wait N seconds' where N is 1 to 30; " +
                "'search images for [query] and download first image'; " +
                "'set latest downloaded image as lock screen wallpaper'. " +
                "'volume up'; 'volume down'; 'mute volume'; 'unmute volume'; " +
                "'turn on wifi'; 'turn off wifi'; 'turn on bluetooth'; 'turn off bluetooth'. " +
                "Do not invent extra steps or app names. Return JSON only, no markdown. " +
                "User request: " + request;
            org.json.JSONObject body = new org.json.JSONObject()
                .put("contents", new org.json.JSONArray().put(new org.json.JSONObject()
                    .put("parts", new org.json.JSONArray().put(new org.json.JSONObject().put("text", instruction)))));
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.toString().getBytes("UTF-8"));
            }
            if (connection.getResponseCode() != 200) return null;
            String raw;
            try (InputStream in = connection.getInputStream(); ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                int count;
                while ((count = in.read(chunk)) != -1) buffer.write(chunk, 0, count);
                raw = buffer.toString("UTF-8");
            }
            String text = new org.json.JSONObject(raw).getJSONArray("candidates")
                .getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                .getJSONObject(0).getString("text").trim();
            if (text.startsWith("```")) {
                int firstLine = text.indexOf('\n');
                int lastFence = text.lastIndexOf("```");
                if (firstLine >= 0 && lastFence > firstLine) text = text.substring(firstLine + 1, lastFence).trim();
            }
            org.json.JSONArray array = new org.json.JSONArray(text);
            if (array.length() < 1 || array.length() > MAX_STEPS) return null;
            List<String> steps = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                Object item = array.opt(i);
                if (!(item instanceof String)) return null;
                String step = ((String) item).trim().replaceAll("\\s+", " ");
                if (!isAllowed(step)) return null;
                steps.add(step);
            }
            return steps;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static boolean isAllowed(String step) {
        String s = step.toLowerCase(Locale.ROOT);
        String apps = "(youtube|chrome|google|spotify|play store|maps)";
        return s.matches("open .{1,80}") ||
            s.matches("open .{1,80} and search .{1,180}") ||
            s.matches("open " + apps + " and search .{1,150} and open (first|second|third) result") ||
            s.matches("search .{1,180} in (chrome|youtube|google|play store|maps)") ||
            s.matches("scroll (up|down)|go back|go home|open recent apps|open notifications|open quick settings") ||
            s.matches("wait ([1-9]|[12][0-9]|30) seconds?") ||
            s.matches("volume up|volume down|mute volume|unmute volume") ||
            s.matches("turn (on|off) (wifi|wi-fi|bluetooth)") ||
            s.matches("search images for .{1,150} and download first image") ||
            s.matches("set latest downloaded image as lock screen wallpaper");
    }
}
