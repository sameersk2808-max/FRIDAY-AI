package com.friday.ai;

import android.app.Activity;
import android.provider.AlarmClock;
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

        if (FridayProactiveIntuition.route(activity, command, reply)) return true;

        Matcher alarm = Pattern.compile("(?i)^(?:set|create) (?:an? )?alarm (?:at )?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$").matcher(command);
        if (alarm.matches()) {
            int hour = Integer.parseInt(alarm.group(1));
            int minute = alarm.group(2) == null ? 0 : Integer.parseInt(alarm.group(2));
            String meridiem = alarm.group(3);
            if (minute > 59 || (meridiem == null ? (hour < 0 || hour > 23) : (hour < 1 || hour > 12))) {
                reply.accept("Please give a valid alarm time, for example 5 PM, 17:00, or 5:30 PM.");
                return true;
            }
            if (meridiem != null) {
                if (hour == 12) hour = 0;
                if (meridiem.equalsIgnoreCase("pm")) hour += 12;
            }
            try {
                Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, hour)
                        .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, "FRIDAY alarm")
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
                // Package visibility can make resolveActivity return null even when
                // Android has a default Clock handler. Start the public alarm intent
                // directly and let Android report a genuine ActivityNotFoundException.
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(intent);
                reply.accept("Android Clock opened with the alarm time. Review it and tap Save to confirm.");
            } catch (android.content.ActivityNotFoundException e) { reply.accept("No compatible Clock app is available to set the alarm."); }
            catch (Exception e) { reply.accept("Could not open the Clock alarm form: " + e.getClass().getSimpleName()); }
            return true;
        }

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
