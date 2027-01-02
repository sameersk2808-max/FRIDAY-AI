package com.friday.ai;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Phase 6: persistent user-approved task queue and universal accessibility controls.
 * Android may stop background work; queued items are persisted and can resume when FRIDAY is reopened.
 */
final class FridayPhase6 {
 private static final String PREF="friday_phase6", KEY="queue";
 private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static boolean running=false, paused=false;
 private static int generation=0;
 private FridayPhase6(){}

 static boolean handle(Context c,String raw,Consumer<String> reply){
  if(raw==null)return false;
  String q=raw.trim().replaceAll("\\s+"," ");
  String low=q.toLowerCase(Locale.ROOT);
  if(low.matches("^(battery status|check battery)$")){android.os.BatteryManager bm=(android.os.BatteryManager)c.getSystemService(Context.BATTERY_SERVICE);int level=bm==null?-1:bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);android.os.PowerManager pm=(android.os.PowerManager)c.getSystemService(Context.POWER_SERVICE);boolean saver=android.os.Build.VERSION.SDK_INT>=21&&pm!=null&&pm.isPowerSaveMode();reply.accept("Battery: "+(level<0?"unavailable":level+"%")+"; Battery Saver: "+(saver?"on":"off")+".");return true;}
  if(low.matches("^(quiet notifications|pause notification reading)$")){c.getSharedPreferences("friday_notifications",0).edit().putBoolean("read_aloud",false).apply();reply.accept("Notification read-aloud paused. Notifications remain available in Android.");return true;}
  if(low.matches("^(resume notification reading|read notifications aloud)$")){c.getSharedPreferences("friday_notifications",0).edit().putBoolean("read_aloud",true).apply();reply.accept("Notification read-aloud resumed.");return true;}
  if(low.matches("^(pause|pause tasks|pause background tasks)$")){paused=true;savePaused(c,true);reply.accept("Background task queue paused.");return true;}
  if(low.matches("^(resume|resume tasks|resume background tasks)$")){paused=false;savePaused(c,false);start(c);reply.accept("Background task queue resumed.");return true;}
  if(low.matches("^(cancel tasks|cancel all tasks|clear task queue)$")){generation++;running=false;paused=false;saveQueue(c,new JSONArray());savePaused(c,false);c.stopService(new Intent(c,FridayBackgroundService.class));reply.accept("Pending FRIDAY tasks cancelled and queue cleared.");return true;}
  if(low.matches("^(task status|background task status|show task queue)$")){reply.accept(status(c));return true;}
  if(low.matches("^(retry failed tasks|retry failed)$")){reply.accept(retryFailed(c));start(c);return true;}
  java.util.regex.Matcher add=java.util.regex.Pattern.compile("(?i)^(?:queue task|add background task|run in background) (.+)$").matcher(q);
  if(add.matches()){String command=add.group(1).trim();if(command.isEmpty()){reply.accept("Task is empty.");return true;}enqueue(c,command);reply.accept("Task added to the persistent background queue. "+status(c));return true;}
  if(low.matches("^(tap|click) .+$")){String label=q.replaceFirst("(?i)^(tap|click)\\s+","");reply.accept(tap(label));return true;}
  if(low.matches("^scroll (up|down|left|right)$")){reply.accept(scroll(low.substring(7)));return true;}
  if(low.matches("^(go )?back$")){FridayAccess a=FridayAccess.active;reply.accept(a!=null&&a.control("go back")?"Back action sent.":"Accessibility service is unavailable.");return true;}
  if(low.matches("^(go )?home$")){FridayAccess a=FridayAccess.active;reply.accept(a!=null&&a.control("go home")?"Home action sent.":"Accessibility service is unavailable.");return true;}
  return false;
 }

 static void enqueue(Context c,String command){
  JSONArray a=readQueue(c);JSONObject item=new JSONObject();
  try{item.put("id",UUID.randomUUID().toString());item.put("command",command);item.put("state","pending");item.put("attempts",0);item.put("created",System.currentTimeMillis());a.put(item);}catch(Exception ignored){}
  saveQueue(c,a);start(c);
 }
 static void start(Context c){
  if(paused||readPaused(c)||running)return;
  try{Intent i=new Intent(c,FridayBackgroundService.class);if(Build.VERSION.SDK_INT>=26)c.startForegroundService(i);else c.startService(i);}catch(Exception e){/* persisted queue is recovered on next app open */}
 }
 static synchronized void runNext(Context c,Consumer<String> report){
  if(running||paused||readPaused(c))return;
  JSONArray a=readQueue(c);int idx=firstPending(a);
  if(idx<0){running=false;return;}
  running=true;JSONObject item=a.optJSONObject(idx);if(item==null){running=false;return;}
  String id=item.optString("id"),command=item.optString("command");
  try{item.put("state","running");item.put("attempts",item.optInt("attempts")+1);}catch(Exception ignored){}
  saveQueue(c,a);int token=++generation;
  Consumer<String> done=result->MAIN.post(()->{
   if(token!=generation)return;
   JSONArray latest=readQueue(c);int at=find(latest,id);if(at>=0){JSONObject current=latest.optJSONObject(at);try{current.put("state",isFailure(result)?"failed":"completed");current.put("result",result==null?"No result":result);current.put("finished",System.currentTimeMillis());}catch(Exception ignored){}saveQueue(c,latest);}
   running=false;
   if(report!=null)report.accept(result==null?"Task returned no result.":result);
   if(firstPending(readQueue(c))>=0&&!paused&&!readPaused(c))MAIN.postDelayed(()->runNext(c,report),700);
   else FridayBackgroundService.notifyQueueFinished(c);
  });
  boolean accepted=FridayTaskRunner.handle(c,command,done);
  if(!accepted)accepted=FridayPhase5.handle(c,command,done);
  if(!accepted)accepted=FridayAccess.executeRankedSearch(c,command,done);
  if(!accepted)accepted=FridayPhase3.handle(c,command,done);
  if(!accepted)accepted=FridayScreen.route(command,done);
  if(!accepted)done.accept("Unsupported background command; no action taken.");
  MAIN.postDelayed(()->{if(token==generation&&running){JSONArray latest=readQueue(c);int at=find(latest,id);if(at>=0){try{latest.getJSONObject(at).put("state","failed").put("result","No completion callback before timeout.");}catch(Exception ignored){}saveQueue(c,latest);}running=false;generation++;report.accept("Task timed out; later tasks remain queued.");if(firstPending(readQueue(c))>=0&&!paused&&!readPaused(c))MAIN.postDelayed(()->runNext(c,report),700);else FridayBackgroundService.notifyQueueFinished(c);}},30000);
 }
 static String status(Context c){
  JSONArray a=readQueue(c);int pending=0,complete=0,failed=0,active=0;StringBuilder out=new StringBuilder("FRIDAY background queue\n");
  for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;String s=o.optString("state");if("pending".equals(s))pending++;else if("completed".equals(s))complete++;else if("failed".equals(s))failed++;else if("running".equals(s))active++;out.append(i+1).append(". ").append(o.optString("command")).append(" — ").append(s).append("\n");}
  if(a.length()==0)out.append("No queued tasks.\n");
  out.append("Pending: ").append(pending).append("; running: ").append(active).append("; completed: ").append(complete).append("; failed: ").append(failed);
  if(paused||readPaused(c))out.append("; queue paused");
  return out.toString();
 }
 static void resumePending(Context c){paused=false;savePaused(c,false);if(hasPending(c))start(c);}
 static synchronized void recoverInterrupted(Context c){JSONArray a=readQueue(c);boolean changed=false;for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&"running".equals(o.optString("state"))){try{o.put("state","pending");changed=true;}catch(Exception ignored){}}}if(changed)saveQueue(c,a);}
 static boolean hasPending(Context c){return firstPending(readQueue(c))>=0;}
 static String retryFailed(Context c){JSONArray a=readQueue(c);int count=0;for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&"failed".equals(o.optString("state"))){try{o.put("state","pending").remove("result");count++;}catch(Exception ignored){}}}saveQueue(c,a);return count==0?"No failed tasks to retry.":count+" failed task(s) returned to the queue.";}
 private static String tap(String label){
  FridayAccess a=FridayAccess.active;if(a==null)return "Enable FRIDAY Accessibility first.";
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null)return "No active screen.";
  ArrayList<AccessibilityNodeInfo> nodes=new ArrayList<>();collect(root,nodes,0);ArrayList<AccessibilityNodeInfo> matches=new ArrayList<>();
  for(AccessibilityNodeInfo n:nodes){if(!n.isVisibleToUser()||!n.isEnabled())continue;String t=String.valueOf(n.getText()),d=String.valueOf(n.getContentDescription());if(label.equalsIgnoreCase(t.trim())||label.equalsIgnoreCase(d.trim())){AccessibilityNodeInfo target=n;for(int k=0;k<4&&target!=null&&!target.isClickable();k++)target=target.getParent();if(target!=null&&target.isClickable()&&!matches.contains(target))matches.add(target);}}
  if(matches.size()!=1)return matches.isEmpty()?"No visible control matched '"+label+"'.":"More than one control matched '"+label+"'; no tap performed.";
  return matches.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)?"Tapped the uniquely matched control '"+label+"'.":"Android rejected the tap.";
 }
 private static String scroll(String direction){
  FridayAccess a=FridayAccess.active;if(a==null)return "Enable FRIDAY Accessibility first.";
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null)return "No active screen.";
  ArrayList<AccessibilityNodeInfo> nodes=new ArrayList<>();collect(root,nodes,0);ArrayList<AccessibilityNodeInfo> matches=new ArrayList<>();
  int action=direction.equals("up")||direction.equals("left")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
  for(AccessibilityNodeInfo n:nodes)if(n.isVisibleToUser()&&n.isEnabled()&&n.isScrollable()&&n.getActionList().stream().anyMatch(x->x.getId()==action))matches.add(n);
  if(matches.size()!=1)return matches.isEmpty()?"No matching scrollable region found.":"Multiple scroll regions found; no scroll performed.";
  return matches.get(0).performAction(action)?"Scroll "+direction+" performed.":"Scroll action rejected.";
 }
 private static void collect(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30)return;out.add(n);for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);}
 private static boolean isFailure(String s){if(s==null)return true;String v=s.toLowerCase(Locale.ROOT);return v.contains("failed")||v.contains("could not")||v.contains("unsupported")||v.contains("no action taken")||v.contains("timed out")||v.contains("unavailable")||v.contains("not uniquely");}
 private static int firstPending(JSONArray a){for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&"pending".equals(o.optString("state")))return i;}return -1;}
 private static int find(JSONArray a,String id){for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&id.equals(o.optString("id")))return i;}return -1;}
 private static JSONArray readQueue(Context c){try{return new JSONArray(c.getSharedPreferences(PREF,0).getString(KEY,"[]"));}catch(Exception e){return new JSONArray();}}
 private static void saveQueue(Context c,JSONArray a){c.getSharedPreferences(PREF,0).edit().putString(KEY,a.toString()).apply();}
 private static boolean readPaused(Context c){return c.getSharedPreferences(PREF,0).getBoolean("paused",false);}
 private static void savePaused(Context c,boolean b){c.getSharedPreferences(PREF,0).edit().putBoolean("paused",b).apply();}
}
