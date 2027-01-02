package com.friday.ai;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.database.Cursor;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Phase 5: automatic planning, image search, and first-result image downloads. */
final class FridayPhase5 {
 private static final Handler MAIN = new Handler(Looper.getMainLooper());
 private static final long DOWNLOAD_TIMEOUT_MS = 90000L;
 private FridayPhase5() {}
 private static final String GOOGLE_IMAGES = "https://www.google.com/search?tbm=isch&q=";

 static boolean handle(Context context, String raw, Consumer<String> reply) {
  if (raw == null) return false;
  String q = raw.trim().replaceAll("\\s+", " ");
  String low = q.toLowerCase(Locale.ROOT);
  if (MainActivity.current != null && FridaySocial.route(MainActivity.current, q, reply)) return true;

  // Recognize a single natural Telugu-English request that combines image search,
  // download, and lock-screen wallpaper. Keep execution in the existing verified
  // task runner so the wallpaper step cannot start before the download callback.
  if (handleNaturalImageWallpaper(context, q, reply)) return true;

  // Explicit first-image download requests are handled before the browse-only image-search route.
  Matcher firstImage = Pattern.compile(
   "(?i)^(?:(?:open\\s+)?chrome\\s+and\\s+)?(?:search|find)\\s+(?:for\\s+)?(.+?)\\s+(?:and\\s+)?(?:download|save)\\s+(?:(?:the\\s+)?(?:first|1st)\\s+)?(?:image|photo)$"
  ).matcher(q);
  if (!firstImage.matches()) {
   firstImage = Pattern.compile(
    "(?i)^(?:open\\s+)?chrome\\s+(?:and\\s+)?search\\s+(?:for\\s+)?(.+?)\\s+(?:and\\s+)?(?:download|save)\\s+(?:the\\s+)?(?:first|1st)\\s+(?:image|photo)$"
   ).matcher(q);
  }
  if (firstImage.matches()) {
   String term = firstImage.group(1).trim();
   if (term.isEmpty()) { reply.accept("Tell me what image to search for."); return true; }
   final String searchTerm = term;
   Uri searchUri = Uri.parse(GOOGLE_IMAGES + Uri.encode(searchTerm));
   try {
    context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, searchUri)
      .setPackage("com.android.chrome").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   } catch (Exception chromeMissing) {
    try { context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, searchUri)
      .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
   }
   reply.accept("Opened Google Images in Chrome; FRIDAY is identifying and downloading the first direct image result for: " + searchTerm);
   new Thread(() -> {
    String imageUrl = findFirstImage(searchTerm);
    if (imageUrl == null) {
     reply.accept("Could not safely identify a direct image URL from the search results. No file was downloaded.");
     return;
    }
    enqueueImage(context, imageUrl, searchTerm, reply);
   }, "Friday-FirstImage").start();
   return true;
  }

  Matcher plannedImage = Pattern.compile(
   "(?i)^search images for (.+) and download first image$"
  ).matcher(q);
  if (plannedImage.matches()) {
   String term = plannedImage.group(1).trim();
   if (term.isEmpty()) { reply.accept("Tell me what image to search for."); return true; }
   Uri imageSearchUri = Uri.parse(GOOGLE_IMAGES + Uri.encode(term));
   try {
    context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, imageSearchUri)
      .setPackage("com.android.chrome").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   } catch (Exception chromeMissing) {
    try { context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, imageSearchUri)
      .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
   }
   new Thread(() -> {
    String imageUrl = findFirstImage(term);
    if (imageUrl == null) {
     reply.accept("Could not safely identify a direct image URL from the search results. No file was downloaded.");
    } else {
     enqueueImage(context, imageUrl, term, reply);
    }
   }, "Friday-PlannedImage").start();
   return true;
  }

  Matcher imageSearch = Pattern.compile(
   "(?i)^(?:open\\s+)?(?:chrome\\s+and\\s+)?(?:search|find)\\s+(?:for\\s+)?(.+?)\\s+(?:images?|photos?)$"
  ).matcher(q);
  if (imageSearch.matches()) {
   String term = imageSearch.group(1).trim();
   if (term.isEmpty()) { reply.accept("Tell me what images to search for."); return true; }
   Uri uri = Uri.parse(GOOGLE_IMAGES + Uri.encode(term));
   try {
    context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
      .setPackage("com.android.chrome").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
    reply.accept("Opened Google Images in Chrome for: " + term + ".");
   } catch (Exception e) {
    try {
     context.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
       .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
     reply.accept("Opened image search in your default browser.");
    } catch (Exception ignored) { reply.accept("Could not open image search."); }
   }
   return true;
  }

  Matcher download = Pattern.compile(
   "(?i)^(?:download|save)\\s+(?:this\\s+)?image\\s+(https://\\S+)$"
  ).matcher(q);
  if (download.matches()) {
   enqueueImage(context, download.group(1).replaceAll("[),.]+$", ""), "FRIDAY image", reply);
   return true;
  }

  // Natural compound requests can be planned without requiring an "Agent" prefix.
  // Auto-plan clearly compound natural-language commands even when they are short.
  // Examples: "open chrome and search cats", "open youtube and search Devara".
  boolean appAndSearch = low.matches("^(?:please\\s+)?(?:open|launch)\\s+(?:chrome|youtube|google|spotify|play store|maps)\\s+and\\s+search(?:\\s+for)?\\s+.{1,180}$");
  boolean compound = appAndSearch ||
    low.matches(".*\\b(then|after that|and then|next)\\b.*") ||
    (low.matches(".*\\b(open|launch|search|find|scroll|go|switch)\\b.*") &&
     low.matches(".*\\b(and|after)\\b.*") && low.length() > 28);
  if (compound) {
   FridayAgentBrain.plan(context, q, reply);
   return true;
  }
  return false;
 }


 private static boolean handleNaturalImageWallpaper(Context context, String command, Consumer<String> reply) {
  String low = command.toLowerCase(Locale.ROOT);
  boolean wantsWallpaper = low.contains("wallpaper") || low.contains("lock screen") || low.contains("lock-screen");
  boolean wantsDownload = low.contains("download") || low.contains("save");
  boolean wantsImage = low.contains("image") || low.contains("photo") || low.contains("images");
  if (!wantsWallpaper || !wantsDownload || !wantsImage) return false;

  String term = null;
  Matcher afterSearch = Pattern.compile(
    "(?is).*?\\b(?:search|find)\\s+(?:for\\s+)?(?:images?\\s+for\\s+)?([\\p{L}\\p{N}][\\p{L}\\p{N} _-]{0,80}?)(?=\\s+(?:(?:and\\s+)?(?:download|save|set|put|make)\\b|(?:in\\s+)?images?\\b)|images?లోకి|[.!?,]|$).*"
  ).matcher(command);
  if (afterSearch.matches()) term = afterSearch.group(1).trim();

  // Also accept natural word order such as "Chrome open చేసి butter search చెయ్యి".
  if (term == null || term.isEmpty()) {
   Matcher beforeSearch = Pattern.compile(
    "(?is).*?([\\p{L}\\p{N}][\\p{L}\\p{N}_-]{0,60})\\s+search\\b.*"
   ).matcher(command);
   if (beforeSearch.matches()) term = beforeSearch.group(1).trim();
  }
  if (term != null) term = term
    .replaceAll("(?i)\\s+(?:and\\s+)?(?:download|save|set|put|make)\\b.*$", "")
    .replaceAll("(?i)\\s+(?:and\\s+)?go(?:\\s+to)?$", "").trim();

  if (term == null || term.isEmpty()) {
   reply.accept("Image-and-wallpaper task detected, but I could not identify the image search term. Please say the image name.");
   return true;
  }
  term = term.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
  if (term.isEmpty()) {
   reply.accept("I could not identify the image search term. No action was taken.");
   return true;
  }
  String chain = "open chrome then search images for " + term +
    " and download first image then set latest downloaded image as lock screen wallpaper";
  return FridayTaskRunner.handle(context, chain, reply);
 }

 private static String findFirstImage(String term) {
  HttpURLConnection c = null;
  try {
   URL url = new URL(GOOGLE_IMAGES + Uri.encode(term));
   c = (HttpURLConnection) url.openConnection();
   c.setRequestMethod("GET");
   c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36");
   c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
   c.setConnectTimeout(10000);
   c.setReadTimeout(15000);
   if (c.getResponseCode() != 200) return null;
   ByteArrayOutputStream out = new ByteArrayOutputStream();
   try (InputStream in = c.getInputStream()) {
    byte[] buffer = new byte[8192]; int n; int total = 0;
    while ((n = in.read(buffer)) != -1 && total < 3_000_000) { out.write(buffer, 0, n); total += n; }
   }
   String html = out.toString("UTF-8");
   // Google Images commonly embeds the original image URL in an imgurl parameter.
   Matcher m = Pattern.compile("imgurl=(https?%3A%2F%2F[^&\\\"\\\\]+)", Pattern.CASE_INSENSITIVE).matcher(html);
   while (m.find()) {
    String candidate = URLDecoder.decode(m.group(1), "UTF-8").replace("\\\\u003d", "=").replace("\\\\u0026", "&");
    if (isSafeHttps(candidate) && isImageResponse(candidate)) return candidate;
   }
   // Some result payloads contain the original URL as an escaped JSON "ou" value.
   m = Pattern.compile("\\\"ou\\\"\\s*:\\s*\\\"(https?://[^\\\"]+)\\\"").matcher(html);
   while (m.find()) {
    String candidate = m.group(1).replace("\\\\u003d", "=").replace("\\\\u0026", "&").replace("\\\\/", "/");
    if (isSafeHttps(candidate) && isImageResponse(candidate)) return candidate;
   }
  } catch (Exception ignored) {
  } finally { if (c != null) c.disconnect(); }
  return null;
 }

 private static boolean isSafeHttps(String value) {
  try {
   Uri u = Uri.parse(value);
   String host = u.getHost();
   return "https".equalsIgnoreCase(u.getScheme()) && host != null &&
     !host.equalsIgnoreCase("localhost") && !host.endsWith(".local") &&
     !host.matches("(?i)\\d{1,3}(\\.\\d{1,3}){3}");
  } catch (Exception e) { return false; }
 }

 private static boolean isImageResponse(String value) {
  HttpURLConnection c = null;
  try {
   c = (HttpURLConnection) new URL(value).openConnection();
   c.setRequestMethod("HEAD");
   c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36");
   c.setConnectTimeout(7000); c.setReadTimeout(7000);
   int code = c.getResponseCode();
   String type = c.getContentType();
   return code >= 200 && code < 400 && type != null && type.toLowerCase(Locale.ROOT).startsWith("image/");
  } catch (Exception e) { return false; }
  finally { if (c != null) c.disconnect(); }
 }

 private static void enqueueImage(Context context, String link, String title, Consumer<String> reply) {
  try {
   if (!isSafeHttps(link)) { reply.accept("Only a valid public HTTPS image URL can be downloaded."); return; }
   DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
   if (manager == null) { reply.accept("Android Download Manager is unavailable."); return; }
   String ext = extension(Uri.parse(link).getLastPathSegment());
   String name = "friday_first_" + System.currentTimeMillis() + ext;
   DownloadManager.Request request = new DownloadManager.Request(Uri.parse(link))
     .setTitle("FRIDAY: " + title)
     .setDescription("Downloading first image result to Pictures/FRIDAY")
     .setMimeType("image/" + (ext.equals(".jpg") ? "jpeg" : ext.substring(1)))
     .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
     .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "FRIDAY/" + name);
   long downloadId = manager.enqueue(request);
   verifyDownload(context, manager, downloadId, title, SystemClock.uptimeMillis(), reply);
  } catch (Exception e) { reply.accept("Could not start the image download. The result may block direct downloads."); }
 }

 private static void verifyDownload(Context context, DownloadManager manager, long id, String title,
                                   long started, Consumer<String> reply) {
  MAIN.postDelayed(() -> {
   Cursor cursor = null;
   try {
    DownloadManager.Query query = new DownloadManager.Query().setFilterById(id);
    cursor = manager.query(query);
    if (cursor == null || !cursor.moveToFirst()) {
     reply.accept("Download verification failed: Android no longer reports this download.");
     return;
    }
    int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
    if (status == DownloadManager.STATUS_SUCCESSFUL) {
     String mime = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE));
     String local = cursor.getString(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
     long bytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
     if (mime == null || !mime.toLowerCase(Locale.ROOT).startsWith("image/") ||
         local == null || local.trim().isEmpty() || bytes <= 0) {
      reply.accept("Download finished, but image-file verification failed. Check Pictures/FRIDAY before using it.");
     } else {
      context.getSharedPreferences("friday_agent", Context.MODE_PRIVATE)
        .edit().putString("latest_verified_image_uri", local).apply();
      reply.accept("Verified: image downloaded successfully to Pictures/FRIDAY (" + bytes +
        " bytes).");
     }
     return;
    }
    if (status == DownloadManager.STATUS_FAILED) {
     int reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
     reply.accept("Image download failed. Android Download Manager reason code: " + reason + ".");
     return;
    }
   } catch (Exception e) {
    reply.accept("Could not verify the image download status.");
    return;
   } finally {
    if (cursor != null) cursor.close();
   }
   if (android.os.SystemClock.uptimeMillis() - started >= DOWNLOAD_TIMEOUT_MS) {
    reply.accept("Image download is still pending after 90 seconds. Check the Android download notification.");
   } else {
    verifyDownload(context, manager, id, title, started, reply);
   }
  }, 1000L);
 }

 private static String extension(String name) {
  if (name == null) return ".jpg";
  String lower = name.toLowerCase(Locale.ROOT);
  for (String ext : new String[]{".jpg", ".jpeg", ".png", ".webp", ".gif"}) if (lower.contains(ext)) return ext;
  return ".jpg";
 }
}
