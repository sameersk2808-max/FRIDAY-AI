package com.friday.ai;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class FridayDeveloperMode {
    private static final String PREFS = "friday_developer_tools";
    private static final String KEY_LOGS = "activity_logs";
    private FridayDeveloperMode() {}

    public static void record(Context context, String type, String detail) {
        if (context == null || detail == null || detail.trim().isEmpty()) return;
        try {
            android.content.SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String old = p.getString(KEY_LOGS, "");
            String line = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(new Date())
                    + " [" + safe(type) + "] " + detail.replaceAll("\\s+", " ").trim();
            String combined = old.isEmpty() ? line : old + "\n" + line;
            String[] rows = combined.split("\\n");
            StringBuilder keep = new StringBuilder();
            int start = Math.max(0, rows.length - 60);
            for (int i = start; i < rows.length; i++) {
                if (keep.length() > 0) keep.append("\n");
                keep.append(rows[i]);
            }
            p.edit().putString(KEY_LOGS, keep.toString()).apply();
        } catch (Exception ignored) {}
    }

    private static String safe(String value) {
        if (value == null) return "INFO";
        return value.replaceAll("[^A-Za-z0-9 _-]", "").trim();
    }

    public static String logs(Context context) {
        String value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LOGS, "");
        if (value == null || value.trim().isEmpty()) return "No activity recorded yet.";
        String[] rows = value.split("\\n");
        StringBuilder out = new StringBuilder();
        for (int i = Math.max(0, rows.length - 18); i < rows.length; i++) out.append(rows[i]).append("\n");
        return out.toString().trim();
    }

    public static void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_LOGS).apply();
    }

    public static String report(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        b.append("App version: ").append(version(c)).append("\n");
        b.append("Microphone permission: ").append(granted(c, android.Manifest.permission.RECORD_AUDIO)).append("\n");
        b.append("Camera permission: ").append(granted(c, android.Manifest.permission.CAMERA)).append("\n");
        if (Build.VERSION.SDK_INT >= 33) b.append("Notification permission: ").append(granted(c, android.Manifest.permission.POST_NOTIFICATIONS)).append("\n");
        b.append("Accessibility service: ").append(accessibilityEnabled(c)).append("\n");
        b.append("Notification access: ").append(notificationAccessEnabled(c)).append("\n");
        b.append("Overlay permission: ").append(Settings.canDrawOverlays(c)).append("\n");
        if (Build.VERSION.SDK_INT >= 23) b.append("Battery optimization ignored: ").append(c.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName())).append("\n");
        android.content.SharedPreferences prefs = c.getSharedPreferences("FridayPrefs", Context.MODE_PRIVATE);
        b.append("AI provider keys configured: ").append(hasAnyProviderKey(c)).append("\n");
        b.append("Wake word: Paused by user");
        return b.toString();
    }

    private static boolean hasAnyProviderKey(Context c) {
        for (String name : new String[]{"gemini_key", "cloudflare_token", "openrouter_key"}) {
            if (!c.getSharedPreferences(c.getClass().getSimpleName() + "_preferences", Context.MODE_PRIVATE).getString(name, "").trim().isEmpty()) return true;
        }
        return false;
    }

    private static boolean granted(Context c, String permission) {
        return c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean accessibilityEnabled(Context c) {
        String enabled = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return enabled != null && enabled.toLowerCase(Locale.ROOT).contains(c.getPackageName().toLowerCase(Locale.ROOT));
    }

    private static boolean notificationAccessEnabled(Context c) {
        String enabled = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.toLowerCase(Locale.ROOT).contains(c.getPackageName().toLowerCase(Locale.ROOT));
    }

    private static String version(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (Exception e) { return "unknown"; }
    }

    public static boolean route(Activity activity, String command, Consumer<String> reply) {
        if (command == null) return false;
        String q = command.toLowerCase(Locale.ROOT).trim().replaceAll("[.!?]+$", "");
        if (q.matches("^(friday )?(developer mode|open developer mode|developer tools|open developer tools|friday diagnostics|run diagnostics|check friday diagnostics|show activity logs|show developer logs)$")) {
            ((MainActivity) activity).openDeveloperTools();
            reply.accept("Opening Developer Mode diagnostics and recent activity.");
            return true;
        }
        if (q.matches("^(friday )?(clear activity logs|clear developer logs)$")) {
            clear(activity);
            reply.accept("Developer activity logs cleared.");
            return true;
        }
        if (q.matches("^(friday )?(check permissions|permission status|show permission status)$")) {
            reply.accept(report(activity));
            return true;
        }
        return false;
    }
}
