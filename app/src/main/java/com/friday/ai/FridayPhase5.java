package com.friday.ai;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import java.util.Locale;
import java.util.function.Consumer;

/** Phase 5: normal-language task routing, Chrome image search, and explicit image URL downloads. */
final class FridayPhase5 {
 private FridayPhase5() {}

 static boolean handle(Context context, String raw, Consumer<String> reply) {
  if (raw == null) return false;
  String q = raw.trim().replaceAll("\\s+", " ");
  String low = q.toLowerCase(Locale.ROOT);

  java.util.regex.Matcher imageSearch = java.util.regex.Pattern.compile(
   "(?i)^(?:open\\s+)?(?:chrome\\s+and\\s+)?(?:search|find)\\s+(?:for\\s+)?(.+?)\\s+(?:images?|photos?)$"
  ).matcher(q);
  if (imageSearch.matches()) {
   String term = imageSearch.group(1).trim();
   if (term.isEmpty()) { reply.accept("Tell me what images to search for."); return true; }
   Uri uri = Uri.parse("https://www.google.com/search?tbm=isch&q=" + Uri.encode(term));
   try {
    context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
      .setPackage("com.android.chrome").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
    reply.accept("Opened Google Images in Chrome for: " + term +
      ". Choose an image and use Chrome's Download image option. FRIDAY cannot reliably identify and download an arbitrary image result from every Chrome page yet.");
   } catch (Exception e) {
    try {
     context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
       .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
     reply.accept("Opened image search in your default browser. Choose an image and download it there.");
    } catch (Exception ignored) { reply.accept("Could not open image search."); }
   }
   return true;
  }

  java.util.regex.Matcher download = java.util.regex.Pattern.compile(
   "(?i)^(?:download|save)\\s+(?:this\\s+)?image\\s+(https://\\S+)$"
  ).matcher(q);
  if (download.matches()) {
   String link = download.group(1).replaceAll("[),.]+$", "");
   try {
    Uri uri = Uri.parse(link);
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
     reply.accept("Only a valid HTTPS image URL can be downloaded.");
     return true;
    }
    DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
    if (manager == null) { reply.accept("Android Download Manager is unavailable."); return true; }
    DownloadManager.Request request = new DownloadManager.Request(uri)
      .setTitle("FRIDAY image")
      .setDescription("Saving image to Pictures/FRIDAY")
      .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
      .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "FRIDAY/friday_image_" +
        System.currentTimeMillis() + extension(uri.getLastPathSegment()));
    manager.enqueue(request);
    reply.accept("Download queued. Android will save the file under Pictures/FRIDAY and show its download notification.");
   } catch (IllegalArgumentException e) {
    reply.accept("That image URL is invalid.");
   } catch (Exception e) {
    reply.accept("Could not start the image download. Check the URL and Android Download Manager.");
   }
   return true;
  }

  // Only send compound requests to the planner. Ordinary chat remains ordinary chat.
  boolean compound = low.matches(".*\\b(then|after that|and then|next)\\b.*") ||
    (low.matches(".*\\b(open|launch|search|find|scroll|go|switch)\\b.*") &&
     low.matches(".*\\b(and|after)\\b.*") && low.length() > 35);
  if (compound) {
   FridayAgentBrain.plan(context, q, reply);
   return true;
  }
  return false;
 }

 private static String extension(String name) {
  if (name == null) return ".jpg";
  String lower = name.toLowerCase(Locale.ROOT);
  for (String ext : new String[]{".jpg", ".jpeg", ".png", ".webp", ".gif"}) {
   if (lower.endsWith(ext)) return ext;
  }
  return ".jpg";
 }
}
