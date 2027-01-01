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
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONArray stored = new JSONArray(prefs.getString(KEY, "[]"));
            JSONArray cleaned = new JSONArray();
            boolean badCreator = false;
            boolean telugu = false;
            boolean project = false;
            for (int i = 0; i < stored.length(); i++) {
                String fact = stored.optString(i).trim();
                String lower = fact.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("my name is wyra") || lower.contains("creator's name is wyra")
                        || lower.contains("i am wyra") || lower.contains("iam ur boss")) {
                    badCreator = true;
                    continue;
                }
                if (lower.equals("i prefer telugu") || lower.equals("prefers speaking in telugu")
                        || lower.equals("user prefers telugu")) {
                    if (!telugu) cleaned.put("User prefers Telugu/Tenglish conversation.");
                    telugu = true;
                    continue;
                }
                if (lower.contains("builds ai models") || lower.contains("building android ai assistant")
                        || lower.contains("builds android ai assistant")) {
                    if (!project) cleaned.put("User builds Android AI assistant projects.");
                    project = true;
                    continue;
                }
                if (!containsIgnoreCase(cleaned, fact)) cleaned.put(fact);
            }
            if (badCreator) {
                JSONArray corrected = new JSONArray();
                corrected.put("User's name is Sameer.");
                corrected.put("User is the creator of FRIDAY.");
                corrected.put("FRIDAY is the AI assistant created by Sameer.");
                for (int i = 0; i < cleaned.length(); i++) {
                    String fact = cleaned.optString(i);
                    if (!fact.equals("User prefers Telugu/Tenglish conversation.")
                            && !fact.equals("User builds Android AI assistant projects.")) corrected.put(fact);
                }
                cleaned = corrected;
            }
            if (telugu && !containsIgnoreCase(cleaned, "User prefers Telugu/Tenglish conversation."))
                cleaned.put("User prefers Telugu/Tenglish conversation.");
            if (project && !containsIgnoreCase(cleaned, "User builds Android AI assistant projects."))
                cleaned.put("User builds Android AI assistant projects.");
            if (!stored.toString().equals(cleaned.toString()))
                prefs.edit().putString(KEY, cleaned.toString()).apply();
            return cleaned;
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static boolean containsIgnoreCase(JSONArray array, String value) {
        for (int i = 0; i < array.length(); i++)
            if (value.equalsIgnoreCase(array.optString(i))) return true;
        return false;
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

    static synchronized boolean update(Context context, int index, String fact) {
        if (fact == null) return false;
        String clean = fact.trim().replaceAll("\\s+", " ");
        if (clean.length() < 4 || clean.length() > 240) return false;
        JSONArray facts = read(context);
        if (index < 0 || index >= facts.length()) return false;
        for (int i = 0; i < facts.length(); i++)
            if (i != index && clean.equalsIgnoreCase(facts.optString(i))) return false;
        try {
            facts.put(index, clean);
        } catch (org.json.JSONException e) {
            return false;
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, facts.toString()).apply();
        return true;
    }

    static synchronized boolean delete(Context context, int index) {
        JSONArray facts = read(context);
        if (index < 0 || index >= facts.length()) return false;
        JSONArray next = new JSONArray();
        for (int i = 0; i < facts.length(); i++) if (i != index) next.put(facts.optString(i));
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next.toString()).apply();
        return true;
    }

    static synchronized String context(Context context) {
        JSONArray facts = read(context);
        if (facts.length() == 0) return "No saved long-term memories yet.";
        StringBuilder out = new StringBuilder("Saved long-term memories about the user (use only when relevant; never assume beyond these facts):");
        for (int i = 0; i < facts.length(); i++) out.append("\n- ").append(facts.optString(i));
        return out.toString();
    }

    static synchronized void clear(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply();
    }
}
