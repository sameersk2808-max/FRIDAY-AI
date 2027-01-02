package com.friday.ai;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Phase 11: conservative normalization for common spoken Telugu-English commands.
 * This does not invent actions; it only maps familiar speech patterns to existing routes.
 */
final class FridayPhase11 {
 private FridayPhase11(){}

 static String normalize(String input){
  if(input==null)return "";
  String s=input.trim().replaceAll("\\s+"," ");
  if(s.isEmpty())return s;
  // Treat "Friday," as a wake-name prefix, not as a separate task step.
  s=s.replaceFirst("(?i)^friday[, :]+\\s*","");
  Matcher socialCopy=Pattern.compile("(?i)^(instagram|youtube|whatsapp)\\s+open\\s+chesi\\s+(?:the\\s+)?(first|1st)\\s+(reel|video)\\s+(?:link\\s+)?copy\\s+cheyyi[.! ]*$").matcher(s);
  if(socialCopy.matches()){
   String app=socialCopy.group(1).toLowerCase(Locale.ROOT);
   String item=socialCopy.group(3).equalsIgnoreCase("reel")?"reel":"video";
   return "copy first "+app+" "+item+" link";
  }

  // Convert common Telugu-English action phrasing into the existing command grammar.
  Matcher ranked=Pattern.compile("(?i)^(.+?)\\s+open\\s+chesi\\s+(.+?)\\s+search\\s+chesi\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd)\\s+(?:video|result|link)\\s+play\\s+cheyyi[.! ]*$").matcher(s);
  if(ranked.matches()){
   String app=ranked.group(1).trim();
   String query=ranked.group(2).trim();
   String rank=ranked.group(3).toLowerCase(Locale.ROOT);
   return "open "+app+" and search "+query+" and open "+rank+" "+(app.equalsIgnoreCase("youtube")?"video":"result");
  }

  s=s.replaceAll("(?i)\\b(open|launch)\\s+chesi\\b","$1");
  s=s.replaceAll("(?i)\\b(search|find)\\s+chesi\\b","$1");
  s=s.replaceAll("(?i)\\b(open|launch)\\s+cheyyi\\b","$1");
  s=s.replaceAll("(?i)\\b(search|find)\\s+cheyyi\\b","$1");
  s=s.replaceAll("(?i)\\b(open|launch)\\s+chey(?:yi)?\\b","$1");
  s=s.replaceAll("(?i)\\b(search|find)\\s+chey(?:yi)?\\b","$1");
  s=s.replaceAll("(?i)\\bopen\\s+chesi\\b","open");
  s=s.replaceAll("(?i)\\bsearch\\s+chesi\\b","and search");

  // "Chrome open ... butter search" -> "open Chrome and search butter".
  Matcher appFirst=Pattern.compile("(?i)^([\\p{L}][\\p{L}0-9 ]{0,35}?)\\s+open(?:\\s+chesi)?\\s+(.+?)\\s+search(?:\\s+chesi|\\s+cheyyi)?[.! ]*$").matcher(s);
  if(appFirst.matches()){
   String app=appFirst.group(1).trim();
   String query=appFirst.group(2).trim();
   if(!query.isEmpty())return "open "+app+" and search "+query;
  }

  s=s.replaceAll("(?i)\\b(?:then|tarvatha|next)\\b", "then");
  s=s.replaceAll("\\s*[,;]+\\s*", " then ");
  s=s.replaceAll("(?i)\\s+and\\s+then\\s+", " then ");
  s=s.replaceAll("\\s+", " ").trim();
  return s;
 }
}
