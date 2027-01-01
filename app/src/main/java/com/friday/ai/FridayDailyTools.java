package com.friday.ai;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Daily-life commands not already covered by the planner and RSS briefing. */
public final class FridayDailyTools {
    private FridayDailyTools() {}

    public static boolean route(MainActivity activity, String raw, Consumer<String> reply) {
        if (raw == null) return false;
        String command = raw.trim();
        String lower = command.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        Matcher event = Pattern.compile("(?i)^(?:add|create|schedule) (?:a )?(?:calendar )?(?:event|appointment|meeting) (?:called |named )?(.+)$").matcher(command);
        if (event.matches()) {
            String title = event.group(1).trim();
            if (title.isEmpty()) { reply.accept("Please say the calendar event title."); return true; }
            try {
                Intent intent = new Intent(Intent.ACTION_INSERT).setData(android.provider.CalendarContract.Events.CONTENT_URI)
                        .putExtra(android.provider.CalendarContract.Events.TITLE, title);
                if (intent.resolveActivity(activity.getPackageManager()) == null) {
                    reply.accept("No compatible calendar app is available.");
                } else {
                    activity.startActivity(intent);
                    reply.accept("Calendar opened with the event title. Review the date and time, then save it.");
                }
            } catch (Exception e) { reply.accept("Could not open the calendar event form."); }
            return true;
        }

        Matcher weather = Pattern.compile("(?i)^(?:weather|forecast|temperature)(?:\\s+(?:in|for|at)\\s+(.+))?$").matcher(command);
        if (weather.matches()) {
            String place = weather.group(1) == null ? "" : weather.group(1).trim();
            String query = place.isEmpty() ? "weather today" : "weather today in " + place;
            openWeb(activity, "https://www.google.com/search?q=" + Uri.encode(query),
                    "Opening a live weather search" + (place.isEmpty() ? "." : " for " + place + "."),
                    "Could not open weather search.", reply);
            return true;
        }

        Matcher directions = Pattern.compile("(?i)^(?:navigate to|directions to|route to|take me to|find route to) (.+)$").matcher(command);
        if (directions.matches()) {
            String destination = directions.group(1).trim();
            if (destination.isEmpty()) { reply.accept("Please say the destination."); return true; }
            Uri uri = Uri.parse("google.navigation:q=" + Uri.encode(destination));
            Intent intent = new Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps");
            try {
                if (intent.resolveActivity(activity.getPackageManager()) == null) {
                    intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(destination)));
                }
                activity.startActivity(intent);
                reply.accept("Opening directions to " + destination + ". Review the route before starting navigation.");
            } catch (Exception e) { reply.accept("Could not open directions. Check whether Maps is available."); }
            return true;
        }
        return false;
    }

    private static void openWeb(Activity activity, String url, String success, String failure, Consumer<String> reply) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            reply.accept(success);
        } catch (Exception e) { reply.accept(failure); }
    }
}
