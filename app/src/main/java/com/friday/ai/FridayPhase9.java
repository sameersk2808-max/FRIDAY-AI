package com.friday.ai;

import android.app.Activity;
import android.content.Intent;
import java.util.Locale;
import java.util.function.Consumer;

/** Phase 9: developer diagnostics and user-controlled local activity-log export. */
final class FridayPhase9 {
 private FridayPhase9(){}
 static boolean route(Activity activity,String raw,Consumer<String> reply){
  if(raw==null)return false;
  String q=raw.trim().toLowerCase(Locale.ROOT).replaceAll("[.!?]+$","");
  if(q.matches("^(show|check) (friday )?(system info|app info|build info)$")){
   reply.accept(FridayDeveloperMode.report(activity));return true;
  }
  if(q.matches("^(show|read|view) (friday )?(activity logs|recent logs|developer logs)$")){
   reply.accept(FridayDeveloperMode.logs(activity));return true;
  }
  if(q.matches("^(export|share) (friday )?(activity logs|developer logs)$")){
   String logs=FridayDeveloperMode.logs(activity);
   try{
    Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain")
      .putExtra(Intent.EXTRA_SUBJECT,"FRIDAY activity logs")
      .putExtra(Intent.EXTRA_TEXT,FridayDeveloperMode.report(activity)+"\n\nRecent activity:\n"+logs);
    activity.startActivity(Intent.createChooser(send,"Share FRIDAY diagnostics"));
    reply.accept("Android share sheet opened. Review the diagnostic text before sharing."); 
   }catch(Exception e){reply.accept("Could not open the Android share sheet.");}
   return true;
  }
  if(q.matches("^(open|show) (friday )?(diagnostics|developer dashboard)$")){
   ((MainActivity)activity).openDeveloperTools();reply.accept("Opening FRIDAY diagnostics.");return true;
  }
  return false;
 }
}