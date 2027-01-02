package com.friday.ai;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.Locale;
import java.util.function.Consumer;

/** Gmail hand-off plus reading of the message currently visible to Android Accessibility. */
public final class FridayMailTools {
 private FridayMailTools(){}
 public static boolean route(MainActivity a,String raw,Consumer<String> reply){
  if(raw==null)return false;
  String q=raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
  if(q.matches("^(open )?gmail$|^(open )?my gmail inbox$|^read my latest email$|^check my latest email$")){
   try{
    Intent i=a.getPackageManager().getLaunchIntentForPackage("com.google.android.gm");
    if(i==null)i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://mail.google.com/mail/u/0/#inbox"));
    a.startActivity(i);
    reply.accept("Gmail opened. Tap the email you want read, then say: read this email. FRIDAY can read only content exposed on the current screen.");
   }catch(Exception e){reply.accept("Could not open Gmail.");}
   return true;
  }
  if(q.matches("^(read this email|read current email|read visible email|read this message)$")){
   FridayAccess service=FridayAccess.active;
   if(service==null){reply.accept("Enable FRIDAY Accessibility, open an email in Gmail, then say read this email.");return true;}
   String text=service.readVisibleText("com.google.android.gm",5200);
   if(text==null||text.trim().isEmpty())reply.accept("No readable email text is visible. Open the email fully and try again.");
   else reply.accept("Visible Gmail content:\\n"+text);
   return true;
  }
  return false;
 }
}
