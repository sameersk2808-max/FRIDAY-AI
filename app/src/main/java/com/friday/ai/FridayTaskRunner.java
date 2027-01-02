package com.friday.ai;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Sequential runner for explicit user-requested command chains. */
final class FridayTaskRunner {
 private FridayTaskRunner(){}
 static boolean handle(Context context,String command,Consumer<String> reply){
  if(command==null)return false;
  String[] raw=command.trim().split("(?i)\\s+then\\s+");
  if(raw.length<2)return false;
  if(raw.length>8){reply.accept("Task chain is too long; maximum is 8 steps.");return true;}
  List<String> steps=new ArrayList<>();
  for(String s:raw){String v=s.trim();if(v.isEmpty()){reply.accept("Empty step found; task cancelled.");return true;}steps.add(v);}
  Handler h=new Handler(Looper.getMainLooper());
  StringBuilder report=new StringBuilder("Running ").append(steps.size()).append(" steps.\n");
  final int[] index={0};
  Runnable[] next=new Runnable[1];
  next[0]=()->{
   if(index[0]>=steps.size()){reply.accept(report.append("Task chain finished. Check each step status above.").toString());return;}
   String step=steps.get(index[0]++);
   report.append(index[0]).append(". ").append(step).append(": ");
   Consumer<String> result=message->{
    report.append(message==null?"No result":message).append("\n");
    h.postDelayed(next[0],650);
   };
   String low=step.toLowerCase(Locale.ROOT);
   boolean accepted=false;
   if(low.matches("^open .+ and search(?: for)? .+$")){
    accepted=FridayAccess.executeRankedSearch(context,step,result);
   }
   if(!accepted)accepted=FridayPhase3.handle(context,step,result);
   if(!accepted)accepted=FridayScreen.route(step,result);
   if(!accepted){report.append("Unsupported step; skipped.\n");h.postDelayed(next[0],250);}
  };
  next[0].run();
  return true;
 }
}
