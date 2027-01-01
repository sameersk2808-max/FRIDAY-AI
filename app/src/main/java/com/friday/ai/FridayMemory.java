package com.friday.ai;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local, user-controlled long-term memory for FRIDAY. */
final class FridayMemory {
    private static final String PREFS = "friday_long_term_memory";
    private static final String KEY = "facts";
    private FridayMemory() {}

    static synchronized JSONArray read(Context context) {
        try {
            String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]");
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static synchronized boolean add(Context context, String fact) {
        if (fact == null) return false;
        String clean = fact.trim().replaceAll("\\s+", " ");
        if (clean.length() < 4 || clean.length() > 240) return false;
        JSONArray old = read(context);
        for (int i = 0; i < old.length(); i++) {
            if (clean.equalsIgnoreCase(old.optString(i))) return false;
        }
        JSONArray next = new JSONArray();
        int start = Math.max(0, old.length() - 99);
        for (int i = start; i < old.length(); i++) next.put(old.optString(i));
        next.put(clean);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next.toString()).apply();
        return true;
    }

    static synchronized String context(Context context) {
        JSONArray facts = read(context);
        if (facts.length() == 0) return "No saved long-term memories yet.";
        StringBuilder out = new StringBuilder("Saved long-term memories about the user (use only when relevant; never assume beyond these facts):");
        for (int i = 0; i < facts.length(); i++) out.append("\\n- ").append(facts.optString(i));
        return out.toString();
    }

    static synchronized void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply();
    }
}
