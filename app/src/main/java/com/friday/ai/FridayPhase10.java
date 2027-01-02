package com.friday.ai;

import android.app.Activity;
import android.content.Context;
import android.os.BatteryManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;
import java.util.function.Consumer;

/** Phase 10: transparent runtime checks for features that need real-device verification. */
final class FridayPhase10 {
 private FridayPhase10() {}

 static boolean route(Activity activity, String raw, Consumer<String> reply) {
  if (raw == null) return false;
  String q = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[.!?]+$", "");
  if (q.matches("^(show|check) friday feature status$|^friday self check$|^run self check$")) {
   reply.accept(status(activity));
   return true;
  }
  if (q.matches("^(check|show) friday permissions$|^permission status$")) {
   reply.accept(permissions(activity));
   return true;
  }
  if (q.matches("^(verify|check) current screen$|^what app is open$")) {
   FridayAccess service = FridayAccess.active;
   if (service == null) {
    reply.accept("Screen verification unavailable: enable FRIDAY Accessibility in Android Settings.");
    return true;
   }
   AccessibilityNodeInfo root = service.getRootInActiveWindow();
   if (root == null || root.getPackageName() == null) {
    reply.accept("Screen verification unavailable: Android did not expose an active app window.");
    return true;
   }
   reply.accept("Active app package: " + root.getPackageName() +
     ". Accessibility tree nodes: " + countNodes(root, 0) +
     ". This confirms the visible app tree is readable; it does not prove a requested action succeeded.");
   return true;
  }
  return false;
 }

 private static String status(Activity a) {
  StringBuilder b = new StringBuilder("FRIDAY runtime self-check\n");
  b.append("Accessibility service: ").append(FridayAccess.active != null ? "available" : "not connected").append("\n");
  b.append("Manual microphone: ").append(FridayVoice.active ? "active" : "inactive").append("\n");
  b.append("Wake word setting: ").append(a.getSharedPreferences("friday_wake", Context.MODE_PRIVATE)
    .getBoolean("enabled", false) ? "enabled (Android may still restrict background service)" : "disabled").append("\n");
  b.append("Screen vision: ").append(FridayVision.active ? "active" : "inactive").append("\n");
  b.append("Floating overlay permission: ").append(Settings.canDrawOverlays(a) ? "granted" : "not granted").append("\n");
  b.append("Gemini key configured: ").append(!a.getPreferences(0).getString("gemini_key", "").trim().isEmpty() ? "yes" : "no").append("\n");
  BatteryManager bm = (BatteryManager) a.getSystemService(Context.BATTERY_SERVICE);
  int battery = bm == null ? -1 : bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
  b.append("Battery: ").append(battery < 0 ? "unavailable" : battery + "%").append("\n");
  b.append("Note: this is a local state check, not a full hardware or app-by-app test.");
  return b.toString();
 }

 private static String permissions(Activity a) {
  boolean mic = a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
    android.content.pm.PackageManager.PERMISSION_GRANTED;
  boolean notification = android.os.Build.VERSION.SDK_INT < 33 ||
    a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
    android.content.pm.PackageManager.PERMISSION_GRANTED;
  return "FRIDAY permission status\nMicrophone: " + (mic ? "granted" : "not granted") +
    "\nOverlay: " + (Settings.canDrawOverlays(a) ? "granted" : "not granted") +
    "\nNotifications: " + (notification ? "granted" : "not granted") +
    "\nAccessibility: " + (FridayAccess.active != null ? "connected" : "not connected") +
    "\nScreen capture: Android asks separately each time a capture session is started.";
 }

 private static int countNodes(AccessibilityNodeInfo node, int depth) {
  if (node == null || depth > 30) return 0;
  int count = 1;
  for (int i = 0; i < node.getChildCount() && count < 2000; i++)
   count += countNodes(node.getChild(i), depth + 1);
  return count;
 }
}
