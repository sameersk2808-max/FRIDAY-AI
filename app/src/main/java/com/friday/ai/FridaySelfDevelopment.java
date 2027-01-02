package com.friday.ai;

import android.content.Context;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Safe first stage of FRIDAY's self-development workflow.
 *
 * This module records unsupported requests as capability gaps. It deliberately
 * does not download, compile, install, or execute generated code on-device.
 * Those steps require a trusted development/build service and explicit approval.
 */
public final class FridaySelfDevelopment {
    private static final String PREFS = "friday_self_development";
    private static final String KEY_GAPS = "capability_gaps";
    private static final int MAX_GAPS = 20;
    private FridaySelfDevelopment() {}

    public static boolean handle(Context context, String command, java.util.function.Consumer<String> reply) {
        if (command == null) return false;
        String q = command.trim().toLowerCase(Locale.ROOT);
        if (q.matches("^(friday )?(show|list) (missing capabilities|capability gaps|unsupported requests)$")) {
            reply.accept(list(context));
            return true;
        }
        if (q.matches("^(friday )?(clear|delete) (missing capabilities|capability gaps|unsupported requests)$")) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_GAPS).apply();
            reply.accept("Saved capability-gap list cleared.");
            return true;
        }
        if (q.matches("^(friday )?(self development status|self development report)$")) {
            reply.accept("FRIDAY Self-Development: request capture is active. Missing requests can be reviewed with 'show missing capabilities'. Automatic source-code generation, GitHub commits, APK builds and installation are not connected yet.");
            return true;
        }
        return false;
    }

    public static boolean captureGap(Context context, String command, java.util.function.Consumer<String> reply) {
        if (context == null || command == null || command.trim().isEmpty()) return false;
        String cleaned = command.trim().replaceAll("\\s+", " ");
        if (cleaned.length() > 240) cleaned = cleaned.substring(0, 240);
        String old = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GAPS, "");
        String line = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date()) + " | " + cleaned.replace("\\n", " ");
        String[] rows = (old == null || old.isEmpty()) ? new String[0] : old.split("\\n");
        StringBuilder saved = new StringBuilder();
        int start = Math.max(0, rows.length - MAX_GAPS + 1);
        for (int i = start; i < rows.length; i++) {
            if (!rows[i].trim().isEmpty()) saved.append(rows[i]).append("\\n");
        }
        saved.append(line);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_GAPS, saved.toString()).apply();
        reply.accept("Ee command ki current FRIDAY lo supported capability dorakaledu. Missing capability request save chesanu. Source code generate cheyyadam, GitHub lo integrate cheyyadam, APK build/test cheyyadam kosam trusted development service inka connect cheyyali. Ippudu task execute kaaledu.");
        FridayDeveloperMode.record(context, "CAPABILITY_GAP", cleaned);
        return true;
    }

    private static String list(Context context) {
        String value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GAPS, "");
        if (value == null || value.trim().isEmpty()) return "No missing capability requests saved.";
        return "Saved missing capability requests:\\n" + value;
    }
}
