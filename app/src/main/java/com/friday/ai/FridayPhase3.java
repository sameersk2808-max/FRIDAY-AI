package com.friday.ai;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.provider.Settings;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Phase 3 deterministic phone-control commands. Android permissions remain user-controlled. */
final class FridayPhase3 {
 private FridayPhase3(){}
 static boolean handle(Context ctx,String command,Consumer<String> reply){
  if(command==null)return false;
  String q=command.trim().replaceAll("\\s+"," ");
  String lower=q.toLowerCase(Locale.ROOT);

  // Android does not expose a supported third-party API to force-stop another app or silently toggle Wi-Fi/Bluetooth.
  java.util.regex.Matcher forceStop=java.util.regex.Pattern.compile("(?i)^(?:force stop|force-stop|stop app) (.+)$").matcher(q);
  if(forceStop.matches()){
   String requested=forceStop.group(1).trim();
   android.content.pm.PackageManager pm=ctx.getPackageManager();
   Intent probe=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
   List<android.content.pm.ResolveInfo> apps=pm.queryIntentActivities(probe,0);
   List<android.content.pm.ResolveInfo> matches=new ArrayList<>();
   for(android.content.pm.ResolveInfo item:apps)if(normalize(String.valueOf(item.loadLabel(pm))).equals(normalize(requested)))matches.add(item);
   if(matches.size()!=1){reply.accept(matches.isEmpty()?"Installed app not found: "+requested:"App name is ambiguous; no settings opened.");return true;}
   String pkg=matches.get(0).activityInfo.packageName;
   try{ctx.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Opened "+requested+" app info. Android blocks third-party force-stop; tap Force stop on this system page to finish.");}
   catch(Exception e){reply.accept("Could not open app info for "+requested+".");}
   return true;
  }
  if(lower.matches("^(turn on|turn off|enable|disable) (wi ?fi|bluetooth)$")){
   String kind=lower.endsWith("bluetooth")?"Bluetooth":"Wi-Fi";
   FridayAccess a=FridayAccess.active;
   if(a!=null&&a.control("open quick settings"))reply.accept(kind+" Quick Settings opened. Tap its tile to change the state; Android blocks silent direct toggling for ordinary apps.");
   else try{ctx.startActivity(new Intent(kind.equals("Wi-Fi")?Settings.ACTION_WIFI_SETTINGS:Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept(kind+" settings opened. Confirm the change there; direct silent toggle is restricted by Android.");}
   catch(Exception e){reply.accept("Could not open "+kind+" controls.");}
   return true;
  }
  if(lower.matches("^(switch app|switch apps|show recent apps|open recent apps|recent apps)$")){
   FridayAccess a=FridayAccess.active;
   if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}
   boolean ok=a.control("open recent apps");
   reply.accept(ok?"Recent apps opened. Choose the app to switch to.":"Android rejected app switching.");
   return true;
  }
  java.util.regex.Matcher close=java.util.regex.Pattern.compile("(?i)^(?:close|exit) (.+)$").matcher(q);
  if(close.matches()){
   FridayAccess a=FridayAccess.active;
   if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}
   AccessibilityNodeInfo root=a.getRootInActiveWindow();
   if(root==null||root.getPackageName()==null){reply.accept("No active app screen found.");return true;}
   String requested=close.group(1).trim();
   android.content.pm.PackageManager pm=ctx.getPackageManager();
   String current=String.valueOf(root.getPackageName());
   try{
    android.content.pm.ApplicationInfo info=pm.getApplicationInfo(current,0);
    String label=String.valueOf(pm.getApplicationLabel(info));
    if(!label.equalsIgnoreCase(requested)&&!current.equalsIgnoreCase(requested)){
     reply.accept("The requested app is not currently in front; no action taken.");return true;
    }
   }catch(Exception e){reply.accept("Could not identify the current app.");return true;}
   boolean ok=a.control("go back");
   reply.accept(ok?"Back action sent. Android does not allow FRIDAY to force-stop another app; use the app's own exit control if needed.":"Android rejected Back.");
   return true;
  }
  java.util.regex.Matcher launch=java.util.regex.Pattern.compile("(?i)^(?:open|launch|start|switch to) (.+)$").matcher(q);
  if(launch.matches()&&!lower.contains(" and search ")&&!lower.contains(" search ")&&!lower.startsWith("open settings")&&!lower.startsWith("open recent apps")){
   String name=launch.group(1).trim();
   if(name.isEmpty())return false;
   if(name.matches("(?i)^(youtube|chrome|google|spotify|play store|maps)$"))return launchByName(ctx,name,reply);
   return launchByName(ctx,name,reply);
  }
  java.util.regex.Matcher search=java.util.regex.Pattern.compile("(?i)^(?:search|find) (.+) (?:in|on) (youtube|chrome|google|play store|maps)$").matcher(q);
  if(search.matches()){
   String app=search.group(2).equalsIgnoreCase("google")?"chrome":search.group(2).toLowerCase(Locale.ROOT);
   return FridayAccess.executeRankedSearch(ctx,"open "+app+" and search "+search.group(1),reply);
  }
  java.util.regex.Matcher type=java.util.regex.Pattern.compile("(?i)^(?:type|enter text|write) (.+)$").matcher(q);
  if(type.matches()){
   FridayAccess a=FridayAccess.active;
   if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}
   AccessibilityNodeInfo root=a.getRootInActiveWindow();
   AccessibilityNodeInfo field=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
   if(field==null||!field.isEditable()) {
    List<AccessibilityNodeInfo> nodes=new ArrayList<>();collect(root,nodes,0);
    List<AccessibilityNodeInfo> fields=new ArrayList<>();
    for(AccessibilityNodeInfo n:nodes)if(n.isVisibleToUser()&&n.isEnabled()&&n.isEditable())fields.add(n);
    if(fields.size()==1)field=fields.get(0);
    else {reply.accept("Editable field is not uniquely identified; no text entered.");return true;}
   }
   if(!field.getActionList().stream().anyMatch(x->x.getId()==AccessibilityNodeInfo.ACTION_SET_TEXT)){
    reply.accept("This field does not allow accessibility text entry.");return true;
   }
   android.os.Bundle args=new android.os.Bundle();
   args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,type.group(1));
   boolean ok=field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
   reply.accept(ok?"Text entered. Review it before submitting.":"Text entry was rejected.");
   return true;
  }
  if(lower.matches("^(volume up|increase volume|turn volume up|volume down|decrease volume|turn volume down|mute volume|unmute volume)$")){
   AudioManager audio=(AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
   if(audio==null){reply.accept("Volume control unavailable.");return true;}
   if(lower.contains("mute")){audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,lower.startsWith("mute")?AudioManager.ADJUST_MUTE:AudioManager.ADJUST_UNMUTE,0);reply.accept(lower.startsWith("mute")?"Media volume muted.":"Media volume unmuted.");}
   else {audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,lower.contains("up")?AudioManager.ADJUST_RAISE:AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);reply.accept("Media volume adjustment requested.");}
   return true;
  }
  if(lower.matches("^(open )?(wi ?fi|bluetooth|brightness|display) settings$")){
   String action=lower.contains("wi")?Settings.ACTION_WIFI_SETTINGS:lower.contains("bluetooth")?Settings.ACTION_BLUETOOTH_SETTINGS:Settings.ACTION_DISPLAY_SETTINGS;
   try{ctx.startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Opened "+(lower.contains("wi")?"Wi-Fi":lower.contains("bluetooth")?"Bluetooth":"display")+" settings. Android requires you to confirm changes there.");}
   catch(Exception e){reply.accept("Could not open that Android settings page.");}
   return true;
  }
  if(lower.matches("^(go back|back|go home|home|scroll up|scroll down|tap .+|click .+)$"))return FridayScreen.route(q,reply);
  return false;
 }
 private static boolean launchByName(Context ctx,String name,Consumer<String> reply){
  android.content.pm.PackageManager pm=ctx.getPackageManager();
  Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
  List<android.content.pm.ResolveInfo> apps=pm.queryIntentActivities(query,0);
  String wanted=normalize(name);List<android.content.pm.ResolveInfo> matches=new ArrayList<>();
  for(android.content.pm.ResolveInfo item:apps){
   String label=normalize(String.valueOf(item.loadLabel(pm)));
   if(label.equals(wanted))matches.add(item);
  }
  if(matches.size()!=1){reply.accept(matches.isEmpty()?"Installed app not found: "+name:"More than one app matches "+name+"; no app opened.");return true;}
  android.content.pm.ActivityInfo info=matches.get(0).activityInfo;
  Intent i=pm.getLaunchIntentForPackage(info.packageName);
  if(i==null){i=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(info.packageName,info.name);}
  try{ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Opening "+String.valueOf(matches.get(0).loadLabel(pm))+".");}
  catch(Exception e){reply.accept("Could not open "+name+".");}
  return true;
 }
 private static String normalize(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
 private static void collect(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth){
  if(n==null||depth>30||out.size()>400)return;out.add(n);
  for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);
 }
}
