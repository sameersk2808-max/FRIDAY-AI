package com.friday.ai;
import java.util.Locale;
final class FridayCommandNormalizer {
 private FridayCommandNormalizer(){}
 static boolean isStop(String s){
  String q=s.trim().toLowerCase(Locale.ROOT);
  return q.matches("stop|mic off|stop listening|listen stop|aagu|aagipo|aapu|ఆపు|ఆగు|रुको|बंद करो");
 }
 static String normalize(String s){
  String q=s.trim().toLowerCase(Locale.ROOT);
  q=q.replaceFirst("^(?:friday|hey friday)[, ]+","");
  if(q.matches(".*(?:open cheyyi|open chey|open karo|kholo|తెరువు|తెరవండి|खोलो)$")){
   String app=q.replaceFirst("\\s+(?:open cheyyi|open chey|open karo|kholo|తెరువు|తెరవండి|खोलो)$","").replaceFirst("^(?:open|ఓపెన్)\\s+","");
   return "open "+app;
  }
  if(q.matches("(?:time entha|time cheppu|samayam entha|समय बताओ|टाइम बताओ)"))return "what is the time";
  if(q.matches("(?:date cheppu|date enti|తేదీ చెప్పు)"))return "what is the date";
  if(q.matches("(?:back|venakki|వెనక్కి|पीछे जाओ)"))return "go back";
  if(q.matches("(?:home ki vellu|home ki vellu|హోమ్ కి వెళ్ళు|होम जाओ)"))return "go home";
  if(q.matches("(?:scroll down cheyyi|కిందకి స్క్రోల్ చేయి|नीचे स्क्रॉल करो)"))return "scroll down";
  if(q.matches("(?:scroll up cheyyi|పైకి స్క్రోల్ చేయి|ऊपर स्क्रॉल करो)"))return "scroll up";
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(?:open )?(youtube|chrome|google|maps|spotify|play store)(?: open che(?:y|yy)i?)? (?:lo |me |में )?(.+?) (?:search che(?:y|yy)i?|search karo|search karna)$").matcher(q);
  if(m.matches())return "open "+m.group(1)+" and search "+m.group(2);
  return q;
 }
}
