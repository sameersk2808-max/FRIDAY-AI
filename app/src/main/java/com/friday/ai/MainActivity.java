package com.friday.ai;
import android.app.*;import android.os.*;import android.content.*;import android.speech.*;import android.speech.tts.TextToSpeech;import android.webkit.*;import java.util.*;
public class MainActivity extends Activity {
 boolean visionOn=false; boolean screenKeepAwake=false;
 void setScreenKeepAwake(boolean enabled){screenKeepAwake=enabled;if(enabled)getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
 String pendingContactAction="",pendingContactBody=""; String pendingCallRecipient="";
 @JavascriptInterface public void toggleVision(){runOnUiThread(()->{if(visionOn||FridayVision.active){stopService(new Intent(this,FridayVision.class));visionOn=false;return;} android.media.projection.MediaProjectionManager pm=(android.media.projection.MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);visionOn=true;try{startActivityForResult(pm.createScreenCaptureIntent(),73);}catch(Exception e){visionOn=false;reply("Could not request screen capture.");}});}
 static volatile MainActivity current;
 WebView w; TextToSpeech t; String language="en-IN";
 final java.util.ArrayList<org.json.JSONObject> conversationHistory=new java.util.ArrayList<>();
 final java.util.ArrayList<org.json.JSONObject> conversationSessions=new java.util.ArrayList<>();
 final Object historyLock=new Object();
 final java.util.concurrent.ExecutorService aiExecutor=java.util.concurrent.Executors.newSingleThreadExecutor();
 volatile int conversationGeneration=0; volatile String lastProviderError="No provider request made.";
 public void onCreate(Bundle b){super.onCreate(b);current=this;language=getPreferences(0).getString("friday_language","en-IN");if(!language.equals("en-IN")&&!language.equals("hi-IN")&&!language.equals("te-IN")&&!language.equals("te-en"))language="en-IN";FridayDailyIntelligence.scheduleNightOnly(this,22,0);if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},43);loadConversationHistory();FridayPhase6.resumePending(this);t=new TextToSpeech(this,s->{if(s==TextToSpeech.SUCCESS){try{int a=t.setLanguage(Locale.forLanguageTag(language));if(a==TextToSpeech.LANG_MISSING_DATA||a==TextToSpeech.LANG_NOT_SUPPORTED)t.setLanguage(Locale.forLanguageTag("en-IN"));t.setPitch(1.08f);t.setSpeechRate(0.94f);}catch(Exception ignored){}}});w=new WebView(this);w.getSettings().setJavaScriptEnabled(true);w.getSettings().setDomStorageEnabled(true);w.addJavascriptInterface(this,"Friday");setContentView(w);if(android.provider.Settings.canDrawOverlays(this))startService(new Intent(this,FridayPill.class));if(getSharedPreferences("friday_wake",MODE_PRIVATE).getBoolean("enabled",false)&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED){try{startForegroundService(new Intent(this,FridayWakeWordService.class).setAction(FridayWakeWordService.ACTION_START));}catch(Exception ignored){}}if(getIntent().getBooleanExtra("voice",false))new Handler().postDelayed(()->listen(),600);w.loadUrl("file:///android_asset/index.html");handleNotificationReplyIntent(getIntent());new Handler().postDelayed(()->{if(getPreferences(0).getBoolean("friday_auto_update",false)){long last=getPreferences(0).getLong("friday_last_auto_update_check",0L);if(System.currentTimeMillis()-last>6L*60L*60L*1000L){getPreferences(0).edit().putLong("friday_last_auto_update_check",System.currentTimeMillis()).apply();checkForUpdates();}}},12000);String dailyPrompt=getIntent().getStringExtra("daily_prompt");if(dailyPrompt!=null&&!dailyPrompt.trim().isEmpty())w.postDelayed(()->askAI(dailyPrompt+"\\n\\nSaved schedule:\\n"+FridayDailyIntelligence.tasksSummary(this)),1200);if(getIntent().getBooleanExtra("open_planner",false))w.postDelayed(()->w.evaluateJavascript("openPlanner()",null),1200);}
 void loadConversationHistory(){
  try{String saved=getPreferences(0).getString("conversation_history","[]");org.json.JSONArray arr=new org.json.JSONArray(saved);synchronized(historyLock){conversationHistory.clear();for(int i=0;i<arr.length();i++){Object item=arr.opt(i);if(item instanceof org.json.JSONObject)conversationHistory.add((org.json.JSONObject)item);}}}catch(Exception ignored){synchronized(historyLock){conversationHistory.clear();}}
  try{org.json.JSONArray savedSessions=new org.json.JSONArray(getPreferences(0).getString("conversation_sessions","[]"));synchronized(historyLock){conversationSessions.clear();for(int i=0;i<savedSessions.length();i++){org.json.JSONObject item=savedSessions.optJSONObject(i);if(item!=null)conversationSessions.add(item);}}}catch(Exception ignored){synchronized(historyLock){conversationSessions.clear();}}
 }
 void persistConversationHistory(){
  try{org.json.JSONArray arr=new org.json.JSONArray();synchronized(historyLock){for(org.json.JSONObject item:conversationHistory)arr.put(item);}getPreferences(0).edit().putString("conversation_history",arr.toString()).apply();}catch(Exception ignored){}
 }
 void persistConversationSessions(){try{org.json.JSONArray arr=new org.json.JSONArray();synchronized(historyLock){for(org.json.JSONObject item:conversationSessions)arr.put(item);}getPreferences(0).edit().putString("conversation_sessions",arr.toString()).apply();}catch(Exception ignored){}}
 void archiveCurrentConversation(){try{synchronized(historyLock){if(conversationHistory.isEmpty())return;org.json.JSONArray messages=new org.json.JSONArray();String title="FRIDAY conversation";for(org.json.JSONObject item:conversationHistory){messages.put(new org.json.JSONObject(item.toString()));if("user".equals(item.optString("role"))&&"FRIDAY conversation".equals(title)){org.json.JSONArray parts=item.optJSONArray("parts");if(parts!=null&&parts.length()>0){String t=parts.optJSONObject(0)==null?"":parts.optJSONObject(0).optString("text","");if(!t.trim().isEmpty())title=t.trim().replaceAll("\\s+"," ");if(title.length()>48)title=title.substring(0,48)+"…";}}}org.json.JSONObject session=new org.json.JSONObject().put("id",String.valueOf(System.currentTimeMillis())).put("title",title).put("updated",System.currentTimeMillis()).put("messages",messages);conversationSessions.add(0,session);while(conversationSessions.size()>30)conversationSessions.remove(conversationSessions.size()-1);}persistConversationSessions();}catch(Exception ignored){}}
 @JavascriptInterface public String getChatSessions(){try{org.json.JSONArray out=new org.json.JSONArray();synchronized(historyLock){for(org.json.JSONObject session:conversationSessions){org.json.JSONArray messages=session.optJSONArray("messages");out.put(new org.json.JSONObject().put("id",session.optString("id")).put("title",session.optString("title","Conversation")).put("updated",session.optLong("updated")).put("count",messages==null?0:messages.length()));}if(!conversationHistory.isEmpty()){String title="Current conversation";for(org.json.JSONObject item:conversationHistory){if("user".equals(item.optString("role"))&&"Current conversation".equals(title)){org.json.JSONArray parts=item.optJSONArray("parts");if(parts!=null&&parts.length()>0){String t=parts.optJSONObject(0)==null?"":parts.optJSONObject(0).optString("text","");if(!t.trim().isEmpty())title=t.trim();if(title.length()>48)title=title.substring(0,48)+"…";}}}out.put(new org.json.JSONObject().put("id","current").put("title",title).put("updated",System.currentTimeMillis()).put("count",conversationHistory.size()));}}return out.toString();}catch(Exception e){return "[]";}}
 @JavascriptInterface public boolean loadChatSession(String id){if(id==null||id.trim().isEmpty())return false;if("current".equals(id))return true;try{synchronized(historyLock){for(int i=0;i<conversationSessions.size();i++){org.json.JSONObject session=conversationSessions.get(i);if(id.equals(session.optString("id"))){org.json.JSONArray messages=session.optJSONArray("messages");conversationHistory.clear();if(messages!=null)for(int j=0;j<messages.length();j++){org.json.JSONObject item=messages.optJSONObject(j);if(item!=null)conversationHistory.add(new org.json.JSONObject(item.toString()));}conversationSessions.remove(i);break;}}}persistConversationHistory();persistConversationSessions();conversationGeneration++;return true;}catch(Exception e){return false;}}
 @Override protected void onDestroy(){if(current==this)current=null;if(t!=null)t.shutdown();super.onDestroy();}
 @Override protected void onResume(){super.onResume();if(android.provider.Settings.canDrawOverlays(this))startService(new Intent(this,FridayPill.class));}
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleNotificationReplyIntent(i);if(i.getBooleanExtra("voice",false))new Handler().postDelayed(()->listen(),300);if(i.getBooleanExtra("task_reminder",false)){String title=i.getStringExtra("task_title");new Handler().postDelayed(()->reply("Task reminder: "+(title==null?"Your scheduled task":title)),700);}String dailyPrompt=i.getStringExtra("daily_prompt");if(dailyPrompt!=null&&!dailyPrompt.trim().isEmpty())new Handler().postDelayed(()->askAI(dailyPrompt+"\\n\\nSaved schedule:\\n"+FridayDailyIntelligence.tasksSummary(this)),500);if(i.getBooleanExtra("open_planner",false)&&w!=null)new Handler().postDelayed(()->w.evaluateJavascript("openPlanner()",null),500);}
 @JavascriptInterface public boolean isWakeWordEnabled(){return getSharedPreferences("friday_wake",MODE_PRIVATE).getBoolean("enabled",false);}
 @JavascriptInterface public void toggleWakeWord(){runOnUiThread(()->{boolean enabled=getSharedPreferences("friday_wake",MODE_PRIVATE).getBoolean("enabled",false);if(enabled){getSharedPreferences("friday_wake",MODE_PRIVATE).edit().putBoolean("enabled",false).apply();stopService(new Intent(this,FridayWakeWordService.class));stopService(new Intent(this,FridayVoice.class));reply("Hey FRIDAY wake word disabled.");if(w!=null)w.evaluateJavascript("refreshWakeWordSetting()",null);return;}if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},44);return;}enableWakeWord();});}
 void enableWakeWord(){getSharedPreferences("friday_wake",MODE_PRIVATE).edit().putBoolean("enabled",true).apply();try{startForegroundService(new Intent(this,FridayWakeWordService.class).setAction(FridayWakeWordService.ACTION_START));reply("Hey FRIDAY wake word enabled. The microphone stays active while the notification is visible.");}catch(Exception e){getSharedPreferences("friday_wake",MODE_PRIVATE).edit().putBoolean("enabled",false).apply();reply("Could not enable Hey FRIDAY. Open the app and try again.");}if(w!=null)w.evaluateJavascript("refreshWakeWordSetting()",null);}
 @JavascriptInterface public void openBatterySettings(){runOnUiThread(()->{try{if(android.os.Build.VERSION.SDK_INT>=23){android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);if(!pm.isIgnoringBatteryOptimizations(getPackageName())){startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.net.Uri.parse("package:"+getPackageName())));reply("Review Android battery permission. Allow unrestricted battery use only if you want wake word to stay more reliable.");}else{startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));reply("Battery optimization settings opened.");}}else{startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}}catch(Exception e){try{startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}catch(Exception ignored){reply("Battery settings unavailable.");}}});}
  @JavascriptInterface public void listen(){runOnUiThread(()->{if(!android.provider.Settings.canDrawOverlays(this)){reply("Allow display over other apps for the floating pill.");startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:"+getPackageName())));return;}if(android.os.Build.VERSION.SDK_INT>=23&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},42);return;}Intent i=new Intent(this,FridayVoice.class).setAction(FridayVoice.LISTEN);try{startForegroundService(i);}catch(Exception e){reply("Could not start microphone. Open FRIDAY and try again.");}});}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==42){if(g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)listen();else reply("Microphone permission is required.");}if(r==44){if(g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)enableWakeWord();else reply("Microphone permission is required for Hey FRIDAY.");}if(r==45){if(g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)routeLocalVoice("turn on flashlight");else reply("Camera permission is required for flashlight control.");}if(r==46){if(g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)lookupAndConfirmPhoneCall(pendingCallRecipient);else reply("Contacts permission is required to find that person.");}if(r==782||r==783){FridayLiveInfo.onPermissionResult(this,r,g);}if(r==47){boolean allowed=android.os.Build.VERSION.SDK_INT>=34?(checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED||checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")==android.content.pm.PackageManager.PERMISSION_GRANTED):(g.length>0&&g[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);if(allowed)shareLatestPhoto(pendingPhotoTarget);else reply("Allow photo access to share the latest Gallery image.");}}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==74){String action=pendingContactAction,body=pendingContactBody;pendingContactAction="";pendingContactBody="";if(c==RESULT_OK&&d!=null&&d.getData()!=null){try(android.database.Cursor cur=getContentResolver().query(d.getData(),new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,null)){if(cur!=null&&cur.moveToFirst()){String n=cur.getString(0).replaceAll("[^0-9+]","");if(n.matches("[+0-9]{7,15}"))confirmWhatsApp(action,n,body);else reply("Contact number needs a country code.");}else reply("No phone number found.");}catch(Exception e){reply("Could not read selected contact.");}}else reply("Contact selection cancelled.");return;}if(r==75){if(c==RESULT_OK&&d!=null&&d.getData()!=null){try(android.database.Cursor cur=getContentResolver().query(d.getData(),new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME},null,null,null)){if(cur!=null&&cur.moveToFirst()){String n=cur.getString(0).replaceAll("[^0-9+]","");String name=cur.getString(1);if(n.matches("[+0-9]{7,15}"))confirmPhoneCall(name,n);else reply("That contact has no usable phone number.");}else reply("No phone number found.");}catch(Exception e){reply("Could not read selected contact.");}}else reply("Call cancelled.");return;}if(r==76){reply(c==RESULT_OK?"FRIDAY received the default dialer role. You can now use the supported in-call controls.":"Default dialer role was not granted; answering calls from FRIDAY will not be available.");return;}if(r==73){if(c==RESULT_OK&&d!=null){try{startService(new Intent(this,FridayVision.class).putExtra("data",d).putExtra("duration_ms",FridayVision.requestedDurationMs));FridayVision.requestedDurationMs=0;visionOn=true;reply("Screen vision started.");}catch(Exception e){visionOn=false;reply("Could not start screen vision.");}}else{visionOn=false;FridayVision.requestedDurationMs=0;reply("Screen capture permission not granted.");}return;}if(r==1&&c==RESULT_OK&&d!=null){ArrayList<String>a=d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(a!=null&&!a.isEmpty()){String heard=a.get(0);w.evaluateJavascript("show("+org.json.JSONObject.quote("Heard: "+heard)+")",null);handle(heard);}else reply("No voice command detected");}else if(r==1){reply("Voice command cancelled");}}
 @JavascriptInterface public String getSavedTasks(){return FridayDailyIntelligence.getTasks(this);}
 @JavascriptInterface public void saveTasks(String json){try{org.json.JSONArray a=new org.json.JSONArray(json);if(a.length()>100){reply("Please keep the schedule to 100 tasks or fewer.");return;}FridayDailyIntelligence.saveTasks(this,a.toString());reply(a.length()+" task(s) saved. Reminders are scheduled for tomorrow.");}catch(Exception e){reply("Could not save the schedule. Please check the task details.");}}
 @JavascriptInterface public void openUrl(String value){try{android.net.Uri uri=android.net.Uri.parse(value);String scheme=uri.getScheme();if(uri.getHost()!=null&&("https".equalsIgnoreCase(scheme)||"http".equalsIgnoreCase(scheme)))startActivity(new Intent(Intent.ACTION_VIEW,uri));else reply("Invalid article link.");}catch(Exception e){reply("Could not open the article link.");}}
 @JavascriptInterface public void testVoice(){reply("Hello! Nenu FRIDAY. Ela help cheyyali?");}
 @JavascriptInterface public void setLanguage(String s){if(s.equals("en-IN")||s.equals("hi-IN")||s.equals("te-IN")||s.equals("te-en")){language=s;getPreferences(0).edit().putString("friday_language",s).apply();runOnUiThread(()->{if(t!=null){int a=t.setLanguage(Locale.forLanguageTag(s));if(a==TextToSpeech.LANG_MISSING_DATA||a==TextToSpeech.LANG_NOT_SUPPORTED)t.setLanguage(Locale.forLanguageTag("en-IN"));t.setPitch(1.08f);t.setSpeechRate(0.94f);}if(FridayVoice.instance!=null)FridayVoice.instance.applyLanguage(s);});}}
 @JavascriptInterface public boolean isManualMicActive(){return FridayVoice.active;}
 @JavascriptInterface public void toggleManualMic(){runOnUiThread(()->{if(FridayVoice.active){stopService(new Intent(this,FridayVoice.class).setAction(FridayVoice.STOP));reply("Manual microphone stopped.");}else{listen();}if(w!=null)w.evaluateJavascript("refreshMicSetting()",null);});}
 @Override public void onBackPressed(){w.evaluateJavascript("goBack()",v->{if("false".equals(v))super.onBackPressed();});}
 @JavascriptInterface public void openAccessibilitySettings(){runOnUiThread(()->{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));});}
 @JavascriptInterface public void configureAI(){runOnUiThread(()->{
  android.widget.LinearLayout panel=new android.widget.LinearLayout(this);panel.setOrientation(android.widget.LinearLayout.VERTICAL);panel.setPadding(32,8,32,0);
  android.widget.EditText gemini=new android.widget.EditText(this);gemini.setSingleLine(true);gemini.setHint("Gemini API key");gemini.setInputType(129);gemini.setText(getPreferences(0).getString("gemini_key",""));panel.addView(gemini);
  android.widget.EditText cloudAccount=new android.widget.EditText(this);cloudAccount.setSingleLine(true);cloudAccount.setHint("Cloudflare Account ID");cloudAccount.setText(getPreferences(0).getString("cloudflare_account_id",""));panel.addView(cloudAccount);
  android.widget.EditText cloudToken=new android.widget.EditText(this);cloudToken.setSingleLine(true);cloudToken.setHint("Cloudflare API token");cloudToken.setInputType(129);cloudToken.setText(getPreferences(0).getString("cloudflare_token",""));panel.addView(cloudToken);
  android.widget.EditText router=new android.widget.EditText(this);router.setSingleLine(true);router.setHint("OpenRouter API key (optional)");router.setInputType(129);router.setText(getPreferences(0).getString("openrouter_key",""));panel.addView(router);
  android.widget.Button usageButton=new android.widget.Button(this);usageButton.setText("Check OpenRouter usage");usageButton.setOnClickListener(v->checkOpenRouterUsage());panel.addView(usageButton);
  new AlertDialog.Builder(this).setTitle("AI providers").setMessage("Silent fallback order: Gemini → Cloudflare → OpenRouter. Keep all credentials private. Cloudflare requires an Account ID and an API token with Workers AI permission.").setView(panel).setPositiveButton("Save",(d,b)->{getPreferences(0).edit().putString("gemini_key",gemini.getText().toString().trim()).putString("cloudflare_account_id",cloudAccount.getText().toString().trim()).putString("cloudflare_token",cloudToken.getText().toString().trim()).putString("openrouter_key",router.getText().toString().trim()).apply();reply("AI provider settings saved.");}).setNegativeButton("Cancel",null).setNeutralButton("Clear keys",(d,b)->{getPreferences(0).edit().remove("gemini_key").remove("cloudflare_account_id").remove("cloudflare_token").remove("openrouter_key").apply();reply("AI provider keys cleared.");}).show();
 });}
 @JavascriptInterface public void manageMemories(){runOnUiThread(()->{
  org.json.JSONArray facts=FridayMemory.read(this);
  if(facts.length()==0){new AlertDialog.Builder(this).setTitle("FRIDAY Memory").setMessage("No saved memories yet.").setPositiveButton("Close",null).show();return;}
  String[] labels=new String[facts.length()];
  for(int i=0;i<facts.length();i++)labels[i]=(i+1)+". "+facts.optString(i);
  new AlertDialog.Builder(this).setTitle("Select a memory to edit or delete").setItems(labels,(dialog,index)->{
   new AlertDialog.Builder(this).setTitle("Memory "+(index+1)).setItems(new String[]{"Edit memory","Delete memory"},(d,choice)->{
    if(choice==0){android.widget.EditText field=new android.widget.EditText(this);field.setText(facts.optString(index));field.setSelection(field.length());field.setSingleLine(false);
     new AlertDialog.Builder(this).setTitle("Update saved memory").setView(field).setNegativeButton("Cancel",null).setPositiveButton("Save",(dd,which)->reply(FridayMemory.update(this,index,field.getText().toString())?"Memory updated.":"Memory was not changed. Check length or duplicate content.")).show();
    }else new AlertDialog.Builder(this).setTitle("Delete this memory?").setMessage(facts.optString(index)).setNegativeButton("Cancel",null).setPositiveButton("Delete",(dd,which)->reply(FridayMemory.delete(this,index)?"Memory deleted.":"Could not delete that memory.")).show();
   }).show();
  }).show();
 });}
 @JavascriptInterface public String getConversationHistory(){try{org.json.JSONArray out=new org.json.JSONArray();synchronized(historyLock){for(org.json.JSONObject item:conversationHistory)out.put(new org.json.JSONObject(item.toString()));}return out.toString();}catch(Exception e){return "[]";}}
 @JavascriptInterface public String getProviderResetInfo(){java.util.Calendar now=java.util.Calendar.getInstance();java.util.Calendar next=(java.util.Calendar)now.clone();next.set(java.util.Calendar.HOUR_OF_DAY,5);next.set(java.util.Calendar.MINUTE,30);next.set(java.util.Calendar.SECOND,0);next.set(java.util.Calendar.MILLISECOND,0);if(!next.after(now))next.add(java.util.Calendar.DAY_OF_YEAR,1);long left=next.getTimeInMillis()-now.getTimeInMillis();long hours=left/3600000L,minutes=(left%3600000L)/60000L;java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("h:mm a",java.util.Locale.getDefault());fmt.setTimeZone(java.util.TimeZone.getDefault());return "Daily quota reset reference (India time)\\nCloudflare Workers AI: 5:30 AM IST (daily free allocation; availability still depends on account/model).\\nOpenRouter free-model daily limits: generally 5:30 AM IST (model/account limits may differ).\\nGemini: reset time varies by model and quota; check Google AI Studio rate limits.\\n\\nNext 5:30 AM local reset reference: "+fmt.format(next.getTime())+"\\nTime remaining: "+hours+"h "+minutes+"m\\n\\nThis is a schedule reference, not a live quota check. FRIDAY cannot confirm when a provider has restored your individual quota.";}
 @JavascriptInterface public String getProviderStatus(){return lastProviderError;}
 @JavascriptInterface public void manageConversations(){runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Conversation management").setItems(new String[]{"New chat","Clear saved conversation history"},(d,choice)->{
  if(choice==0){archiveCurrentConversation();clearConversationHistory();if(w!=null)w.evaluateJavascript("if(typeof resetChat==='function'){resetChat();}",null);reply("New chat started. Previous conversation saved in Chat History.");}
  else new AlertDialog.Builder(this).setTitle("Clear conversation history?").setMessage("This clears active and archived conversations. Long-term memories are kept.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(dd,which)->{clearConversationHistory();synchronized(historyLock){conversationSessions.clear();}persistConversationSessions();if(w!=null)w.evaluateJavascript("if(typeof resetChat==='function'){resetChat();}",null);reply("Conversation history cleared. Long-term memories are unchanged.");}).show();
 }).show());}
 void clearConversationHistory(){conversationGeneration++;synchronized(historyLock){conversationHistory.clear();}getPreferences(0).edit().remove("conversation_history").apply();}
 void askAI(String question){final int requestGeneration=conversationGeneration;reply("Thinking…");aiExecutor.execute(()->{
  String geminiKey=getPreferences(0).getString("gemini_key","");String routerKey=getPreferences(0).getString("openrouter_key","");
  if(isNewsRequest(question)){String headlines=FridayNewsRss.fetch();if(!headlines.isEmpty()){String explained=null;String prompt="Create a short FRIDAY morning briefing. Keep each English RSS headline exactly unchanged. Under each headline write a useful explanation of 3-5 short lines in natural Telugu-English mix (Tenglish), explain only what the headline itself establishes. Do not infer motives, outcomes, identities, dates, causes, or consequences. If the headline does not provide enough detail, explicitly say that the headline alone does not provide more context. Never invent facts to fill 3-5 lines. Put the original article URL as a simple clickable Read link directly below the explanation. Keep Telangana and India sections. At the end show Saved Schedule and reproduce every saved task and time exactly from the user request. If there are no tasks, say No saved tasks. Do not add a long greeting or extra commentary.\\n\\nUSER REQUEST AND SAVED SCHEDULE:\\n"+question+"\\n\\nRSS HEADLINES:\\n"+headlines; if(!geminiKey.isEmpty()){try{explained=requestGemini(prompt,geminiKey);}catch(Exception ignored){}}if(isProviderFailure(explained)){String cloudAccount=getPreferences(0).getString("cloudflare_account_id","");String cloudToken=getPreferences(0).getString("cloudflare_token","");if(!cloudAccount.isEmpty()&&!cloudToken.isEmpty()){try{explained=requestCloudflare(prompt,cloudAccount,cloudToken);}catch(Exception ignored){}}}if(isProviderFailure(explained)&&!routerKey.isEmpty()){try{explained=requestOpenRouter(prompt,routerKey);}catch(Exception ignored){}}final String result=isProviderFailure(explained)?headlines:explained;runOnUiThread(()->{if(requestGeneration==conversationGeneration)reply(result);});return;}runOnUiThread(()->reply("Live news RSS feeds are currently unavailable. I will not invent headlines. Please check your internet connection and try again."));return;}
  String answer=null;
  String geminiFailure="";
  if(!geminiKey.isEmpty()){try{answer=requestGemini(question,geminiKey);if(isProviderFailure(answer))geminiFailure=answer;else lastProviderError="Gemini: connected successfully.";}catch(Exception error){geminiFailure="Gemini exception: "+safeProviderError(error);answer="Gemini request failed: "+geminiFailure;}}else{geminiFailure="Gemini API key is not configured.";answer="Gemini request failed: "+geminiFailure;}
  String cloudFailure="";
  if(isProviderFailure(answer)){
   String cloudAccount=getPreferences(0).getString("cloudflare_account_id","");String cloudToken=getPreferences(0).getString("cloudflare_token","");
   if(!cloudAccount.isEmpty()&&!cloudToken.isEmpty()){try{String cloudAnswer=requestCloudflare(question,cloudAccount,cloudToken);if(!isProviderFailure(cloudAnswer)){answer=cloudAnswer;lastProviderError="Cloudflare: connected successfully."; }else{cloudFailure=cloudAnswer;}}catch(Exception error){cloudFailure="Cloudflare exception: "+safeProviderError(error);}}
   else cloudFailure="Cloudflare credentials are not configured.";
  }
  if(isProviderFailure(answer)&&!routerKey.isEmpty()){try{String routerAnswer=requestOpenRouter(question,routerKey);if(!isProviderFailure(routerAnswer)){answer=routerAnswer;lastProviderError="OpenRouter: connected successfully."; }else{answer=routerAnswer;lastProviderError="OpenRouter: "+routerAnswer+"; Cloudflare: "+cloudFailure+"; Gemini: "+geminiFailure;}}catch(Exception error){answer="OpenRouter request failed: "+safeProviderError(error);lastProviderError="OpenRouter exception: "+safeProviderError(error)+"; Cloudflare: "+cloudFailure+"; Gemini: "+geminiFailure;}}
  if(isProviderFailure(answer)){lastProviderError="All providers unavailable. Gemini: "+geminiFailure+"; Cloudflare: "+cloudFailure+"; OpenRouter: "+(routerKey.isEmpty()?"API key is not configured.":answer);answer="I can't answer right now. Please try again later.";}
  final String result=answer;
  try{synchronized(historyLock){if(requestGeneration==conversationGeneration&&result!=null&&!result.startsWith("Cloud AI providers are unavailable")&&!result.startsWith("Gemini request failed")&&!result.startsWith("OpenRouter request failed")&&!result.startsWith("AI request failed")){conversationHistory.add(new org.json.JSONObject().put("role","user").put("parts",new org.json.JSONArray().put(new org.json.JSONObject().put("text",question))));conversationHistory.add(new org.json.JSONObject().put("role","model").put("parts",new org.json.JSONArray().put(new org.json.JSONObject().put("text",result))));while(conversationHistory.size()>100)conversationHistory.remove(0);persistConversationHistory();}}}catch(Exception ignored){}
  runOnUiThread(()->{if(requestGeneration==conversationGeneration)reply(result);});
  if(result!=null&&!result.startsWith("Cloud AI providers are unavailable")&&!result.startsWith("Gemini request failed")&&!result.startsWith("OpenRouter request failed")&&!result.startsWith("AI request failed")&&!geminiKey.isEmpty())extractLongTermMemory(question,result,geminiKey);
 });}
 String safeProviderError(Throwable error){String message=error==null?"Unknown error":error.getMessage();if(message==null||message.trim().isEmpty())message=error==null?"Unknown error":error.getClass().getSimpleName();message=message.replaceAll("(?i)(key|authorization|bearer)\\s*[:=]\\s*[^ ,;]+","$1=[redacted]").replaceAll("[\\r\\n]+"," ").trim();return message.length()>350?message.substring(0,350):message;}
 boolean isLiveInfoRequest(String question){String q=question==null?"":question.toLowerCase(Locale.ROOT);return q.contains("weather")||q.contains("forecast")||q.contains("temperature")||q.contains("news")||q.contains("headline")||q.contains("current affairs")||q.contains("latest")||q.contains("today")||q.contains("right now")||q.contains("currently");}
 boolean isNewsRequest(String question){String q=question==null?"":question.toLowerCase(Locale.ROOT);return q.contains("news")||q.contains("headlines")||q.contains("current affairs");}
 boolean isProviderFailure(String value){if(value==null||value.trim().isEmpty())return true;String v=value.trim().toLowerCase(Locale.ROOT);return v.startsWith("gemini request failed")||v.startsWith("gemini could not respond")||v.startsWith("openrouter request failed")||v.startsWith("openrouter could not respond")||v.startsWith("ai request failed")||v.startsWith("gemini live search")||v.startsWith("error:");}
 String requestGemini(String question,String key)throws Exception{
  java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent").openConnection();
  c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("x-goog-api-key",key);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setDoOutput(true);
  org.json.JSONArray contents=new org.json.JSONArray();synchronized(historyLock){int historyStart=Math.max(0,conversationHistory.size()-40);for(int historyIndex=historyStart;historyIndex<conversationHistory.size();historyIndex++)contents.put(conversationHistory.get(historyIndex));}contents.put(new org.json.JSONObject().put("role","user").put("parts",new org.json.JSONArray().put(new org.json.JSONObject().put("text",question))));
  org.json.JSONObject body=new org.json.JSONObject().put("contents",contents);boolean briefing=question!=null&&question.contains("Create a short FRIDAY morning briefing.");if(!briefing)body.put("tools",new org.json.JSONArray().put(new org.json.JSONObject().put("google_search",new org.json.JSONObject())));FridayPersonality.apply(body, language);body.getJSONObject("systemInstruction").getJSONArray("parts").put(new org.json.JSONObject().put("text",FridayMemory.context(this)));body.getJSONObject("systemInstruction").getJSONArray("parts").put(new org.json.JSONObject().put("text",briefing?"For this RSS briefing, use only supplied headlines and URLs. Do not add disclaimers or claim to have opened links.":"For current news and changing facts, use Google Search grounding. Never claim live verification if no sources are returned."));
  try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}
  int code=c.getResponseCode();if(code!=200){String detail=readError(c);c.disconnect();return "Gemini request failed (HTTP "+code+")"+(detail.isEmpty()?"":": "+detail);}
  org.json.JSONObject j=new org.json.JSONObject(readBody(c));c.disconnect();org.json.JSONArray candidates=j.optJSONArray("candidates");if(candidates==null||candidates.length()==0)return "Gemini request failed (empty candidate response)";org.json.JSONObject candidate=candidates.optJSONObject(0);if(candidate==null)return "Gemini request failed (invalid candidate)";org.json.JSONObject content=candidate.optJSONObject("content");org.json.JSONArray parts=content==null?null:content.optJSONArray("parts");StringBuilder out=new StringBuilder();if(parts!=null)for(int i=0;i<parts.length();i++){String t=parts.optJSONObject(i)==null?"":parts.optJSONObject(i).optString("text","");if(!t.isEmpty()){if(out.length()>0)out.append("\n");out.append(t);}}if(out.toString().trim().isEmpty())return "Gemini request failed (no text returned)";
  org.json.JSONObject grounding=candidate.optJSONObject("groundingMetadata");if(grounding!=null){org.json.JSONArray chunks=grounding.optJSONArray("groundingChunks");java.util.LinkedHashSet<String> sources=new java.util.LinkedHashSet<>();if(chunks!=null)for(int i=0;i<chunks.length();i++){org.json.JSONObject web=chunks.optJSONObject(i)==null?null:chunks.optJSONObject(i).optJSONObject("web");if(web!=null){String url=web.optString("uri","");if(url.startsWith("http"))sources.add("["+web.optString("title","Web source")+"]("+url+")");}}if(!sources.isEmpty())out.append("\n\nSources (Google Search):\n").append(android.text.TextUtils.join("\n",sources));else if(!briefing&&isLiveInfoRequest(question))return "Gemini live search grounding unavailable (no source links returned).";}else if(!briefing&&isLiveInfoRequest(question))return "Gemini live search grounding unavailable (no grounding metadata returned).";
  return out.length()==0?"Gemini request failed (empty response)":out.toString();
 }
 String requestCloudflare(String question,String accountId,String token)throws Exception{
  java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://api.cloudflare.com/client/v4/accounts/"+accountId+"/ai/v1/chat/completions").openConnection();
  c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Authorization","Bearer "+token);c.setConnectTimeout(15000);c.setReadTimeout(45000);c.setDoOutput(true);
  org.json.JSONObject prompt=new org.json.JSONObject();FridayPersonality.apply(prompt,language);StringBuilder system=new StringBuilder();org.json.JSONArray sp=prompt.optJSONObject("systemInstruction")==null?new org.json.JSONArray():prompt.getJSONObject("systemInstruction").optJSONArray("parts");if(sp!=null)for(int i=0;i<sp.length();i++)system.append(sp.optJSONObject(i)==null?"":sp.optJSONObject(i).optString("text","")).append("\n");system.append(FridayMemory.context(this));
  if(isLiveInfoRequest(question))system.append("\nYou do not have verified live web access in this request. Never invent current weather, news, prices, or other changing facts. Clearly say when live verification is unavailable.");
  org.json.JSONArray messages=new org.json.JSONArray().put(new org.json.JSONObject().put("role","system").put("content",system.toString()));
  synchronized(historyLock){int start=Math.max(0,conversationHistory.size()-40);for(int i=start;i<conversationHistory.size();i++){org.json.JSONObject item=conversationHistory.get(i);String role=item.optString("role","user").equals("model")?"assistant":"user";org.json.JSONArray parts=item.optJSONArray("parts");StringBuilder content=new StringBuilder();if(parts!=null)for(int p=0;p<parts.length();p++)content.append(parts.optJSONObject(p)==null?"":parts.optJSONObject(p).optString("text",""));messages.put(new org.json.JSONObject().put("role",role).put("content",content.toString()));}}
  messages.put(new org.json.JSONObject().put("role","user").put("content",question));
  org.json.JSONObject body=new org.json.JSONObject().put("model","@cf/google/gemma-4-26b-a4b-it").put("messages",messages);
  try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}
  int code=c.getResponseCode();if(code!=200){String detail=readError(c);c.disconnect();return "Cloudflare request failed (HTTP "+code+")"+(detail.isEmpty()?"":": "+detail);}
  org.json.JSONObject response=new org.json.JSONObject(readBody(c));c.disconnect();org.json.JSONArray choices=response.optJSONArray("choices");if(choices==null||choices.length()==0)return "Cloudflare request failed (empty response)";org.json.JSONObject choice=choices.optJSONObject(0);org.json.JSONObject message=choice==null?null:choice.optJSONObject("message");String content=message==null?"":message.optString("content","").trim();return content.isEmpty()?"Cloudflare request failed (no text returned)":content;
 }
 String requestOpenRouter(String question,String key)throws Exception{
  java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://openrouter.ai/api/v1/chat/completions").openConnection();c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Authorization","Bearer "+key);c.setRequestProperty("HTTP-Referer","https://github.com/sameersk2808-max/FRIDAY-AI");c.setRequestProperty("X-Title","FRIDAY Android Assistant");c.setConnectTimeout(15000);c.setReadTimeout(45000);c.setDoOutput(true);
  org.json.JSONObject prompt=new org.json.JSONObject();FridayPersonality.apply(prompt, language);StringBuilder system=new StringBuilder();org.json.JSONArray sp=prompt.optJSONObject("systemInstruction")==null?new org.json.JSONArray():prompt.getJSONObject("systemInstruction").optJSONArray("parts");if(sp!=null)for(int i=0;i<sp.length();i++)system.append(sp.optJSONObject(i)==null?"":sp.optJSONObject(i).optString("text","")).append("\n");system.append(FridayMemory.context(this));
  org.json.JSONArray messages=new org.json.JSONArray().put(new org.json.JSONObject().put("role","system").put("content",system.toString()));synchronized(historyLock){int historyStart=Math.max(0,conversationHistory.size()-40);for(int historyIndex=historyStart;historyIndex<conversationHistory.size();historyIndex++){org.json.JSONObject item=conversationHistory.get(historyIndex);String role=item.optString("role","user").equals("model")?"assistant":"user";org.json.JSONArray parts=item.optJSONArray("parts");StringBuilder content=new StringBuilder();if(parts!=null)for(int i=0;i<parts.length();i++)content.append(parts.optJSONObject(i)==null?"":parts.optJSONObject(i).optString("text",""));messages.put(new org.json.JSONObject().put("role",role).put("content",content.toString()));}}
  messages.put(new org.json.JSONObject().put("role","user").put("content",question));org.json.JSONObject body=new org.json.JSONObject().put("model","openrouter/free").put("messages",messages);
  try(java.io.OutputStream o=c.getOutputStream()){o.write(body.toString().getBytes("UTF-8"));}
  int code=c.getResponseCode();if(code!=200){String detail=readError(c);c.disconnect();return "OpenRouter request failed (HTTP "+code+")"+(detail.isEmpty()?"":": "+detail);}
  org.json.JSONObject response=new org.json.JSONObject(readBody(c));c.disconnect();org.json.JSONArray choices=response.optJSONArray("choices");if(choices==null||choices.length()==0)return "OpenRouter request failed (empty response)";org.json.JSONObject choice=choices.optJSONObject(0);org.json.JSONObject message=choice==null?null:choice.optJSONObject("message");String content=message==null?"":message.optString("content","").trim();if(content.isEmpty())return "OpenRouter request failed (no text returned)";return content;
 }
 String readBody(java.net.HttpURLConnection c)throws Exception{java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();try(java.io.InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}return out.toString("UTF-8");}
 String readError(java.net.HttpURLConnection c){try{java.io.InputStream in=c.getErrorStream();if(in==null)return "";java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();try(java.io.InputStream x=in){byte[] b=new byte[2048];int n;while((n=x.read(b))!=-1)out.write(b,0,n);}String raw=out.toString("UTF-8");try{return new org.json.JSONObject(raw).optJSONObject("error").optString("message",raw);}catch(Exception e){return raw;}}catch(Exception e){return "";}}
 @JavascriptInterface public void showMemories(){runOnUiThread(()->{org.json.JSONArray a=FridayMemory.read(this);StringBuilder b=new StringBuilder();for(int i=0;i<a.length();i++)b.append("• ").append(a.optString(i)).append("\\n");new AlertDialog.Builder(this).setTitle("FRIDAY Memory ("+a.length()+")").setMessage(a.length()==0?"No saved memories yet.":b.toString()).setPositiveButton("Close",null).show();});}
 @JavascriptInterface public void clearMemories(){runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Clear FRIDAY memory?").setMessage("This deletes saved long-term facts. Chat history is kept separately.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{FridayMemory.clear(this);reply("Long-term memory cleared.");}).show());}
 void extractLongTermMemory(String question,String answer,String key){
  try{
   org.json.JSONArray contents=new org.json.JSONArray().put(new org.json.JSONObject().put("role","user").put("parts",new org.json.JSONArray().put(new org.json.JSONObject().put("text","From the USER MESSAGE ONLY, extract stable, useful facts explicitly stated by the user (long-running projects, durable preferences, communication preferences). Ignore the assistant reply completely. Never infer facts. Do not save temporary details or sensitive personal information such as health, religion, politics, sexuality, or precise location. Return ONLY a JSON array of short strings; return [] if nothing qualifies.\nUSER: "+question))));
   org.json.JSONObject req=new org.json.JSONObject().put("contents",contents);
   java.net.HttpURLConnection conn=(java.net.HttpURLConnection)new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent").openConnection();
   conn.setRequestMethod("POST");conn.setRequestProperty("Content-Type","application/json");conn.setRequestProperty("x-goog-api-key",key);conn.setConnectTimeout(10000);conn.setReadTimeout(15000);conn.setDoOutput(true);
   try(java.io.OutputStream os=conn.getOutputStream()){os.write(req.toString().getBytes("UTF-8"));}
   if(conn.getResponseCode()==200){java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();try(java.io.InputStream in=conn.getInputStream()){byte[] buf=new byte[2048];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}org.json.JSONObject response=new org.json.JSONObject(out.toString("UTF-8"));String raw=response.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim();if(raw.startsWith("```"))raw=raw.replace("```json","").replace("```","").trim();org.json.JSONArray facts=new org.json.JSONArray(raw);for(int i=0;i<facts.length();i++)FridayMemory.add(this,facts.optString(i));}
   conn.disconnect();
  }catch(Exception ignored){}
 }
 @JavascriptInterface public void handle(String s){if(s==null||s.trim().isEmpty())return;FridayDeveloperMode.record(this,"COMMAND",s);runOnUiThread(()->{if(current!=this)return;if(FridayCommandNormalizer.isStop(s)){stopService(new Intent(this,FridayVoice.class).setAction(FridayVoice.STOP));reply("Microphone stopped.");return;}String morningCommand=s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z ]"," ").replaceAll("\\s+"," ").trim();if(morningCommand.matches("^(good morning friday|good morning|morning briefing|start morning briefing)$")){reply("Good morning, sir. I am preparing your briefing.");new Handler().postDelayed(()->askAI("Start my FRIDAY morning briefing. Fetch today's latest Telangana, India and world news and current affairs. Explain the headlines in simple Telugu-English mix. Read this locally saved schedule exactly as provided; do not invent tasks or times:\\n"+FridayDailyIntelligence.tasksSummary(this)),450);return;}String greeting=s.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z ]"," ").replaceAll("\\s+"," ").trim();if(greeting.matches("^(hi|hello|hey|hi friday|hello friday|hey friday|good afternoon|good evening|good night)$")){reply(greeting.startsWith("good afternoon")?"Good afternoon! How can I help you today?":greeting.startsWith("good evening")?"Good evening! What can I help you with?":greeting.startsWith("good night")?"Good night! Your saved plan is ready whenever you need it.":"Hello! How can I help you today?");return;}String typedCommand=s.trim();
if(FridayAccess.dictationMode){
 if(typedCommand.matches("(?i)^(stop typing|stop dictation|finish typing)$")){FridayAccess.dictationMode=false;reply("Dictation stopped.");return;}
 if(FridayAccess.insertText(this,typedCommand,this::reply))return;
 reply("No supported text field is focused. Dictation remains on; focus a text box and try again.");return;
}
if(typedCommand.matches("(?i)^(start typing|start dictation|begin dictation)$")){if(FridayAccess.active==null){reply("Enable FRIDAY Accessibility before using dictation.");return;}FridayAccess.dictationMode=true;reply("Dictation on. Spoken words will be typed into the focused text field. Say stop typing to finish.");return;}
java.util.regex.Matcher typeMatch=java.util.regex.Pattern.compile("(?is)^(?:type|write|enter text|dictate)\\s+(.+)$").matcher(typedCommand);
if(typeMatch.matches()){if(!FridayAccess.insertText(this,typeMatch.group(1),this::reply))reply("No supported text field is focused. Open a text box and try again.");return;}
String memoryCommand=s.trim();String memoryQuery=memoryCommand.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]"," ").replaceAll("\\s+"," ").trim();if(memoryCommand.matches("(?i)^(remember that|remember)\\s+.+$") || memoryCommand.matches("(?i)^.+\\s+(?:gurthu|gurtu)\\s+pettuko[.! ]*$")){String fact=memoryCommand.replaceFirst("(?i)^(remember that|remember)\\s+","").replaceFirst("(?i)\\s+(?:gurthu|gurtu)\\s+pettuko[.! ]*$","").trim();if(!fact.isEmpty()){reply(FridayMemory.add(this,fact)?"I'll remember that for future conversations.":"That memory is already saved or could not be stored.");return;}}if(memoryQuery.matches("^(what do you remember(?: about me)?|what do you know about me|show(?: me)? my memories|list my memories)$")){org.json.JSONArray a=FridayMemory.read(this);StringBuilder b=new StringBuilder(a.length()==0?"I don't have any saved long-term memories yet.":"Here is what I remember:");for(int i=0;i<a.length();i++)b.append("\\n• ").append(a.optString(i));reply(b.toString());return;}if(memoryQuery.matches("^(forget everything you remember|forget all memories|clear my memory)$")){clearMemories();return;}if(memoryQuery.startsWith("forget ")){String target=memoryQuery.substring(7).trim();if(FridayMemory.deleteMatching(this,target)){reply("Matching saved memory deleted.");}else{reply("I could not find one unambiguous match. Opening Memory Manager.");manageMemories();}return;}if(memoryQuery.matches("^(manage memories|edit memories|update memories|delete a memory|delete saved memory|delete saved memories|forget a memory|update a memory|edit a memory)$")){manageMemories();return;}if(memoryQuery.matches("^(manage conversations|manage chats|new chat|start a new chat|clear chat history|clear conversation history)$")){manageConversations();return;}if(FridayPhase8.handle(this,s,this::reply))return;if(FridayPhase6.handle(this,s,this::reply))return;if(FridayPhase5.handle(this,s,this::reply))return;if(FridayTaskRunner.handle(this,s,this::reply))return;if(!routeMultiStep(s)&&!routeSingleSearch(s)&&!routeBasicEnglish(s))sHandle(FridayCommandNormalizer.normalize(s));});}
 boolean routeMultiStep(String command){
 if(command==null)return false;
 String v=command.trim().replaceAll("[,;]+"," ").replaceAll("\\s+"," ");
 java.util.regex.Matcher settings=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?settings(?:\\s+app)?\\s+(?:and\\s+)?(?:go\\s+to|open|show|search(?:\\s+for)?)\\s+(.+)$").matcher(v);
 if(settings.matches()){
  String target=settings.group(1).toLowerCase(Locale.ROOT).replaceAll("\\s+settings$","").trim();
  String action=null;
  if(target.matches("wi.?fi|wireless|internet|network"))action=android.provider.Settings.ACTION_WIFI_SETTINGS;
  else if(target.contains("bluetooth"))action=android.provider.Settings.ACTION_BLUETOOTH_SETTINGS;
  else if(target.contains("display")||target.contains("brightness"))action=android.provider.Settings.ACTION_DISPLAY_SETTINGS;
  else if(target.contains("sound")||target.contains("volume"))action=android.provider.Settings.ACTION_SOUND_SETTINGS;
  else if(target.contains("battery"))action=android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS;
  else if(target.contains("location"))action=android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS;
  else if(target.contains("notification"))action=android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS;
  else if(target.equals("apps")||target.equals("applications"))action=android.provider.Settings.ACTION_APPLICATION_SETTINGS;
  else if(target.contains("security")||target.contains("privacy"))action=android.provider.Settings.ACTION_SECURITY_SETTINGS;
  if(action==null){reply("I don't have a direct shortcut for "+target+" settings yet. Opening Settings so you can use its search.");action=android.provider.Settings.ACTION_SETTINGS;}
  try{startActivity(new Intent(action));reply("Opening "+target+" settings.");}catch(Exception e){reply("Could not open "+target+" settings on this device.");}
  return true;
 }
 java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?(youtube|chrome|google|spotify|play\\s*store|maps)\\s+(?:and\\s+)?(?:search|find)(?:\\s+(?:for|about))?\\s+(.+?)\\s+(?:and\\s+)?(?:open|play)\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd)\\s+(result|video|link|song|app|place)$").matcher(v);
 if(!m.matches())return false;
 String canonical="open "+m.group(1)+" and search "+m.group(2)+" and open "+m.group(3)+" "+m.group(4);
 return FridayAccess.executeRankedSearch(this,canonical,this::reply);
 }
 boolean routeSingleSearch(String command){
 String v=command.trim().replaceAll("[,;]+"," ").replaceAll("\\s+"," ");
 if(!v.matches("(?i)^open\\s+(youtube|chrome|google|play\\s*store)\\s+and\\s+search(?:\\s+for)?\\s+.+$"))return false;
 return FridayAccess.executeRankedSearch(this,v,this::reply);
 }
 boolean routeBasicEnglish(String command){
 String v=command.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]"," ").replaceAll("\\s+"," ").trim();
 if(v.matches("open (?:phone )?settings(?: app)?")){
 try{startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));reply("Opening settings");}catch(Exception e){reply("Settings unavailable");}return true;
 }
 if(v.matches("open (?:the )?(?:google )?calculator(?: app)?")){
 android.content.pm.PackageManager pm=getPackageManager();
 Intent calc=Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_CALCULATOR);
 try{startActivity(calc);reply("Opening calculator");return true;}catch(Exception ignored){}
 String[] packages={"com.google.android.calculator","com.android.calculator2","com.coloros.calculator","com.oppo.calculator","com.miui.calculator"};
 for(String pkg:packages){Intent launch=pm.getLaunchIntentForPackage(pkg);if(launch!=null){try{startActivity(launch);reply("Opening calculator");return true;}catch(Exception ignored){}}}
 Intent probe=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
 for(android.content.pm.ResolveInfo app:pm.queryIntentActivities(probe,0)){
 String label=app.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
 if(label.contains("calculator")){try{startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(app.activityInfo.packageName,app.activityInfo.name));reply("Opening calculator");return true;}catch(Exception ignored){}}
 }
 reply("Calculator unavailable");return true;
 }
 return false;
 }


 boolean appInstalled(String pkg){try{getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
 boolean canResolveShare(String pkg){Intent i=new Intent(Intent.ACTION_SEND).setType("image/*").setPackage(pkg);return i.resolveActivity(getPackageManager())!=null;}
 boolean canResolveStory(){Intent i=new Intent("com.instagram.share.ADD_TO_STORY").setType("image/*").setPackage("com.instagram.android");return i.resolveActivity(getPackageManager())!=null;}
 boolean notificationAccessEnabled(){try{String enabled=android.provider.Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners");return enabled!=null&&enabled.contains(getPackageName());}catch(Exception e){return false;}}
 boolean hasPhotoAccess(){if(android.os.Build.VERSION.SDK_INT>=34)return checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED||checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")==android.content.pm.PackageManager.PERMISSION_GRANTED;if(android.os.Build.VERSION.SDK_INT>=33)return checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED;return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
 void shareLatestPhoto(String target){
  boolean imageAccess=true;
  if(android.os.Build.VERSION.SDK_INT>=34){
   imageAccess=checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)==android.content.pm.PackageManager.PERMISSION_GRANTED||checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")==android.content.pm.PackageManager.PERMISSION_GRANTED;
   if(!imageAccess){pendingPhotoTarget=target;requestPermissions(new String[]{"android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VISUAL_USER_SELECTED"},47);return;}
  }else if(android.os.Build.VERSION.SDK_INT==33&&checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
   pendingPhotoTarget=target;requestPermissions(new String[]{android.Manifest.permission.READ_MEDIA_IMAGES},47);return;
  }else if(android.os.Build.VERSION.SDK_INT<33&&checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
   pendingPhotoTarget=target;requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE},47);return;
  }
  try(android.database.Cursor cur=getContentResolver().query(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,new String[]{android.provider.MediaStore.Images.Media._ID,android.provider.MediaStore.Images.Media.MIME_TYPE},null,null,android.provider.MediaStore.Images.Media.DATE_ADDED+" DESC")){
   if(cur==null||!cur.moveToFirst()){reply("Gallery lo photo dorakaledu.");return;}
   long id=cur.getLong(0);String mime=cur.getString(1);android.net.Uri photo=android.content.ContentUris.withAppendedId(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,id);
   new AlertDialog.Builder(this).setTitle("Confirm photo share").setMessage("Gallery lo latest photo ni "+(target.equals("whatsapp")?"WhatsApp Status share flow":"Instagram Story share flow")+" ki open cheyyala? Publish cheyyadaniki mundu app lo final confirmation nuvve ivvali.").setNegativeButton("Cancel",(d,b)->reply("Photo share cancelled.")).setPositiveButton("Continue",(d,b)->{
    try{Intent i;
     String contentType=mime==null?"image/*":mime;
     if(target.equals("instagram")){i=new Intent("com.instagram.share.ADD_TO_STORY");i.setDataAndType(photo,contentType);i.setPackage("com.instagram.android");}
     else{i=new Intent(Intent.ACTION_SEND);i.setType(contentType);i.putExtra(Intent.EXTRA_STREAM,photo);i.setPackage("com.whatsapp");}
     i.setClipData(android.content.ClipData.newUri(getContentResolver(),"FRIDAY latest photo",photo));
     i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
     if(i.resolveActivity(getPackageManager())==null){reply((target.equals("instagram")?"Instagram":"WhatsApp")+" does not expose a compatible share target on this device. Open the app and attach the photo manually.");return;}
     startActivity(i);reply("Share composer opened. Check the destination and tap Publish/Send yourself.");
    }catch(Exception e){reply("Target app share flow unavailable. Check that the app is installed and updated.");}
   }).show();
  }catch(Exception e){reply("Could not read the latest Gallery photo. Check photo permission.");}
 }
 String pendingPhotoTarget="";
 void requestDialerRole(){
  try{if(android.os.Build.VERSION.SDK_INT>=29){android.app.role.RoleManager rm=(android.app.role.RoleManager)getSystemService(ROLE_SERVICE);if(rm!=null&&rm.isRoleAvailable(android.app.role.RoleManager.ROLE_DIALER)&&!rm.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER)){startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER),76);reply("Android will ask whether FRIDAY can become the default phone app. Review the system prompt.");}else reply("FRIDAY already has the dialer role, or Android does not offer it.");}else reply("Default dialer role setup needs Android 10 or newer.");}catch(Exception e){reply("Could not open default dialer role request.");}
 }
 String buildSmartReply(String incoming){
  String m=incoming==null?"":incoming.toLowerCase(Locale.ROOT);
  if(m.matches("(?s).*\\b(thank you|thanks|thx)\\b.*"))return "You're welcome!";
  if(m.matches("(?s).*\\b(sorry|apologize|apologies)\\b.*"))return "No worries. Thanks for letting me know.";
  if(m.matches("(?s).*\\b(where are you|where r u|location)\\b.*"))return "I’ll share my location/update with you shortly.";
  if(m.matches("(?s).*\\b(when|what time|schedule)\\b.*"))return "I’ll check and confirm the time with you.";
  if(m.matches("(?s).*\\b(can you|could you|please)\\b.*"))return "Let me check and get back to you.";
  if(m.matches("(?s).*\\b(are you|how are you|how r u)\\b.*"))return "I’m doing well, thanks for asking. How are you?";
  return "Thanks for your message. I’ll get back to you soon.";
 }
 String generateAiSmartReply(String title,String body){
  String safeTitle=title==null?"":title;
  String safeBody=body==null?"":body;
  String prompt="You are FRIDAY, a careful personal assistant. Draft ONE concise, natural reply to the incoming message below. "+
   "Use the message context, not generic templates. Do not invent facts, feelings, availability, promises, dates, locations, or actions for the user. "+
   "If the message asks a question that the user's answer is unknown, write a polite neutral reply asking for a moment or saying they will confirm. "+
   "Do not claim the user has done something. Do not include analysis, labels, quotation marks, or multiple options. "+
   "Match the language of the incoming message (English, Telugu, Hindi, or mixed language). Keep it short and suitable for a chat. "+
   "\\nSender: "+safeTitle+"\\nIncoming message: "+safeBody+"\\nReply draft:";
  String geminiKey=getPreferences(0).getString("gemini_key","");
  String routerKey=getPreferences(0).getString("openrouter_key","");
  String answer=null;
  if(!geminiKey.isEmpty()){try{answer=requestGemini(prompt,geminiKey);}catch(Exception ignored){}}
  if(isProviderFailure(answer)){
   String account=getPreferences(0).getString("cloudflare_account_id","");
   String token=getPreferences(0).getString("cloudflare_token","");
   if(!account.isEmpty()&&!token.isEmpty()){try{answer=requestCloudflare(prompt,account,token);}catch(Exception ignored){}}
  }
  if(isProviderFailure(answer)&&!routerKey.isEmpty()){try{answer=requestOpenRouter(prompt,routerKey);}catch(Exception ignored){}}
  if(isProviderFailure(answer))return buildSmartReply(safeBody);
  answer=answer.trim().replaceAll("^(?i)(reply|draft)\\s*:\\s*","");
  answer=answer.replaceAll("^[\\\\\"'“”]+|[\\\\\"'“”]+$","");
  if(answer.length()>600)answer=answer.substring(0,600).trim();
  return answer.isEmpty()?buildSmartReply(safeBody):answer;
 }
 void handleNotificationReplyIntent(Intent intent){
  if(intent==null)return;String key=intent.getStringExtra("notification_reply_key");if(key==null||key.isEmpty())return;
  String title=intent.getStringExtra("notification_reply_title");String body=intent.getStringExtra("notification_reply_text");
  intent.removeExtra("notification_reply_key");
  reply("Preparing an AI reply suggestion…");
  aiExecutor.execute(()->{
   String suggested=generateAiSmartReply(title,body);
   runOnUiThread(()->showNotificationReplyDialog(key,title,body,suggested));
  });
 }
 void showNotificationReplyDialog(String key,String title,String body,String suggested){
  if(isFinishing()||isDestroyed())return;
  android.widget.EditText draft=new android.widget.EditText(this);
  draft.setText(suggested);draft.setMinLines(2);draft.setMaxLines(5);
  draft.setSelection(draft.getText().length());
  android.widget.LinearLayout panel=new android.widget.LinearLayout(this);
  panel.setOrientation(android.widget.LinearLayout.VERTICAL);panel.setPadding(32,8,32,0);
  android.widget.TextView context=new android.widget.TextView(this);
  context.setText("Message: "+(title==null?"":title)+"\\n"+(body==null?"":body)+"\\n\\nAI-suggested reply (edit if needed):");
  panel.addView(context);panel.addView(draft);
  new AlertDialog.Builder(this).setTitle("FRIDAY AI Smart Reply").setView(panel)
   .setNegativeButton("Cancel",(d,b)->reply("No reply sent."))
   .setPositiveButton("Review and send",(d,b)->{
    String message=draft.getText().toString().trim();
    if(message.isEmpty()){reply("Empty reply. Nothing was sent.");return;}
    new AlertDialog.Builder(this).setTitle("Confirm sending reply")
     .setMessage("Send this exact reply?\\n\\n"+message)
     .setNegativeButton("Edit",(dd,ww)->showNotificationReplyDialog(key,title,body,message))
     .setPositiveButton("Send",(dd,ww)->{boolean sent=FridayNotificationListener.sendConfirmedReply(key,message);reply(sent?"Confirmed reply sent.":"This notification no longer supports direct reply. Open the app to reply manually.");})
     .show();
   }).show();
 }

 boolean socialCommand(String original){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^call(?:\\s+to)?\\s+(.+?)\\s+on\\s+whatsapp$").matcher(original.trim());
  if(m.matches()){openContactOrNumber("WhatsApp call",m.group(1),"");return true;}
  m=java.util.regex.Pattern.compile("(?i)^call(?:\\s+to)?\\s+(?!.*\\s+and\\s+ask\\b)(?!.*\\s+on\\s+whatsapp$)(.+)$").matcher(original.trim());
  if(m.matches()){startPhoneCall(m.group(1).trim());return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:message|text|send message to)\\s+(.+?)\\s+on\\s+whatsapp(?:\\s+(?:saying|message)\\s+(.+))?$").matcher(original.trim());
  if(m.matches()){openContactOrNumber("WhatsApp message",m.group(1),m.group(2)==null?"":m.group(2));return true;}
  // Natural speech variants: "open WhatsApp chat of X" and
  // "send a msg to X <message> in WhatsApp". Always show the existing
  // confirmation dialog and leave the final Send action to the user.
  m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?whatsapp\\s+(?:chat|conversation)\\s+(?:of|with)\\s+(.+)$").matcher(original.trim());
  if(m.matches()){openContactOrNumber("WhatsApp chat",m.group(1).trim(),"");return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+whatsapp\\s+and\\s+)?send\\s+(?:a\\s+)?(?:msg|message|text)\\s+to\\s+(.+?)\\s+(.+?)\\s+(?:in|on)\\s+whatsapp$").matcher(original.trim());
  if(m.matches()){openContactOrNumber("WhatsApp message",m.group(1).trim(),m.group(2).trim());return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:message|text|call)(?:\\s+to)?\\s+@?([a-z0-9._]{1,30})\\s+on\\s+instagram$").matcher(original.trim());
  if(m.matches()){final String user=m.group(1);new AlertDialog.Builder(this).setTitle("Open Instagram profile?").setMessage("@"+user+" — complete the message or call manually in Instagram.").setPositiveButton("Open",(d,b)->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://www.instagram.com/"+user+"/")));reply("Profile opened. Continue manually.");}catch(Exception e){reply("Could not open Instagram.");}}).setNegativeButton("Cancel",(d,b)->reply("Cancelled")).show();return true;}
  return false;
 }
 void openContactOrNumber(String action,String recipient,String body){
  String number=recipient.replaceAll("[^0-9+]","");
  if(recipient.matches("[+0-9 ()-]{7,24}")){confirmWhatsApp(action,number,body);return;}
  pendingContactAction=action;pendingContactBody=body;
  try{Intent pick=new Intent(Intent.ACTION_PICK,android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI);startActivityForResult(pick,74);reply("Choose "+recipient+" from your contacts.");}catch(Exception e){pendingContactAction="";reply("Contact picker unavailable.");}
 }
 void startPhoneCall(String recipient){
  if(recipient==null||recipient.trim().isEmpty()){reply("Whom should I call?");return;}
  String number=recipient.replaceAll("[^0-9+]","");
  if(recipient.matches("[+0-9 ()-]{7,24}")){confirmPhoneCall(recipient,number);return;}
  pendingCallRecipient=recipient.trim();
  if(android.os.Build.VERSION.SDK_INT>=23&&checkSelfPermission(android.Manifest.permission.READ_CONTACTS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS},46);return;}
  lookupAndConfirmPhoneCall(pendingCallRecipient);
 }
 void lookupAndConfirmPhoneCall(String recipient){
  if(recipient==null||recipient.trim().isEmpty())return;
  try(android.database.Cursor cur=getContentResolver().query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" LIKE ?",new String[]{"%"+recipient+"%"},android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" ASC")){
   java.util.LinkedHashMap<String,String> matches=new java.util.LinkedHashMap<>();
   if(cur!=null)while(cur.moveToNext()){String name=cur.getString(0),n=cur.getString(1);if(name!=null&&n!=null&&!n.trim().isEmpty())matches.put(name+" ("+n+")",n.replaceAll("[^0-9+]",""));}
   if(matches.isEmpty()){reply("I couldn't find "+recipient+" in your contacts.");return;}
   if(matches.size()==1){Map.Entry<String,String> e=matches.entrySet().iterator().next();confirmPhoneCall(e.getKey(),e.getValue());return;}
   String[] labels=matches.keySet().toArray(new String[0]);String[] numbers=matches.values().toArray(new String[0]);
   new AlertDialog.Builder(this).setTitle("Choose contact").setItems(labels,(d,index)->confirmPhoneCall(labels[index],numbers[index])).setNegativeButton("Cancel",(d,b)->reply("Call cancelled.")).show();
  }catch(Exception e){reply("Could not search contacts. Check FRIDAY's Contacts permission.");}
 }
 void confirmPhoneCall(String name,String number){
  new AlertDialog.Builder(this).setTitle("Confirm phone call").setMessage("Call "+name+" ("+number+")? FRIDAY will open the dialer; you must press Call to place it.").setNegativeButton("Cancel",(d,b)->reply("Call cancelled.")).setPositiveButton("Open dialer",(d,b)->{try{startActivity(new Intent(Intent.ACTION_DIAL,android.net.Uri.fromParts("tel",number,null)));reply("Dialer opened. Review the number and press Call.");}catch(Exception e){reply("Could not open the dialer.");}}).show();
 }
 void confirmWhatsApp(String action,String number,String body){
  new AlertDialog.Builder(this).setTitle(action).setMessage("Recipient: "+number+(body.isEmpty()?"":"\\nMessage: "+body)+"\\nContinue in WhatsApp?").setPositiveButton("Continue",(d,b)->{try{Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://wa.me/"+number));if(!body.isEmpty())i.setData(new android.net.Uri.Builder().scheme("https").authority("wa.me").appendPath(number).appendQueryParameter("text",body).build());startActivity(i);reply(action.equals("WhatsApp call")?"Open the contact call button in WhatsApp to finish.":"Review the chat and send manually.");}catch(Exception e){reply("Could not open WhatsApp.");}}).setNegativeButton("Cancel",(d,b)->reply("Cancelled")).show();
 }
 void sHandle(String s){String q=s.toLowerCase(Locale.ROOT);if(q.equals("accessibility settings")||q.equals("open accessibility settings")){startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));reply("Enable FRIDAY in Accessibility settings.");return;}if(FridayLiveInfo.route(this,s,this::reply))return;if(FridayMailTools.route(this,s,this::reply))return;if(FridayPhase10.route(this,s,this::reply))return;if(FridayPhase9.route(this,s,this::reply))return;if(FridayDeveloperMode.route(this,s,this::reply))return;if(routeLocalVoice(q))return;if(FridayPhase3.handle(this,s,this::reply))return;if(FridayScreen.route(s,this::reply))return;if(FridaySocial.route(this,s,this::reply))return;if(FridayDailyTools.route(this,s,this::reply))return;if(socialCommand(s))return;if(routeCommand(s,q))return;if(q.matches("(?:what(?: is|'s) )?(?:the )?(?:current )?time(?: is it)?")){reply(java.text.DateFormat.getTimeInstance().format(new Date()));return;}if(q.matches("(?:what(?: is|'s) )?(?:the )?(?:today'?s )?date(?: today)?")){reply(java.text.DateFormat.getDateInstance().format(new Date()));return;}if(FridaySelfDevelopmentClient.route(this,s,this::reply))return;if(FridayAgent.handle(this,s,this::reply))return;askAI(s);}



 boolean routeLocalVoice(String q){
 String command=q.toLowerCase(Locale.ROOT).trim();
 java.util.regex.Matcher reminder=java.util.regex.Pattern.compile("^(?:friday\\s+)?remind me to reply to (.+?) in (\\d+) (minute|minutes|min|hour|hours|hr|hrs)$",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(q.trim());
 if(reminder.matches()){
  String target=reminder.group(1).trim();long amount;
  try{amount=Long.parseLong(reminder.group(2));}catch(Exception ex){reply("Please give a valid reminder time.");return true;}
  String unit=reminder.group(3).toLowerCase(Locale.ROOT);
  long factor=(unit.startsWith("h")?3600000L:60000L);
  if(amount<1||amount>720){reply("Reminder must be between 1 and 720 minutes or hours.");return true;}
  long delay=amount*factor;
  boolean saved=FridayFollowUpReminder.schedule(this,"Reply to "+target,delay);
  reply(saved?"Follow-up reminder set for "+target+" in "+amount+" "+unit+".":"Could not schedule that reminder.");
  return true;
 }
 if(command.matches("^(friday )?(run )?(android )?(compatibility )?(check|diagnostics)$|^check friday features$")){
  StringBuilder report=new StringBuilder("FRIDAY compatibility check\\n");
  report.append("Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\\n");
  report.append("WhatsApp: ").append(appInstalled("com.whatsapp")?"installed":"not installed").append("; share target ").append(canResolveShare("com.whatsapp")?"available":"not detected").append("\\n");
  report.append("Instagram: ").append(appInstalled("com.instagram.android")?"installed":"not installed").append("; Story target ").append(canResolveStory()?"available":"not detected").append("\\n");
  report.append("Notification Access: ").append(notificationAccessEnabled()?"enabled":"not enabled").append("\\n");
  boolean dialer=false;if(android.os.Build.VERSION.SDK_INT>=29){android.app.role.RoleManager rm=(android.app.role.RoleManager)getSystemService(ROLE_SERVICE);dialer=rm!=null&&rm.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER);}
  report.append("Default dialer role: ").append(dialer?"held":"not held").append("\\n");
  report.append("Photo permission: ").append(hasPhotoAccess()?"available":"not granted").append("\\n");
  report.append("Note: this checks Android configuration only; it does not publish a Story, send a reply, or answer a live call.");
  new AlertDialog.Builder(this).setTitle("FRIDAY diagnostics").setMessage(report.toString()).setPositiveButton("OK",null).show();return true;
 }
 if(command.matches("^(share|send) (the )?(latest|newest|last) photo to (whatsapp status|whatsapp)$")){shareLatestPhoto("whatsapp");return true;}
 if(command.matches("^(share|send) (the )?(latest|newest|last) photo to (instagram story|instagram)$")){shareLatestPhoto("instagram");return true;}
 if(command.matches("^(enable|setup|set up) (incoming )?call answering$|^set friday as default dialer$")){requestDialerRole();return true;}
 if(command.matches("^(answer|pick up) (the )?(incoming )?call$")){boolean ok=FridayInCallService.answerCurrentCall();reply(ok?"Answering the incoming call.":"No answerable call is available, or FRIDAY is not the active default dialer.");return true;}
 if(command.matches("^(enable|open|setup) notification (reading|reader|access)$|^read notifications aloud$")){getSharedPreferences("friday_notifications",MODE_PRIVATE).edit().putBoolean("read_aloud",true).putBoolean("suggest_reply",true).apply();try{startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));reply("Enable FRIDAY Notification Reader in Android Notification Access. Notification reading will start after you allow it.");}catch(Exception e){reply("Could not open Notification Access settings.");}return true;}

 String v=q.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]"," ").replaceAll("\\s+"," ").trim();
 // Speech recognition can hear "turn on" as "tourn in"; normalize this
 // common transcription before matching the flashlight command.
 v=v.replaceFirst("(?i)^tourn\\s+in\\s+", "turn on ");
 if(v.matches("^(turn on|switch on|enable|on) (the )?(flashlight|torch)$|^(flashlight|torch) on$")){
  if(android.os.Build.VERSION.SDK_INT>=23){
   if(android.os.Build.VERSION.SDK_INT>=23&&checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},45);reply("Allow camera permission to control the flashlight.");return true;}
   try{android.hardware.camera2.CameraManager cm=(android.hardware.camera2.CameraManager)getSystemService(CAMERA_SERVICE);String chosen=null;for(String id:cm.getCameraIdList()){android.hardware.camera2.CameraCharacteristics ch=cm.getCameraCharacteristics(id);Boolean flash=ch.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);Integer facing=ch.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);if(Boolean.TRUE.equals(flash)&&facing!=null&&facing==android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK){chosen=id;break;}}if(chosen==null){reply("Flashlight is not available on this device.");return true;}cm.setTorchMode(chosen,true);getPreferences(0).edit().putString("friday_torch_id",chosen).putBoolean("friday_torch_on",true).apply();reply("Flashlight on.");}catch(SecurityException e){reply("Android denied flashlight permission. Check camera permission for FRIDAY.");}catch(Exception e){reply("Could not turn on flashlight.");}
  }return true;
 }
 if(v.matches("^(turn off|switch off|disable|off) (the )?(flashlight|torch)$|^(flashlight|torch) off$")){
  try{String id=getPreferences(0).getString("friday_torch_id","");if(!id.isEmpty()){android.hardware.camera2.CameraManager cm=(android.hardware.camera2.CameraManager)getSystemService(CAMERA_SERVICE);cm.setTorchMode(id,false);}getPreferences(0).edit().putBoolean("friday_torch_on",false).apply();reply("Flashlight off.");}catch(Exception e){reply("Could not turn off flashlight.");}return true;
 }
 if(v.matches("^(open|launch|start) (the )?(camera|camera app)$")){
  try{Intent camera=new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);if(camera.resolveActivity(getPackageManager())!=null){startActivity(camera);reply("Opening camera.");}else reply("No camera app is available.");}catch(Exception e){reply("Could not open camera.");}return true;
 }
 if(v.matches("^(turn on|switch on|enable) (the )?wifi$|^(wifi|wi fi) on$")){
  FridayAccess a=FridayAccess.active;
  boolean ok=a!=null&&a.control("open quick settings");
  if(ok)reply("Quick Settings opened. Tap the Wi-Fi tile to turn it on; Android does not allow FRIDAY to silently toggle Wi-Fi.");
  else try{startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS));reply("Wi-Fi settings opened. Turn Wi-Fi on there.");}catch(Exception e){reply("Could not open Wi-Fi settings.");}
  return true;
 }
 if(v.matches("^(turn on|switch on|enable) (the )?mobile data$|^(mobile data|data) on$")){
  try{startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS));reply("Wireless settings opened. Turn Mobile data on there; Android restricts direct toggling for ordinary apps.");}
  catch(Exception e){reply("Could not open mobile network settings.");}
  return true;
 }
 if(v.matches("^(turn on|switch on|enable) (the )?(airplane|flight) mode$|^(airplane|flight) mode on$")){
  try{startActivity(new Intent(android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS));reply("Airplane Mode settings opened. Review and switch it on there; Android blocks silent changes by ordinary apps.");}
  catch(Exception e){reply("Could not open Airplane Mode settings.");}
  return true;
 }
 if(v.matches("^(open|show) (the )?(quick settings|quick panel|control center)$")){
  FridayAccess a=FridayAccess.active;boolean ok=a!=null&&a.control("open quick settings");reply(ok?"Opening Quick Settings.":"Quick Settings action failed. Enable FRIDAY Accessibility and try again.");return true;
 }
 if(v.matches("^(battery|battery level|battery percentage|what is my battery percentage|what is the battery percentage|what is my battery level|what is the battery level|how much battery is left|how much battery do i have|battery entha|battery enta|battery kitni hai|battery percentage|బ్యాటరీ ఎంత|బ్యాటరీ ఎంత ఉంది|बैटरी कितनी है)$")){
 android.os.BatteryManager bm=(android.os.BatteryManager)getSystemService(BATTERY_SERVICE);
 int level=bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
 reply(level>=0&&level<=100?"Battery is at "+level+" percent.":"Battery level unavailable.");return true;
 }
 java.util.regex.Matcher open=java.util.regex.Pattern.compile("^(?:open |ఓపెన్ చేయి |తెరువు )?(.+?)(?: app)? (?:open|open cheyyi|open chey|open cheyi|open cheyyandi|kholo|తెరువు|ఓపెన్ చేయి|ఓపెన్ చెయ్యి|खोलो)$").matcher(v);
 if(open.matches()){
 String name=open.group(1).trim();
 if(name.matches("[a-z][a-z0-9 ]*")&&!name.equals("battery")){
 return routeCommand("open "+name,"open "+name);
 }
 }
 String app=null;
 if(v.matches("^(youtube|youtube app) (open|open cheyyi|open chey|open cheyi|open cheyyandi|khol[o]?|తెరువు|ఓపెన్ చేయి|ఓపెన్ చెయ్యి)$")||v.equals("యూట్యూబ్ ఓపెన్ చేయి"))app="com.google.android.youtube";
 else if(v.matches("^(chrome|chrome app) (open|open cheyyi|open chey|open cheyi|open cheyyandi|kholo|తెరువు|ఓపెన్ చేయి|ఓపెన్ చెయ్యి)$"))app="com.android.chrome";
 if(app==null)return false;
 Intent launch=getPackageManager().getLaunchIntentForPackage(app);
 if(launch==null)reply("App not found.");
 else try{startActivity(launch);reply("Opening "+(app.equals("com.android.chrome")?"Chrome":"YouTube"));}catch(Exception e){reply("Could not open app.");}
 return true;
 }
 boolean routeAppSearch(String command){
 command=command.trim().replaceFirst("(?i)^youtube\\s+search\\s+","search on youtube for ");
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
 i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://play.google.com/store/search?q="+encoded+"&c=apps")).setPackage("com.android.vending");break;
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
 try{startActivity(i);reply("Searching "+app+" for "+term);}catch(Exception primary){
  if(app.equals("playstore")){
   try{Intent market=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("market://search?q="+encoded+"&c=apps")).setPackage("com.android.vending");startActivity(market);reply("Opening Play Store search for "+term+".");}
   catch(Exception secondary){try{Intent fallback=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://play.google.com/store/search?q="+encoded+"&c=apps"));startActivity(fallback);reply("Opening Play Store search web page for "+term+".");}catch(Exception last){reply("Play Store search could not be opened.");}}
  }else{reply("Search is unavailable for "+app+". Check if the app is installed.");}
 }
 return true;
 }catch(Exception e){reply("Could not start search in "+app+".");}
 return true;
 }
 boolean routeCommand(String original,String q){
 if(routeAppSearch(original))return true;
 if(q.startsWith("search for ")){String term=original.substring(11).trim();if(!term.isEmpty()){try{startActivity(new Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY,term));reply("Searching Google");}catch(Exception e){reply("Search unavailable");}}return true;}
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
 void reply(String s){if(Looper.myLooper()!=Looper.getMainLooper()){runOnUiThread(()->reply(s));return;}if(current!=this||w==null)return;FridayDeveloperMode.record(this,"REPLY",s);w.evaluateJavascript("show("+org.json.JSONObject.quote(s)+")",null);String spoken=s.replaceAll("(?m)^\\[([^\\]]+)\\]\\(https?://[^)]+\\)$","$1").replaceAll("(?m)^Read Full Article: https?://\\S+$","").replaceAll("https?://\\S+","");if(FridayVoice.active&&FridayVoice.instance!=null){if(!s.equals("Thinking…"))FridayVoice.instance.say(spoken);}else if(t!=null&&!s.equals("Thinking…"))t.speak(spoken,TextToSpeech.QUEUE_FLUSH,null,"friday");}

  @JavascriptInterface public void checkOpenRouterUsage(){
   runOnUiThread(()->reply("Checking OpenRouter usage…"));
   new Thread(()->{
    String key=getPreferences(0).getString("openrouter_key","");
    String report=FridayProviderMonitor.checkOpenRouter(key);
    runOnUiThread(()->{
     if(current!=this)return;
     new AlertDialog.Builder(this).setTitle("OpenRouter Usage").setMessage(report).setPositiveButton("OK",null).show();
    });
   }).start();
  }
  @JavascriptInterface public void openDeveloperTools(){runOnUiThread(()->new AlertDialog.Builder(this).setTitle("FRIDAY Developer Tools").setMessage(FridayDeveloperMode.report(this)+"\n\nRECENT ACTIVITY\n"+FridayDeveloperMode.logs(this)).setPositiveButton("Refresh", (d,b)->openDeveloperTools()).setNeutralButton("Clear logs",(d,b)->{FridayDeveloperMode.clear(this);reply("Developer activity logs cleared.");}).setNegativeButton("Close",null).show());}
 @JavascriptInterface public void checkForUpdates(){FridayUpdater.checkAndInstall(this,this::reply);}
 @JavascriptInterface public boolean getAutoUpdate(){return getPreferences(0).getBoolean("friday_auto_update",false);}
 @JavascriptInterface public void setAutoUpdate(boolean enabled){getPreferences(0).edit().putBoolean("friday_auto_update",enabled).apply();reply(enabled?"Automatic update preference enabled. FRIDAY will still require Android's installer confirmation and a verified signed update.":"Automatic update preference disabled. FRIDAY must ask before starting an update.");}
 @JavascriptInterface public void pairDevice(String serviceUrl,String pairingCode){
  String base=serviceUrl==null?"":serviceUrl.trim().replaceAll("/+$","");
  String code=pairingCode==null?"":pairingCode.trim();
  if(!base.startsWith("https://")||base.length()>500||!code.matches("\\d{8}")){reply("Enter a valid HTTPS service URL and 8-digit pairing code.");return;}
  new Thread(()->{
   javax.net.ssl.HttpsURLConnection conn=null;
   try{
    String deviceId=getPreferences(0).getString("friday_device_id","");
    if(deviceId.isEmpty()){deviceId=java.util.UUID.randomUUID().toString();getPreferences(0).edit().putString("friday_device_id",deviceId).apply();}
    conn=(javax.net.ssl.HttpsURLConnection)new java.net.URL(base+"/v1/pair").openConnection();
    conn.setRequestMethod("POST");conn.setConnectTimeout(12000);conn.setReadTimeout(12000);conn.setDoOutput(true);
    conn.setRequestProperty("Content-Type","application/json");
    org.json.JSONObject payload=new org.json.JSONObject().put("pairing_code",code).put("device_id",deviceId);
    try(java.io.OutputStream os=conn.getOutputStream()){os.write(payload.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    int status=conn.getResponseCode();java.io.InputStream stream=status>=200&&status<300?conn.getInputStream():conn.getErrorStream();
    java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();if(stream!=null){try(java.io.InputStream in=stream){byte[] b=new byte[2048];int n;while((n=in.read(b))!=-1&&buffer.size()<16384)buffer.write(b,0,n);}}
    org.json.JSONObject result=new org.json.JSONObject(buffer.toString("UTF-8"));
    if(status<200||status>=300)throw new java.io.IOException(result.optString("error","Pairing failed"));
    String token=result.optString("device_token","");
    if(token.length()<32)throw new java.io.IOException("The service returned an invalid device token.");
    FridaySecureStore.saveDeviceToken(this,token);
    getSharedPreferences("friday_pairing",MODE_PRIVATE).edit().putString("service_url",base).apply();
    runOnUiThread(()->reply("This device is paired securely."));
   }catch(Exception e){String message=e.getMessage()==null?"Pairing failed":e.getMessage();runOnUiThread(()->reply("Pairing failed: "+message));}
   finally{if(conn!=null)conn.disconnect();}
  }).start();
 }
 @JavascriptInterface public boolean isDevicePaired(){try{return !FridaySecureStore.readDeviceToken(this).isEmpty();}catch(Exception e){return false;}}
 @JavascriptInterface public void unpairDevice(){FridaySecureStore.clearDeviceToken(this);getSharedPreferences("friday_pairing",MODE_PRIVATE).edit().remove("service_url").apply();reply("This device's saved pairing credential was cleared.");}

}
