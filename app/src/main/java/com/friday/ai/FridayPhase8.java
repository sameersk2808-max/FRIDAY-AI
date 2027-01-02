package com.friday.ai;

import android.content.Context;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Phase 8: local daily-life notes, schedule and next-task awareness. */
final class FridayPhase8 {
 private static final String PREF="friday_daily_life", KEY="notes";
 private FridayPhase8(){}

 static boolean handle(Context c,String raw,Consumer<String> reply){
  if(raw==null)return false;
  String q=raw.trim().replaceAll("\\s+"," ");
  String low=q.toLowerCase(Locale.ROOT);
  Matcher save=Pattern.compile("(?i)^(?:save|remember|add) (?:a )?note(?: that)? (.+)$").matcher(q);
  if(save.matches()){
   String note=save.group(1).trim();
   if(note.isEmpty()){reply.accept("Tell me the note text.");return true;}
   JSONArray a=read(c);try{a.put(new JSONObject().put("text",note).put("time",System.currentTimeMillis()));}catch(Exception ignored){}
   while(a.length()>100)a.remove(0);
   c.getSharedPreferences(PREF,0).edit().putString(KEY,a.toString()).apply();
   FridayDeveloperMode.record(c,"NOTE_SAVED",note);
   reply.accept("Saved your note on this device.");return true;
  }
  if(low.matches("^(show|list|read)( my)? notes$")){
   JSONArray a=read(c);if(a.length()==0){reply.accept("You have no saved notes.");return true;}
   StringBuilder b=new StringBuilder("Your saved notes:");
   for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null)b.append("\n").append(i+1).append(". ").append(o.optString("text"));}
   reply.accept(b.toString());return true;
  }
  if(low.matches("^(clear|delete all) notes$")){
   c.getSharedPreferences(PREF,0).edit().remove(KEY).apply();reply.accept("Saved notes cleared from this device.");return true;
  }
  if(low.matches("^(what is )?my (plan|schedule) for today$")||low.matches("^(show|read) today's plan$")){
   reply.accept(FridayDailyIntelligence.tasksSummary(c));return true;
  }
  if(low.matches("^(what is )?(my )?next task$|^(what should i do next|what's next)$")){
   reply.accept(nextTask(c));return true;
  }
  if(low.matches("^(daily life status|daily dashboard|my daily summary)$")){
   reply.accept("Daily summary\n"+FridayDailyIntelligence.tasksSummary(c)+"\nSaved notes: "+read(c).length());return true;
  }
  return false;
 }
 private static JSONArray read(Context c){try{return new JSONArray(c.getSharedPreferences(PREF,0).getString(KEY,"[]"));}catch(Exception e){return new JSONArray();}}
 private static String nextTask(Context c){
  try{JSONArray a=new JSONArray(FridayDailyIntelligence.getTasks(c));long now=System.currentTimeMillis(),best=Long.MAX_VALUE;String title=null;
   for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;long when=o.optLong("when",0);if(when>=now&&when<best&&!o.optString("title").trim().isEmpty()){best=when;title=o.optString("title");}}
   if(title==null)return "No upcoming task is saved. You can add one in Prepare Tomorrow.";
   return "Your next saved task is "+title+" at "+DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(best))+".";
  }catch(Exception e){return "I could not read your saved schedule.";}
 }
}