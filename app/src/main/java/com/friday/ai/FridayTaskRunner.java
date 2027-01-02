package com.friday.ai;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Screen-aware sequential runner for explicit user-requested command chains.
 * It waits for the accessibility tree to settle between actions and reports
 * observed foreground-screen changes separately from action acknowledgements.
 */
final class FridayTaskRunner {
 private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static final int MAX_STEPS=8;
 private static final long SETTLE_TIMEOUT_MS=6500L;
 private FridayTaskRunner(){}

 static boolean handle(Context context,String command,Consumer<String> reply){
  if(command==null)return false;
  command=FridayPhase11.normalize(command);
  if(command.matches("(?i)^(?:open\\s+)?(youtube|chrome|google|spotify|play\\s*store|maps)\\s+(?:and\\s+)?(?:search|find)(?:\\s+(?:for|about))?\\s+.+?\\s+(?:and\\s+)?(?:open|play)\\s+(?:the\\s+)?(?:first|1st|second|2nd|third|3rd)\\s+(?:result|video|link|song|app|place)$"))return FridayAccess.executeRankedSearch(context,command,reply);
  String[] raw=command.trim().split("(?i)\\s+(?:and\\s+)?then\\s+|\\s+and\\s+(?=(?:set|copy|open|play|scroll|wait|share|put|navigate|launch)\\b)");
  if(raw.length<2)return false;
  if(raw.length>MAX_STEPS){reply.accept("Task chain is too long; maximum is "+MAX_STEPS+" steps.");return true;}
  List<String> steps=new ArrayList<>();
  for(String s:raw){String v=s.trim();if(v.isEmpty()){reply.accept("Empty step found; task cancelled.");return true;}steps.add(v);}
  StringBuilder report=new StringBuilder("Task started: ").append(steps.size()).append(" steps.\n");
  final int[] index={0};
  runNext(context,steps,index,report,reply);
  return true;
 }

 private static void runNext(Context context,List<String> steps,int[] index,StringBuilder report,Consumer<String> reply){
  if(index[0]>=steps.size()){
   reply.accept(report.append("Task sequence ended. Review the per-step screen observations above.").toString());
   return;
  }
  String step=steps.get(index[0]++);
  ScreenState before=screenState();
  report.append(index[0]).append(". ").append(step).append("\n   Before: ").append(before.summary()).append("\n");
  java.util.regex.Matcher wait=java.util.regex.Pattern.compile("(?i)^wait (\\d{1,2}) (seconds?|secs?|s)$").matcher(step);
  if(wait.matches()){
   int seconds=Math.max(1,Math.min(30,Integer.parseInt(wait.group(1))));
   report.append("   Waited ").append(seconds).append(" seconds.\n");
   MAIN.postDelayed(()->runNext(context,steps,index,report,reply),seconds*1000L);
   return;
  }
  final boolean[] callbackUsed={false};
  final int[] retryCount={0};
  Consumer<String> result=message->{
   if(callbackUsed[0])return;
   callbackUsed[0]=true;
   String response=message==null?"No response returned.":message.trim();
   report.append("   Action response: ").append(response).append("\n");
   if(isFailure(response)){
    if(retryCount[0] == 0 && safeToRetry(step)){
     retryCount[0]++;
     report.append("   First attempt failed. Retrying this safe app-launch command once.\\n");
     callbackUsed[0]=false;
     if(dispatchStep(context,step,resultRef.get()))return;
    }
    report.append("   Stopped: action failed after the allowed retry, or the command is not safe to repeat.\\n");
    reply.accept(report.toString());
    return;
   }
   MAIN.postDelayed(()->settleAndContinue(context,steps,index,report,reply,before,SystemClockNow()),900L);
  };
  boolean accepted=dispatchStep(context,step,result);
  if(!accepted){
   report.append("   Unsupported step; stopped without executing later steps.\n");
   reply.accept(report.toString());
  }else{
   // A routed command is expected to call its callback. Guard against a broken route.
   MAIN.postDelayed(()->{
    if(!callbackUsed[0]){
     callbackUsed[0]=true;
     report.append("   No action result received before timeout; sequence stopped.\n");
     reply.accept(report.toString());
    }
   },step.toLowerCase(Locale.ROOT).matches("(?i)^search images for .+ and download first image$")?105000L:12000L);
  }
 }

 private static boolean safeToRetry(String step){
  String value=step==null?"":step.trim().toLowerCase(Locale.ROOT);
  return value.matches("^open [a-z0-9 ._-]{1,60}(?: app)?$") && !value.contains("message") && !value.contains("call") && !value.contains("status") && !value.contains("story");
 }

 private static boolean dispatchStep(Context context,String step,Consumer<String> result){
  String low=step.toLowerCase(Locale.ROOT);
  boolean accepted=false;
  if(low.matches("^open .+ and search(?: for)? .+$")||low.matches("^search .+ in (youtube|chrome|google|play store|maps)$")) accepted=FridayAccess.executeRankedSearch(context,step,result);
  if(!accepted && MainActivity.current!=null)accepted=FridaySocial.route(MainActivity.current,step,result);
  if(!accepted && MainActivity.current!=null)accepted=FridayDailyTools.route(MainActivity.current,step,result);
  if(!accepted && MainActivity.current!=null)accepted=FridayLiveInfo.route(MainActivity.current,step,result);
  if(!accepted && MainActivity.current!=null)accepted=FridayMailTools.route(MainActivity.current,step,result);
  if(!accepted)accepted=FridayPhase8.handle(context,step,result);
  if(!accepted)accepted=FridayPhase6.handle(context,step,result);
  if(!accepted)accepted=FridayPhase5.handle(context,step,result);
  if(!accepted)accepted=FridayWallpaper.handle(context,step,result);
  if(!accepted)accepted=FridayPhase3.handle(context,step,result);
  if(!accepted)accepted=FridayScreen.route(step,result);
  return accepted;
 }
 private static long SystemClockNow(){return android.os.SystemClock.uptimeMillis();}

 private static void settleAndContinue(Context context,List<String> steps,int[] index,StringBuilder report,Consumer<String> reply,ScreenState before,long started){
  final String[] previous={null};
  final int[] stable={0};
  final long deadline=android.os.SystemClock.uptimeMillis()+SETTLE_TIMEOUT_MS;
  Runnable[] poll=new Runnable[1];
  poll[0]=()->{
   ScreenState now=screenState();
   String signature=now.packageName+"|"+now.signature;
   if(signature.equals(previous[0]))stable[0]++;else{previous[0]=signature;stable[0]=1;}
   if(stable[0]>=2||android.os.SystemClock.uptimeMillis()>=deadline){
    boolean changed=!before.sameScreen(now);
    report.append("   After: ").append(now.summary()).append("\n");
    report.append("   Screen tree: ").append(changed?"changed":"no observable change").append("; settle wait ")
      .append(android.os.SystemClock.uptimeMillis()-started).append(" ms.\n");
    String completedStep=steps.get(Math.max(0,index[0]-1)).toLowerCase(Locale.ROOT);
    boolean needsVisibleChange=completedStep.matches("^(open|launch|search|find) .+") ||
      completedStep.matches("^open .+ and search .+");
    if (completedStep.matches("^search images for .+ and download first image$")) needsVisibleChange=false;
    if(needsVisibleChange&&!changed){
     report.append("   Verification failed: expected a visible screen or accessibility-tree change. Later steps were not run.\n");
     reply.accept(report.toString());
     return;
    }
    runNext(context,steps,index,report,reply);
    return;
   }
   MAIN.postDelayed(poll[0],300L);
  };
  poll[0].run();
 }

 private static boolean isFailure(String response){
  String s=response.toLowerCase(Locale.ROOT);
  return s.contains("could not")||s.contains("failed")||s.contains("failure")||
   s.contains("rejected")||s.contains("cancelled")||s.contains("no action taken")||
   s.contains("unsupported")||s.contains("not uniquely identified")||
   s.contains("not verified")||s.contains("unavailable")||s.contains("no active app");
 }

 private static ScreenState screenState(){
  FridayAccess service=FridayAccess.active;
  if(service==null)return new ScreenState("accessibility-off","",false);
  AccessibilityNodeInfo root=service.getRootInActiveWindow();
  if(root==null)return new ScreenState("no-window","",false);
  String pkg=String.valueOf(root.getPackageName());
  String signature=FridayScreen.signature(root);
  return new ScreenState(pkg,signature,true);
 }

 private static final class ScreenState{
  final String packageName,signature;final boolean available;
  ScreenState(String p,String s,boolean a){packageName=p;signature=s;available=a;}
  boolean sameScreen(ScreenState other){return available==other.available&&packageName.equals(other.packageName)&&signature.equals(other.signature);}
  String summary(){return available?packageName+" (accessibility tree available)":packageName;}
 }
}
