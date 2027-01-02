package com.friday.ai;

import android.app.WallpaperManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import java.io.InputStream;
import java.util.Locale;
import java.util.function.Consumer;

final class FridayWallpaper {
    private FridayWallpaper() {}

    static boolean handle(Context context, String raw, Consumer<String> reply) {
        if (raw == null) return false;
        String command = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (!command.matches("set (the )?latest downloaded image as (my )?lock screen wallpaper|set lock screen wallpaper to latest downloaded image")) return false;
        if (Build.VERSION.SDK_INT < 24) {
            reply.accept("Lock-screen-only wallpaper is not supported by this Android version.");
            return true;
        }
        String saved = context.getSharedPreferences("friday_agent", Context.MODE_PRIVATE)
                .getString("latest_verified_image_uri", "");
        if (saved == null || saved.trim().isEmpty()) {
            reply.accept("No verified FRIDAY image download was found. Download an image first.");
            return true;
        }
        InputStream input = null;
        try {
            input = context.getContentResolver().openInputStream(Uri.parse(saved));
            if (input == null) {
                reply.accept("The downloaded image is no longer accessible. Download it again.");
                return true;
            }
            WallpaperManager.getInstance(context).setStream(input, null, true, WallpaperManager.FLAG_LOCK);
            reply.accept("Android accepted the image for the lock-screen wallpaper. Check your lock screen to confirm it.");
        } catch (SecurityException e) {
            reply.accept("Android denied wallpaper access. Check FRIDAY's permissions and try again.");
        } catch (Exception e) {
            reply.accept("Could not set the lock-screen wallpaper from the latest verified image.");
        } finally {
            if (input != null) try { input.close(); } catch (Exception ignored) {}
        }
        return true;
    }
}
