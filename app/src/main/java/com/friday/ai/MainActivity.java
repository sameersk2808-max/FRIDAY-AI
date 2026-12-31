package com.friday.ai;
import android.app.*;import android.os.*;import android.content.*;import android.speech.*;import android.speech.tts.TextToSpeech;import android.webkit.*;import java.util.*;
public class MainActivity extends Activity {
 WebView w; TextToSpeech t; String language="en-IN";
 public void onCreate(Bundle b){super.onCreate(b);t=new TextToSpeech(this,s->{});w=new WebView(this);w.getSettings().setJavaScriptEnabled(true);w.getSettings().setDomStorageEnabled(true);w.addJavascriptInterface(this,"Friday");setContentView(w);w.loadUrl("file:///android_asset/index.html");}
 @JavascriptInterface public void listen(){runOnUiThread(()->{Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,language);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,language);i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);try{startActivityForResult(i,1);}catch(Exception e){reply("Voice recognition unavailable");}});}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==1&&c==RESULT_OK&&d!=null){ArrayList<String>a=d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){reviewVoice(a);}else reply("No voice command detected");}else if(r==1){reply("Voice command cancelled");}}
 void reviewVoice(ArrayList<String> results){android.widget.LinearLayout layout=new android.widget.LinearLayout(this);layout.setOrientation(android.widget.LinearLayout.VERTICAL);int pad=(int)(20*getResources().getDisplayMetrics().density);layout.setPadding(pad,pad, pad,pad/2);android.widget.EditText edit=new android.widget.EditText(this);edit.setSingleLine(false);edit.setMinLines(2);edit.setText(results.get(0));layout.addView(edit);if(results.size()>1){android.widget.TextView label=new android.widget.TextView(this);label.setText("Other interpretations:");layout.addView(label);android.widget.RadioGroup choices=new android.widget.RadioGroup(this);for(int j=0;j<results.size();j++){String candidate=results.get(j);android.widget.RadioButton option=new android.widget.RadioButton(this);option.setText(candidate);final String selected=candidate;option.setOnClickListener(v->edit.setText(selected));choices.addView(option);if(j==0)option.setChecked(true);}layout.addView(choices);}new AlertDialog.Builder(this).setTitle("Check voice command").setMessage("Edit if needed, then tap Run.").setView(layout).setPositiveButton("Run",(d,b)->{String command=edit.getText().toString().trim();if(command.isEmpty())reply("No voice command entered.");else{w.evaluateJavascript("show("+org.json.JSONObject.quote("Heard: "+command)+")",null);handle(command);}}).setNeutralButton("Retry",(d,b)->listen()).setNegativeButton("Cancel",(d,b)->reply("Voice command cancelled.")).show();}
 @JavascriptInterface public void setLanguage(String s){if(s.equals("en-IN")||s.equals("hi-IN")||s.equals("te-IN")){language=s;runOnUiThread(()->{if(t!=null)t.setLanguage(Locale.forLanguageTag(s));});}}
 @Override public void onBackPressed(){w.evaluateJavascript("goBack()",v->{if("false".equals(v))super.onBackPressed();});}
 @JavascriptInterface public void configureAI(){runOnUiThread(()->{android.widget.EditText e=new android.widget.EditText(this);e.setSingleLine(true);e.setHint("Gemini API key");e.setInputType(129);new AlertDialog.Builder(this).setTitle("Gemini connection").setView(e).setPositiveButton("Save",(d,b)->{String k=e.getText().toString().trim();if(!k.isEmpty()){getPreferences(0).edit().putString("gemini_key",k).apply();reply("Gemini key saved. Ask me a question to test it.");}}).setNegativeButton("Cancel",null).setNeutralButton("Remove",(d,b)->{getPreferences(0).edit().remove("gemini_key").apply();reply("Gemini key removed.");}).show();});}
void askAI(String question){String key=getPreferences(0).getString("gemini_key","");if(key.isEmpty()){reply("Gemini is not connected. Open Settings and tap AI connection to add your key.");return;}reply("Thinking…");new Thread(()->{String answer;try{java.net.URL u=new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent");javax.net.ssl.HttpsURLConnection c=(javax.net.ssl.HttpsURLConnection)u.openConnection();c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("x-goog-api-key",key);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setDoOutput(true);org.json.JSONObject part=new org.json.JSONObject().put("text",question), content=new org.json.JSONObject().put("parts",new org.json.JSONArray().put(part)),body=new org.json.JSONObject().put("contents",new org.json.JSONArray().put(content));try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}int code=c.getResponseCode();if(code!=200){String detail="";try{org.json.JSONObject err=new org.json.JSONObject(new String(c.getErrorStream().readAllBytes(),"UTF-8"));detail=err.getJSONObject("error").optString("message");}catch(Exception ignored){}answer="Gemini request failed (HTTP "+code+")"+(detail.isEmpty()?". Check your connection or model access.":": "+detail);}else{java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();try(java.io.InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}org.json.JSONObject j=new org.json.JSONObject(out.toString("UTF-8"));answer=j.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");}c.disconnect();}catch(Exception ex){answer="Gemini could not respond. Check your internet connection.";}final String result=answer;runOnUiThread(()->reply(result));}).start();}
 @JavascriptInterface public void handle(String s){runOnUiThread(()->{String q=s.toLowerCase(Locale.ROOT);if(routeCommand(s,q))return;if(q.contains("time"))reply(java.text.DateFormat.getTimeInstance().format(new Date()));else if(q.contains("date"))reply(java.text.DateFormat.getDateInstance().format(new Date()));else askAI(s);});}


 boolean routeAppSearch(String command){
 java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?(youtube|chrome|google|spotify|play\\s*store|instagram|maps|gemini)\\s+(?:and\\s+)?(?:search|find)(?:\\s+(?:for|about))?\\s+(.+)$").matcher(command.trim());
 String app,term;
 if(m.matches()){app=m.group(1).toLowerCase(Locale.ROOT).replace(" ","");term=m.group(2).trim();}
 else {m=java.util.regex.Pattern.compile("(?i)^(?:search|find)\\s+(?:on|in)\\s+(youtube|chrome|google|spotify|play\\s*store|instagram|maps|gemini)\\s+(?:for\\s+)?(.+)$").matcher(command.trim());if(!m.matches())return false;app=m.group(1).toLowerCase(Locale.ROOT).replace(" ","");term=m.group(2).trim();}
 if(term.isEmpty()){reply("Please say what to search.");return true;}
 try{
 String encoded=android.net.Uri.encode(term);
 Intent i;
 switch(app){
 case "youtube":
 i=new Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra(android.app.SearchManager.QUERY,term);
 if(i.resolveActivity(getPackageManager())==null)i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.youtube.com/results?search_query="+encoded)).setPackage("com.google.android.youtube");
 break;
 case "chrome":
 i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.google.com/search?q="+encoded)).setPackage("com.android.chrome");break;
 case "google":
 i=new Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY,term);break;
 case "spotify":
 i=new Intent("android.media.action.MEDIA_PLAY_FROM_SEARCH").setPackage("com.spotify.music").putExtra(android.app.SearchManager.QUERY,term);break;
 case "playstore":
 i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("market://search?q="+encoded)).setPackage("com.android.vending");break;
 case "maps":
 i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+encoded));break;
 case "instagram": case "gemini":
 reply("Automatic search is not supported for "+app+". Opening the app instead.");
 String pkg=app.equals("instagram")?"com.instagram.android":"com.google.android.apps.bard";
 Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
 if(launch!=null)startActivity(launch);else reply(app+" app not found.");
 return true;
 default:return false;
 }
 if(i.resolveActivity(getPackageManager())==null){reply("Search is unavailable for "+app+". Check if the app is installed.");return true;}
 startActivity(i);reply("Searching "+app+" for "+term);
 }catch(Exception e){reply("Could not start search in "+app+".");}
 return true;
 }
 boolean routeCommand(String original,String q){
 if(routeAppSearch(original))return true;
 String search=null; boolean yt=q.startsWith("youtube search ")||q.startsWith("search youtube ")||q.startsWith("search on youtube ")||q.startsWith("search youtube for ");
 if(yt)search=original.replaceFirst("(?i)^(youtube search|search youtube for|search youtube|search on youtube)\\s+","").trim();
 else if(q.startsWith("google search ")||q.startsWith("search google ")||q.startsWith("search google for ")||q.startsWith("search for "))search=original.replaceFirst("(?i)^(google search|search google for|search google|search for)\\s+","").trim();
 if(search!=null&&!search.isEmpty()){try{String url=(yt?"https://www.youtube.com/results?search_query=":"https://www.google.com/search?q=")+java.net.URLEncoder.encode(search,"UTF-8");startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));reply("Searching "+(yt?"YouTube":"Google"));}catch(Exception e){reply("Search unavailable");}return true;}
 if(q.equals("settings")||q.equals("open settings")||q.equals("phone settings")||q.equals("open phone settings")||q.equals("wifi settings")||q.equals("open wifi settings")||q.equals("bluetooth settings")||q.equals("open bluetooth settings")||q.equals("display settings")||q.equals("open display settings")||q.equals("sound settings")||q.equals("open sound settings")){
 String action=q.contains("wifi")?android.provider.Settings.ACTION_WIFI_SETTINGS:q.contains("bluetooth")?android.provider.Settings.ACTION_BLUETOOTH_SETTINGS:q.contains("display")?android.provider.Settings.ACTION_DISPLAY_SETTINGS:q.contains("sound")?android.provider.Settings.ACTION_SOUND_SETTINGS:android.provider.Settings.ACTION_SETTINGS;
 try{startActivity(new Intent(action));reply("Opening settings");}catch(Exception e){reply("Settings unavailable");}return true;}
 if(q.startsWith("call ")||q.startsWith("dial ")){String number=original.replaceFirst("(?i)^(call|dial)\\s+","").trim();if(!number.matches("[+0-9 ()-]{3,24}")){reply("Say a phone number to open the dialer.");return true;}new AlertDialog.Builder(this).setTitle("Confirm call").setMessage("Open dialer for "+number+"?").setPositiveButton("Open dialer",(d,b)->{try{startActivity(new Intent(Intent.ACTION_DIAL,android.net.Uri.parse("tel:"+number)));reply("Dialer opened. Tap call to continue.");}catch(Exception e){reply("Dialer unavailable");}}).setNegativeButton("Cancel",(d,b)->reply("Call cancelled")).show();return true;}
 if(q.startsWith("message ")||q.startsWith("text ")){String rest=original.replaceFirst("(?i)^(message|text)\\s+","").trim();String[] parts=rest.split("\\s+",2);String number=parts[0];if(!number.matches("[+0-9()-]{3,24}")){reply("Use a phone number, for example: message 9876543210 hello.");return true;}String body=parts.length>1?parts[1]:"";new AlertDialog.Builder(this).setTitle("Confirm message").setMessage("To: "+number+"\\nMessage: "+body).setPositiveButton("Open Messages",(d,b)->{try{Intent i=new Intent(Intent.ACTION_SENDTO,android.net.Uri.parse("smsto:"+number));i.putExtra("sms_body",body);startActivity(i);reply("Review the message and tap send.");}catch(Exception e){reply("Messages unavailable");}}).setNegativeButton("Cancel",(d,b)->reply("Message cancelled")).show();return true;}

 if(q.startsWith("open ")||q.endsWith(" తెరువు")){
 String name=q.startsWith("open ")?q.substring(5).trim():q.substring(0,q.length()-7).trim();
 if(name.endsWith(" app"))name=name.substring(0,name.length()-4).trim();
 String key=normalizeApp(name);
 String pkg=key.equals("youtube")?"com.google.android.youtube":key.equals("chrome")?"com.android.chrome":key.equals("whatsapp")?"com.whatsapp":key.equals("instagram")?"com.instagram.android":key.equals("telegram")?"org.telegram.messenger":key.equals("gemini")?"com.google.android.apps.bard":key.equals("playstore")?"com.android.vending":null;
 Intent launch=null;android.content.pm.PackageManager pm=getPackageManager();
 if(pkg!=null)launch=pm.getLaunchIntentForPackage(pkg);
 if(launch==null){
 Intent probe=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
 List<android.content.pm.ResolveInfo> apps=pm.queryIntentActivities(probe,0);
 for(android.content.pm.ResolveInfo app:apps){
 String label=normalizeApp(app.loadLabel(pm).toString());
 if(label.equals(key)||(key.equals("calculator")&&label.equals("googlecalculator"))||(key.equals("gemini")&&label.equals("googlegemini"))){
 launch=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(app.activityInfo.packageName,app.activityInfo.name);break;
 }
 }
 }
 if(launch!=null){try{startActivity(launch);reply("Opening "+name);}catch(Exception e){reply("Cannot open "+name);}}
 else reply("App not found: "+name);
 return true;
 }

 return false;
 }
 String normalizeApp(String value){StringBuilder out=new StringBuilder();for(char c:value.toLowerCase(Locale.ROOT).toCharArray())if(Character.isLetterOrDigit(c))out.append(c);return out.toString();}
 void reply(String s){w.evaluateJavascript("show("+org.json.JSONObject.quote(s)+")",null);if(t!=null&&!s.equals("Thinking…"))t.speak(s,TextToSpeech.QUEUE_FLUSH,null,"friday");}
 public void onDestroy(){if(t!=null)t.shutdown();super.onDestroy();}
}