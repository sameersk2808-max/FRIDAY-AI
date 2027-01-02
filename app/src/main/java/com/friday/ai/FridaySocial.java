package com.friday.ai;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.AudioManager;
import android.view.KeyEvent;
import java.util.Locale;
import java.util.function.Consumer;

public final class FridaySocial {
 private FridaySocial(){}
 public static boolean route(MainActivity activity,String raw,Consumer<String> reply){
  if(raw==null)return false;
  String q=raw.trim();
  String lower=q.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
  java.util.regex.Matcher m;
  m=java.util.regex.Pattern.compile("(?i)^(?:search instagram for|instagram search for|find on instagram) (.+)$").matcher(q);
  if(m.matches()){openInstagramSearch(activity,m.group(1).trim(),reply);return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:open instagram profile|open profile on instagram) @?([a-z0-9._]{1,30})$").matcher(q);
  if(m.matches()){openUrl(activity,"https://www.instagram.com/"+m.group(1)+"/","com.instagram.android",reply,"Instagram profile opened. Review it in Instagram.");return true;}
  if(lower.matches("^(?:open|launch|start) instagram and (?:copy|get) (?:the )?(?:first|1st) reel (?:link|url)$")||lower.matches("^(?:copy|get) (?:the )?(?:first|1st) instagram reel (?:link|url)$")){launch(activity,"com.instagram.android","Instagram",x->{reply.accept("Instagram opened. FRIDAY is looking for the first visible Reel and its Copy link option.");FridayAccess service=FridayAccess.active;if(service==null){reply.accept("Enable FRIDAY Accessibility. The Reel link was not copied.");return;}service.copyFirstInstagramReelLink(reply);});return true;}
  if(lower.matches("^(?:open|launch|start) instagram and (?:copy|get) (?:the )?link of (?:the )?(?:first|1st) reel$")||lower.matches("^(?:copy|get) (?:the )?link of (?:the )?(?:first|1st) instagram reel$")||lower.matches("^(?:copy|get) (?:the )?(?:first|1st) reel link$")){launch(activity,"com.instagram.android","Instagram",x->{FridayAccess service=FridayAccess.active;if(service==null){reply.accept("Enable FRIDAY Accessibility. The Reel link was not copied.");return;}service.copyFirstInstagramReelLink(reply);});return true;}
  if(lower.matches("^(?:open )?whatsapp and (?:put|set|share) (?:my )?latest photo (?:in|to) (?:my )?status$")||lower.matches("^(?:put|set|share) (?:my )?latest photo (?:in|to) (?:my )?whatsapp status$")){shareLatestPhoto(activity,"whatsapp",reply);return true;}
  if(lower.matches("^(?:open )?instagram and (?:put|set|share) (?:my )?latest photo (?:in|to) (?:my )?story$")||lower.matches("^(?:put|set|share) (?:my )?latest photo (?:in|to) (?:my )?instagram story$")){shareLatestPhoto(activity,"instagram",reply);return true;}
  if(lower.matches("^(open|launch|start) instagram$")){launch(activity,"com.instagram.android","Instagram",reply);return true;}
  if(lower.matches("^(download|save) (?:this )?(?:youtube )?(?:video|movie)$")){reply.accept("Open the video in YouTube and use its official Download option if YouTube offers it for that video and account. FRIDAY will not extract or bypass download restrictions.");return true;}
  if(lower.matches("^(open|launch|start) youtube$")){launch(activity,"com.google.android.youtube","YouTube",reply);return true;}
  if(lower.matches("^(next reel|next instagram reel|scroll to next reel)$")){gesture("com.instagram.android","next",reply,"Moving to the next Reel.","Could not control the current Instagram screen. Keep a Reel open and enable FRIDAY Accessibility.");return true;}
  if(lower.matches("^(previous reel|previous instagram reel|go to previous reel)$")){gesture("com.instagram.android","previous",reply,"Moving to the previous Reel.","Could not control the current Instagram screen. Keep a Reel open and enable FRIDAY Accessibility.");return true;}
  if(lower.matches("^(like this (reel|post)|like current instagram (reel|post))$")){confirmAction(activity,"Like this Instagram item?","like","com.instagram.android",reply);return true;}
  if(lower.matches("^(save this (reel|post)|save current instagram (reel|post))$")){confirmAction(activity,"Save this Instagram item?","save","com.instagram.android",reply);return true;}
  if(lower.matches("^(open comments|show comments)$")){clickAction("com.instagram.android","comment",reply,"Opening comments.","Could not identify a unique Comments control on the current Instagram screen.");return true;}
  if(lower.matches("^(open|show) instagram comments$")){clickAction("com.instagram.android","comment",reply,"Opening Instagram comments.","Could not identify a unique Comments control on the current Instagram screen.");return true;}
  if(lower.matches("^(open|show) youtube comments$")){clickAction("com.google.android.youtube","comment",reply,"Opening YouTube comments.","Could not identify a unique Comments control on the current YouTube screen.");return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:draft|prepare|write) (?:an? )?instagram dm to @?([a-z0-9._]{1,30}) (?:saying|that says|: )(.+)$").matcher(q);
  if(m.matches()){String user=m.group(1),message=m.group(2).trim();try{android.content.ClipboardManager cm=(android.content.ClipboardManager)activity.getSystemService(Activity.CLIPBOARD_SERVICE);if(cm!=null)cm.setPrimaryClip(android.content.ClipData.newPlainText("FRIDAY Instagram DM draft",message));Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://ig.me/m/"+user)).setPackage("com.instagram.android");if(i.resolveActivity(activity.getPackageManager())==null)i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://ig.me/m/"+user));activity.startActivity(i);reply.accept("Instagram chat opened for @"+user+". The requested message draft is copied to clipboard; paste it, review it, and press Send yourself.");}catch(Exception e){reply.accept("Could not open the Instagram chat. The message was not sent.");}return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:draft|prepare|write) (?:a )?youtube comment (?:for|about) (.+)$").matcher(q);
  if(m.matches()){activity.askAI("Prepare one concise, relevant YouTube comment about: "+m.group(1)+". Return only a draft. Do not post it.");return true;}

  if(lower.matches("^(pause|pause the) (youtube )?(video|playback)$")){media(activity,KeyEvent.KEYCODE_MEDIA_PAUSE,reply,"Pause requested.","Could not send the pause command.");return true;}
  if(lower.matches("^(resume|play|resume the|play the) (youtube )?(video|playback)$")){media(activity,KeyEvent.KEYCODE_MEDIA_PLAY,reply,"Play requested.","Could not send the play command.");return true;}
  if(lower.matches("^(next|skip) (youtube )?(video|track)$")){media(activity,KeyEvent.KEYCODE_MEDIA_NEXT,reply,"Next media requested.","Could not send the next command.");return true;}
  if(lower.matches("^(previous|back to previous) (youtube )?(video|track)$")){media(activity,KeyEvent.KEYCODE_MEDIA_PREVIOUS,reply,"Previous media requested.","Could not send the previous command.");return true;}
  if(lower.matches("^(like this youtube video|like current youtube video)$")){confirmAction(activity,"Like this YouTube video?","like","com.google.android.youtube",reply);return true;}
  if(lower.matches("^(save this youtube video|save current youtube video)$")){confirmAction(activity,"Save this YouTube video?","save","com.google.android.youtube",reply);return true;}
  m=java.util.regex.Pattern.compile("(?i)^(?:write|create|generate) (?:an? )?(instagram )?(caption|hashtags) (?:for )?(.+)$").matcher(q);
  if(m.matches()){activity.askAI("Prepare an Instagram "+m.group(2).toLowerCase(Locale.ROOT)+" for: "+m.group(3)+". Give me a concise draft only; do not publish anything.");return true;}
  if(lower.matches("^(create|start) instagram post$")){launch(activity,"com.instagram.android","Instagram",reply);reply.accept("Choose the media in Instagram. Review everything before publishing.");return true;}
  return false;
 }
 private static void shareLatestPhoto(Activity activity,String target,Consumer<String> reply){
  if(android.os.Build.VERSION.SDK_INT>=23){
   String permission=android.os.Build.VERSION.SDK_INT>=33?android.Manifest.permission.READ_MEDIA_IMAGES:android.Manifest.permission.READ_EXTERNAL_STORAGE;
   if(activity.checkSelfPermission(permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
    activity.requestPermissions(new String[]{permission},781);
    reply.accept("Please allow FRIDAY access to photos, then repeat the command. No photo was shared.");
    return;
   }
  }
  android.database.Cursor cursor=null;
  try{
   android.net.Uri collection=android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
   String[] projection={android.provider.MediaStore.Images.Media._ID};
   cursor=activity.getContentResolver().query(collection,projection,null,null,android.provider.MediaStore.Images.Media.DATE_ADDED+" DESC");
   if(cursor==null||!cursor.moveToFirst()){reply.accept("No photo was found in Gallery. Nothing was shared.");return;}
   long id=cursor.getLong(cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media._ID));
   android.net.Uri photo=android.content.ContentUris.withAppendedId(collection,id);
   Intent intent;
   if("instagram".equals(target)){
    intent=new Intent("com.instagram.share.ADD_TO_STORY");
    intent.setDataAndType(photo,"image/*");
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    intent.putExtra(Intent.EXTRA_STREAM,photo);
   }else{
    intent=new Intent(Intent.ACTION_SEND);
    intent.setType("image/*");
    intent.putExtra(Intent.EXTRA_STREAM,photo);
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    intent.setPackage("com.whatsapp");
   }
   if(intent.resolveActivity(activity.getPackageManager())==null){
    reply.accept(("instagram".equals(target)?"Instagram Story":"WhatsApp sharing")+" is unavailable. Check that the app is installed and updated.");
    return;
   }
   activity.startActivity(intent);
   reply.accept("Latest Gallery photo opened in "+("instagram".equals(target)?"Instagram Story editor":"WhatsApp share screen")+". Review the photo and choose Share/Status yourself; FRIDAY will not publish it automatically.");
  }catch(SecurityException e){reply.accept("Photo access was denied. Allow photo access in Android settings and try again.");}
  catch(Exception e){reply.accept("Could not prepare the latest Gallery photo for sharing. Nothing was published.");}
  finally{if(cursor!=null)cursor.close();}
 }
 private static void openInstagramSearch(MainActivity a,String term,Consumer<String> reply){
  String url="https://www.instagram.com/explore/search/keyword/?q="+android.net.Uri.encode(term);
  openUrl(a,url,"com.instagram.android",reply,"Instagram search opened for "+term+". Results may vary by app version; review them manually.");
 }
 private static void openUrl(MainActivity a,String url,String pkg,Consumer<String> reply,String success){
  try{Intent i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)).setPackage(pkg);if(i.resolveActivity(a.getPackageManager())==null)i=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url));a.startActivity(i);reply.accept(success);}catch(Exception e){reply.accept("Could not open that Instagram destination. Check whether Instagram is installed.");}
 }
 private static void launch(MainActivity a,String pkg,String name,Consumer<String> reply){
  try{Intent i=a.getPackageManager().getLaunchIntentForPackage(pkg);if(i==null){reply.accept(name+" app not found.");return;}a.startActivity(i);reply.accept("Opening "+name+".");}catch(Exception e){reply.accept("Could not open "+name+".");}
 }
 private static void gesture(String pkg,String direction,Consumer<String> reply,String ok,String fail){
  FridayAccess s=FridayAccess.active;boolean done=s!=null&&s.socialGesture(pkg,direction);reply.accept(done?ok:fail);
 }
 private static void clickAction(String pkg,String action,Consumer<String> reply,String ok,String fail){
  FridayAccess s=FridayAccess.active;boolean done=s!=null&&s.socialClick(pkg,action);reply.accept(done?ok:fail);
 }
 private static void confirmAction(Activity a,String title,String action,String pkg,Consumer<String> reply){
  new AlertDialog.Builder(a).setTitle("FRIDAY confirmation").setMessage(title).setNegativeButton("Cancel",(d,w)->reply.accept("Cancelled. No action taken.")).setPositiveButton("Confirm",(d,w)->clickAction(pkg,action,reply,"Action completed.","Could not identify a unique matching control. No action was taken.")).show();
 }
 private static void media(MainActivity a,int key,Consumer<String> reply,String ok,String fail){
  try{AudioManager am=(AudioManager)a.getSystemService(Activity.AUDIO_SERVICE);long now=android.os.SystemClock.uptimeMillis();KeyEvent down=new KeyEvent(now,now,KeyEvent.ACTION_DOWN,key,0);KeyEvent up=new KeyEvent(now,now,KeyEvent.ACTION_UP,key,0);if(am==null){reply.accept(fail);return;}am.dispatchMediaKeyEvent(down);am.dispatchMediaKeyEvent(up);reply.accept(ok);}catch(Exception e){reply.accept(fail);}
 }
}
