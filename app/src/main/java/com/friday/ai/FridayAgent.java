package com.friday.ai;
import android.content.Context;
import java.util.Locale;
import java.util.function.Consumer;
/** Shared command planning entry point. Execution remains permission-gated. */
public final class FridayAgent {
 private FridayAgent(){}
 private static long planGeneration=0;
 private static boolean planning=false;
 private static boolean paused=false;
 private static Runnable deferredPlan=null;
 public static boolean handle(Context ctx,String command,Consumer<String> reply){
  if(command==null||command.trim().isEmpty())return false;
  String q=command.trim().toLowerCase(Locale.ROOT);
  if(q.matches("pause|pause agent")){paused=true;reply.accept("Agent paused.");return true;}
  if(q.matches("resume|resume agent")){paused=false;Runnable pending=deferredPlan;deferredPlan=null;if(pending!=null)pending.run();reply.accept("Agent resumed.");return true;}
  if(q.matches("agent status|agent planning status")){reply.accept(paused?(deferredPlan!=null?"Agent paused; plan ready.":"Agent paused."):planning?"Agent is planning. Say cancel agent to stop the pending plan.":"Agent is idle. No pending plan.");return true;}
  if(q.matches("stop|cancel|stop agent|cancel agent")){
   if(planning||deferredPlan!=null||paused){planGeneration++;planning=false;deferredPlan=null;paused=false;reply.accept("Pending plan cancelled. Already started actions cannot be undone.");return true;}
   if(q.contains("agent")){reply.accept("No pending agent plan.");return true;}
  }
  if(FridayCommands.handle(ctx,command,reply))return true;
  if(q.startsWith("agent ")){plan(ctx,command.substring(6).trim(),reply);return true;}
  if(q.matches("scroll up|scroll down|back|go back|home|go home|open notifications|show notifications|open quick settings|show quick settings|open recent apps|show recent apps")){
   FridayAccess service=FridayAccess.active;
   if(service==null)reply.accept("Enable FRIDAY accessibility first.");
   else if(!service.control(q))reply.accept("Could not perform "+q);
   return true;
  }
  return FridayAccess.executeRankedSearch(ctx,command,reply);
 }
 private static void plan(Context ctx,String request,Consumer<String> reply){
  if(request.isEmpty()){reply.accept("Say what you want the agent to do.");return;}
  MainActivity activity=MainActivity.current;
  if(activity==null){reply.accept("Open FRIDAY to connect Gemini planning.");return;}
  String key=activity.getPreferences(0).getString("gemini_key","");
  if(key.isEmpty()){reply.accept("Connect Gemini in FRIDAY settings first.");return;}
  if(planning||deferredPlan!=null)reply.accept("Replacing the previous pending plan.");
  deferredPlan=null;
  final long generation=++planGeneration;
  planning=true;
  reply.accept("Planning… Say cancel agent to cancel.");
  android.os.Handler timeoutHandler=new android.os.Handler(android.os.Looper.getMainLooper());
  timeoutHandler.postDelayed(()->{
   if(planning&&generation==planGeneration){planning=false;planGeneration++;reply.accept("Agent planning timed out. No action taken. Please try again.");}
  },45000);
  new Thread(()->{
   String planned=null;
   try{
    java.net.URL url=new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent");
    javax.net.ssl.HttpsURLConnection c=(javax.net.ssl.HttpsURLConnection)url.openConnection();
    c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("x-goog-api-key",key);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setDoOutput(true);
    String instruction="Convert the user request to ONE command: open [youtube|chrome|spotify|play store|maps] and search [query] and open first result, or second result, or third result. Only these five apps and ranks. Return plain command only. No other actions. User request: "+request;
    org.json.JSONObject body=new org.json.JSONObject().put("contents",new org.json.JSONArray().put(new org.json.JSONObject().put("parts",new org.json.JSONArray().put(new org.json.JSONObject().put("text",instruction)))));
    try(java.io.OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
    if(c.getResponseCode()==200){try(java.io.InputStream in=c.getInputStream()){java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream();byte[] chunk=new byte[4096];int n;while((n=in.read(chunk))!=-1)buf.write(chunk,0,n);String raw=buf.toString("UTF-8");planned=new org.json.JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim();}}
    c.disconnect();
   }catch(Exception ignored){}
   final String result=planned;
   new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
    if(generation!=planGeneration)return;
    if(MainActivity.current!=activity){planning=false;deferredPlan=null;reply.accept("FRIDAY session changed. Plan discarded.");return;}
    planning=false;
    if(result==null||result.length()>500||(result.contains("\n")||result.contains("\r"))||!result.toLowerCase(Locale.ROOT).matches("open (youtube|chrome|spotify|play store|maps) and search .+ and open (first|second|third) result")){
     reply.accept("Gemini could not produce a supported safe plan. No action taken.");return;
    }
    Runnable execute=()->{if(generation!=planGeneration)return;if(!FridayAccess.executeRankedSearch(ctx,result,reply))reply.accept("Plan not supported. No action taken.");};
    if(paused){deferredPlan=execute;reply.accept("Plan ready. Say resume agent to continue.");}else execute.run();
   });
  }).start();
 }
}
