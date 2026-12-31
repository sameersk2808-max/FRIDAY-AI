package com.friday.ai;
import android.content.Context;
import java.util.Locale;
import java.util.function.Consumer;
/** Shared command planning entry point. Execution remains permission-gated. */
public final class FridayAgent {
 private FridayAgent(){}
 public static boolean handle(Context ctx,String command,Consumer<String> reply){
  if(command==null||command.trim().isEmpty())return false;
  String q=command.trim().toLowerCase(Locale.ROOT);
  if(q.matches("scroll up|scroll down|back|go back|home|go home")){
   FridayAccess service=FridayAccess.active;
   if(service==null)reply.accept("Enable FRIDAY accessibility first.");
   else if(!service.control(q))reply.accept("Could not perform "+q);
   return true;
  }
  return FridayAccess.executeRankedSearch(ctx,command,reply);
 }
}
