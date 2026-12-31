package com.friday.ai;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.app.SearchManager;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic adapters for natural search-and-action commands. */
final class FridayCommands {
 private FridayCommands() {}
 private static final Pattern SPOTIFY=Pattern.compile("(?i)^(?:open\\s+)?spotify(?:\\s+and)?\\s+(?:search|find)(?:\\s+for)?\\s+(.+?)\\s+and\\s+play\\s+(?:it|(?:the\\s+)?(?:first\\s+)?song)$");
 private static final Pattern MAPS=Pattern.compile("(?i)^(?:open\\s+)?maps(?:\\s+and)?\\s+(?:navigate|give\\s+(?:me\\s+)?directions)\\s+to\\s+(.+)$");
 static boolean handle(Context ctx,String command,Consumer<String> reply){
  String q=command.trim(); Matcher m=SPOTIFY.matcher(q);
  if(m.matches()){
   String term=m.group(1).trim(); if(term.isEmpty())return false;
   Intent i=new Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH").setPackage("com.spotify.music").putExtra(SearchManager.QUERY,term);
   try{ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Requested Spotify to play "+term+". Playback is not verified.");}
   catch(Exception e){reply.accept("Spotify playback request unavailable; no playback verified.");}
   return true;
  }
  m=MAPS.matcher(q);
  if(m.matches()){
   String dest=m.group(1).trim(); if(dest.equalsIgnoreCase("hyd"))dest="Hyderabad"; if(dest.isEmpty())return false;
   Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/dir/?api=1&destination="+Uri.encode(dest)+"&travelmode=driving")).setPackage("com.google.android.apps.maps");
   try{ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Opening route preview to "+dest+". Review the destination before starting navigation.");}
   catch(Exception e){reply.accept("Maps route preview unavailable.");}
   return true;
  }
  return false;
 }
}