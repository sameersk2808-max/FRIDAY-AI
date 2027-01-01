package com.friday.ai;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Daily briefing/planner notification scheduler.
 * Times are configurable by the app; this class does not assume a user's routine.
 */
public final class FridayDailyIntelligence {
    public static final String ACTION_MORNING = "com.friday.ai.DAILY_MORNING_BRIEFING";
    public static final String ACTION_NIGHT = "com.friday.ai.DAILY_NIGHT_PLANNER";
    private static final String CHANNEL = "friday_daily_intelligence";
    private static final String TASK_CHANNEL = "friday_task_reminders";
    private static final String TASKS_KEY = "saved_tasks";

    private FridayDailyIntelligence() {}

    public static void schedule(Context context, int morningHour, int morningMinute,
                                int nightHour, int nightMinute) {
        scheduleOne(context, ACTION_MORNING, 1001, morningHour, morningMinute);
        scheduleOne(context, ACTION_NIGHT, 1002, nightHour, nightMinute);
        context.getSharedPreferences("friday_daily", Context.MODE_PRIVATE).edit()
                .putInt("morning_hour", morningHour).putInt("morning_minute", morningMinute)
                .putInt("night_hour", nightHour).putInt("night_minute", nightMinute)
                .putBoolean("daily_enabled", true).apply();
    }

    public static void scheduleNightOnly(Context context, int nightHour, int nightMinute) {
        scheduleOne(context, ACTION_NIGHT, 1002, nightHour, nightMinute);
        context.getSharedPreferences("friday_daily", Context.MODE_PRIVATE).edit()
                .putInt("night_hour", nightHour).putInt("night_minute", nightMinute)
                .putBoolean("night_enabled", true).apply();
    }

    public static void saveTasks(Context context, String raw) {
        JSONArray tasks;
        try { tasks = new JSONArray(raw); } catch (Exception e) { tasks = new JSONArray(); }
        context.getSharedPreferences("friday_daily", Context.MODE_PRIVATE).edit().putString(TASKS_KEY, tasks.toString()).apply();
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject task = tasks.optJSONObject(i);
            if (task == null) continue;
            String id = task.optString("id", "");
            String title = task.optString("title", "").trim();
            long when = task.optLong("when", 0L);
            if (id.isEmpty() || title.isEmpty() || when <= System.currentTimeMillis()) continue;
            Intent intent = new Intent(context, Receiver.class).setAction("com.friday.ai.TASK_REMINDER")
                    .putExtra("task_id", id).putExtra("task_title", title);
            PendingIntent pending = PendingIntent.getBroadcast(context, id.hashCode(), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            try { manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending); }
            catch (SecurityException denied) { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending); }
        }
    }

    public static String getTasks(Context context) {
        return context.getSharedPreferences("friday_daily", Context.MODE_PRIVATE).getString(TASKS_KEY, "[]");
    }

    public static String tasksSummary(Context context) {
        try {
            JSONArray tasks = new JSONArray(getTasks(context));
            if (tasks.length() == 0) return "No tasks are saved for tomorrow.";
            StringBuilder out = new StringBuilder("Saved schedule:\\n");
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault());
            for (int i = 0; i < tasks.length(); i++) {
                JSONObject task = tasks.optJSONObject(i);
                if (task == null) continue;
                out.append("• ").append(fmt.format(new java.util.Date(task.optLong("when"))))
                        .append(" — ").append(task.optString("title")).append("\\n");
            }
            return out.toString();
        } catch (Exception e) { return "Saved schedule could not be read."; }
    }

    public static void restore(Context context) {
        android.content.SharedPreferences p = context.getSharedPreferences("friday_daily", Context.MODE_PRIVATE);
        if (p.getBoolean("daily_enabled", false)) {
            schedule(context, p.getInt("morning_hour", 7), p.getInt("morning_minute", 0),
                    p.getInt("night_hour", 22), p.getInt("night_minute", 0));
        } else if (p.getBoolean("night_enabled", false)) {
            scheduleNightOnly(context, p.getInt("night_hour", 22), p.getInt("night_minute", 0));
        }
    }

    private static void scheduleOne(Context context, String action, int requestCode, int hour, int minute) {
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Intent intent = new Intent(context, Receiver.class).setAction(action);
        PendingIntent pending = PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, hour);
        next.set(Calendar.MINUTE, minute);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (!next.after(Calendar.getInstance())) next.add(Calendar.DAY_OF_YEAR, 1);
        manager.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(),
                AlarmManager.INTERVAL_DAY, pending);
    }

    static void show(Context context, boolean morning) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "FRIDAY Daily Intelligence",
                    NotificationManager.IMPORTANCE_DEFAULT));
        }
        String title = morning ? "FRIDAY — Morning briefing" : "FRIDAY — Plan tomorrow";
        String body = morning
                ? "Tap to hear today's news, current affairs and your schedule."
                : "Tap to prepare tomorrow's schedule and reminders.";
        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("daily_prompt", morning ? "Give me today's Telangana, India and world top news, current affairs, and my schedule." :
                        "Prepare tomorrow's schedule using my saved tasks and preferences. Ask me for missing details.")
                .putExtra("open_planner", !morning);
        PendingIntent content = PendingIntent.getActivity(context, morning ? 1101 : 1102, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(context, CHANNEL)
                : new android.app.Notification.Builder(context);
        manager.notify(morning ? 2101 : 2102, builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(body).setContentIntent(content).setAutoCancel(true).build());
    }

    private static void showTask(Context context, String id, String title) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(new NotificationChannel(TASK_CHANNEL, "FRIDAY Task reminders", NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("task_reminder", true).putExtra("task_title", title == null ? "Scheduled task" : title);
        PendingIntent content = PendingIntent.getActivity(context, id == null ? 3100 : id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new android.app.Notification.Builder(context, TASK_CHANNEL) : new android.app.Notification.Builder(context);
        manager.notify(id == null ? 3100 : id.hashCode(), builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("FRIDAY — Task reminder").setContentText(title == null ? "It's time for your scheduled task." : title)
                .setContentIntent(content).setAutoCancel(true).build());
    }

    public static class Receiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            if ("com.friday.ai.TASK_REMINDER".equals(intent.getAction())) { showTask(context, intent.getStringExtra("task_id"), intent.getStringExtra("task_title")); return; }\n            show(context, ACTION_MORNING.equals(intent.getAction()));
        }
    }

    public static class BootReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent != null && (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))) restore(context);
        }
    }
}
