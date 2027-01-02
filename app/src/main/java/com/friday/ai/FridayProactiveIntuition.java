package com.friday.ai;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Opt-in schedule awareness based only on tasks explicitly saved by the user.
 * It does not monitor sleep, health, location, or background device activity.
 */
public final class FridayProactiveIntuition {
    private static final String PREFS = "friday_proactive_intuition";
    private static final String ENABLED = "enabled";

    private FridayProactiveIntuition() {}

    public static boolean route(Context context, String raw, Consumer<String> reply) {
        if (context == null || raw == null) return false;
        String command = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        if (command.matches("(enable|turn on|start) (friday )?(proactive intuition|proactive mode|schedule awareness)")) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, true).apply();
            reply.accept("Proactive Intuition enabled. FRIDAY will use only tasks you save in its schedule and existing reminders; it does not monitor personal activity.");
            return true;
        }
        if (command.matches("(disable|turn off|stop) (friday )?(proactive intuition|proactive mode|schedule awareness)")) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, false).apply();
            reply.accept("Proactive Intuition paused. Your saved tasks and existing reminders are unchanged.");
            return true;
        }
        if (command.matches("(check|review|analyse|analyze) (my )?(saved )?(schedule|tasks)|what should i focus on|what is next|what's next|any schedule conflicts|schedule check cheyyi|next enti|na tasks check cheyyi")) {
            if (!isEnabled(context)) {
                reply.accept("Proactive Intuition is off. Say 'enable proactive intuition' to review your saved schedule.");
            } else {
                reply.accept(buildSummary(context));
            }
            return true;
        }
        return false;
    }

    public static boolean isEnabled(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ENABLED, false);
    }

    private static String buildSummary(Context context) {
        try {
            JSONArray tasks = new JSONArray(FridayDailyIntelligence.getTasks(context));
            if (tasks.length() == 0) return "Your FRIDAY schedule is empty. Add tasks with Prepare Tomorrow first.";
            long now = System.currentTimeMillis();
            StringBuilder out = new StringBuilder("Schedule check:");
            SimpleDateFormat fmt = new SimpleDateFormat("EEE, h:mm a", Locale.getDefault());
            int upcoming = 0, overdue = 0, conflicts = 0;
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject a = tasks.optJSONObject(i);
                if (a == null) continue;
                long at = a.optLong("when", 0L);
                String title = a.optString("title", "Untitled task");
                if (at > now) upcoming++; else if (at > 0) overdue++;
                for (int j = i + 1; j < tasks.length(); j++) {
                    JSONObject b = tasks.optJSONObject(j);
                    if (b != null && at > 0 && at == b.optLong("when", -1L)) {
                        conflicts++;
                        out.append("\\n• Time conflict: ").append(title).append(" and ")
                           .append(b.optString("title", "Untitled task")).append(" are saved for ")
                           .append(fmt.format(new Date(at))).append(".");
                    }
                }
            }
            out.append("\\nUpcoming saved tasks: ").append(upcoming)
               .append(". Past-due saved tasks: ").append(overdue).append(".");
            if (conflicts == 0) out.append("\\nNo exact-time conflicts found in the saved tasks.");
            out.append("\\nThese checks use only your saved FRIDAY tasks; no other activity is monitored.");
            return out.toString();
        } catch (Exception e) {
            return "I couldn't read the saved schedule. Your tasks have not been changed.";
        }
    }
}
