package com.friday.ai;
import android.accessibilityservice.*;
import android.view.accessibility.*;
import android.graphics.*;
import android.os.*;
import java.util.*;
import java.util.function.Consumer;
public final class FridayScreen {
 static final Handler h=new Handler(Looper.getMainLooper());
 static String norm(CharSequence s){return s==null?"":s.toString().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]"," ").replaceAll("\\s+"," ").trim();}
 static void walk(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>35||out.size()>=600)return;out.add(n);for(int i=0;i<n.getChildCount();i++)walk(n.getChild(i),out,depth+1);}
 static boolean usable(AccessibilityNodeInfo n){return n.isVisibleToUser()&&n.isEnabled();}
 static boolean self(AccessibilityNodeInfo n){String p=String.valueOf(n.getPackageName());return p.equals("com.friday.ai")||p.equals("com.android.systemui")||p.contains("inputmethod");}
 static String label(AccessibilityNodeInfo n){String t=String.valueOf(n.getText()==null?"":n.getText()).trim(),d=String.valueOf(n.getContentDescription()==null?"":n.getContentDescription()).trim();return t.isEmpty()?d:t;}
 static void describe(Consumer<String> reply){
  FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY accessibility first.");return;}
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null||self(root)){reply.accept("No external app screen available.");return;}
  List<AccessibilityNodeInfo> nodes=new ArrayList<>();walk(root,nodes,0);LinkedHashSet<String> labels=new LinkedHashSet<>();int buttons=0;
  for(AccessibilityNodeInfo n:nodes)if(usable(n)){String s=label(n);if(!s.isEmpty()&&s.length()<=120)labels.add(s);if(n.isClickable()&&!s.isEmpty())buttons++;}
  String prefix="Screen: "+root.getPackageName()+". "+buttons+" labeled clickable elements. ";
  if(android.os.Build.VERSION.SDK_INT<30){reply.accept(prefix+String.join("; ",labels));return;}
  a.takeScreenshot(android.view.Display.DEFAULT_DISPLAY,a.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
   public void onFailure(int e){reply.accept(prefix+"Screenshot unavailable; accessibility text: "+String.join("; ",labels));}
   public void onSuccess(AccessibilityService.ScreenshotResult r){
    Bitmap hw=null,b=null;try{hw=Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(),r.getColorSpace());if(hw!=null)b=hw.copy(Bitmap.Config.ARGB_8888,false);}finally{if(hw!=null)hw.recycle();r.getHardwareBuffer().close();}
    if(b==null){reply.accept(prefix+String.join("; ",labels));return;}final Bitmap image=b;
    com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS).process(com.google.mlkit.vision.common.InputImage.fromBitmap(image,0)).addOnSuccessListener(t->{for(com.google.mlkit.vision.text.Text.TextBlock block:t.getTextBlocks())for(com.google.mlkit.vision.text.Text.Line line:block.getLines()){String s=line.getText().trim();if(!s.isEmpty()&&s.length()<=120)labels.add(s);}reply.accept(prefix+String.join("; ",new ArrayList<>(labels).subList(0,Math.min(15,labels.size()))));}).addOnFailureListener(e->reply.accept(prefix+String.join("; ",labels))).addOnCompleteListener(t->image.recycle());
   }
  });
 }
 static boolean click(AccessibilityNodeInfo n){for(AccessibilityNodeInfo p=n;p!=null;p=p.getParent())if(p.isClickable()&&p.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;return false;}
 static void tap(String target,Consumer<String> reply){
  FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY accessibility first.");return;}
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null||self(root)){reply.accept("No external app screen available.");return;}
  List<AccessibilityNodeInfo> nodes=new ArrayList<>();walk(root,nodes,0);List<AccessibilityNodeInfo> matches=new ArrayList<>();
  for(AccessibilityNodeInfo n:nodes)if(usable(n)&&norm(label(n)).equals(norm(target)))matches.add(n);
  if(matches.isEmpty()){ocrTap(a,root,target,reply);return;}
  if(matches.size()!=1){reply.accept("Multiple screen matches; no tap performed.");return;}
  String pkg=String.valueOf(root.getPackageName()),before=signature(root);boolean ok=click(matches.get(0));if(!ok){reply.accept("Screen tap rejected.");return;}
  h.postDelayed(()->{AccessibilityNodeInfo after=a.getRootInActiveWindow();if(after!=null&&!self(after)&&(!pkg.equals(String.valueOf(after.getPackageName()))||!before.equals(signature(after))))reply.accept("Tap accepted; screen changed.");else reply.accept("Tap accepted; screen change not verified.");},1000);
 }
 static void ocrTap(FridayAccess a,AccessibilityNodeInfo root,String target,Consumer<String> reply){
  if(Build.VERSION.SDK_INT<30){reply.accept("OCR tap needs Android 11 or newer.");return;}
  String wanted=norm(target),before=signature(root),pkg=String.valueOf(root.getPackageName());
  if(wanted.isEmpty()){reply.accept("No text target.");return;}
  a.takeScreenshot(android.view.Display.DEFAULT_DISPLAY,a.getMainExecutor(),new AccessibilityService.TakeScreenshotCallback(){
   public void onFailure(int e){reply.accept("OCR screenshot unavailable.");}
   public void onSuccess(AccessibilityService.ScreenshotResult r){
    Bitmap hw=null,b=null;try{hw=Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(),r.getColorSpace());if(hw!=null)b=hw.copy(Bitmap.Config.ARGB_8888,false);}catch(Exception e){reply.accept("OCR screenshot unavailable.");return;}finally{if(hw!=null)hw.recycle();r.getHardwareBuffer().close();}
    if(b==null){reply.accept("OCR screenshot unavailable.");return;}final Bitmap image=b;
    int width=image.getWidth(),height=image.getHeight();
    if(wanted.codePoints().anyMatch(ch->Character.UnicodeBlock.of(ch)==Character.UnicodeBlock.TELUGU)){
     TeluguOcr.find(a,image,wanted,hits->{try{dispatchOcr(a,pkg,before,hits,width,height,reply);}finally{image.recycle();}},e->{image.recycle();reply.accept(e);});
     return;
    }
    com.google.mlkit.vision.text.TextRecognizer recognizer=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
    recognizer.process(com.google.mlkit.vision.common.InputImage.fromBitmap(image,0)).addOnSuccessListener(t->{
     List<Rect> hits=new ArrayList<>();for(com.google.mlkit.vision.text.Text.TextBlock block:t.getTextBlocks())for(com.google.mlkit.vision.text.Text.Line line:block.getLines())for(com.google.mlkit.vision.text.Text.Element e:line.getElements())if(norm(e.getText()).equals(wanted)&&e.getBoundingBox()!=null)hits.add(e.getBoundingBox());
     if(hits.isEmpty())for(com.google.mlkit.vision.text.Text.TextBlock block:t.getTextBlocks())for(com.google.mlkit.vision.text.Text.Line line:block.getLines())if(norm(line.getText()).equals(wanted)&&line.getBoundingBox()!=null)hits.add(line.getBoundingBox());
     dispatchOcr(a,pkg,before,hits,width,height,reply);
    }).addOnFailureListener(e->reply.accept("OCR recognition failed.")).addOnCompleteListener(t->{image.recycle();recognizer.close();});
   }
  });
 }
 static void dispatchOcr(FridayAccess a,String pkg,String before,List<Rect> hits,int width,int height,Consumer<String> reply){
     AccessibilityNodeInfo current=a.getRootInActiveWindow();
     if(hits.size()!=1||current==null||self(current)||!before.equals(signature(current))){reply.accept("OCR target missing, ambiguous, or screen changed; no tap.");return;}
     Rect box=hits.get(0);if(!box.intersect(0,0,width,height)||box.isEmpty()){reply.accept("Invalid OCR bounds; no tap.");return;}
     Path p=new Path();p.moveTo(box.exactCenterX(),box.exactCenterY());GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,80)).build();
     boolean accepted=a.dispatchGesture(g,new AccessibilityService.GestureResultCallback(){public void onCompleted(GestureDescription gesture){h.postDelayed(()->{AccessibilityNodeInfo after=a.getRootInActiveWindow();reply.accept(after!=null&&!self(after)&&(!pkg.equals(String.valueOf(after.getPackageName()))||!before.equals(signature(after)))?"OCR tap completed; screen changed.":"OCR tap completed; change not verified.");},1000);}public void onCancelled(GestureDescription gesture){reply.accept("OCR tap cancelled.");}},h);
     if(!accepted)reply.accept("OCR tap rejected.");
 }

 static String signature(AccessibilityNodeInfo root){List<AccessibilityNodeInfo> ns=new ArrayList<>();walk(root,ns,0);StringBuilder b=new StringBuilder();for(AccessibilityNodeInfo n:ns)if(n.isVisibleToUser())b.append(n.getViewIdResourceName()).append('|').append(label(n)).append(';');return b.toString();}
 static void swipeScroll(FridayAccess a,boolean forward,String pkg,String before,Consumer<String> reply){
  AccessibilityNodeInfo root=a.getRootInActiveWindow();
  if(root==null||self(root)||!pkg.equals(String.valueOf(root.getPackageName()))||!before.equals(signature(root))){reply.accept("Scroll screen changed before swipe; no retry.");return;}
  Rect b=new Rect();root.getBoundsInScreen(b);if(b.width()<100||b.height()<200){reply.accept("Invalid screen bounds for swipe.");return;}
  float x=b.centerX(),y1=b.top+b.height()*(forward?.75f:.30f),y2=b.top+b.height()*(forward?.30f:.75f);
  Path p=new Path();p.moveTo(x,y1);p.lineTo(x,y2);
  GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,350)).build();
  boolean ok=a.dispatchGesture(g,new AccessibilityService.GestureResultCallback(){
   public void onCompleted(GestureDescription d){h.postDelayed(()->{AccessibilityNodeInfo after=a.getRootInActiveWindow();reply.accept(after!=null&&pkg.equals(String.valueOf(after.getPackageName()))&&!before.equals(signature(after))?"Scroll gesture completed; screen changed.":"Scroll gesture completed; change not verified (page may be at boundary).");},1000);}
   public void onCancelled(GestureDescription d){reply.accept("Scroll gesture cancelled.");}
  },h);if(!ok)reply.accept("Scroll gesture rejected.");
 }
 static void scroll(boolean forward,Consumer<String> reply){
  FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY accessibility first.");return;}
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null||self(root)){reply.accept("No external app screen available.");return;}
  String before=signature(root),pkg=String.valueOf(root.getPackageName());
  if(a.control(forward?"scroll down":"scroll up")){
   h.postDelayed(()->{AccessibilityNodeInfo after=a.getRootInActiveWindow();reply.accept(after!=null&&pkg.equals(String.valueOf(after.getPackageName()))&&!before.equals(signature(after))?"Scroll completed; screen changed.":"Scroll gesture sent; screen change not verified (page may be at boundary).");},900);return;
  }
  List<AccessibilityNodeInfo> ns=new ArrayList<>();walk(root,ns,0);int action=forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
  for(AccessibilityNodeInfo n:ns)if(usable(n)&&n.isScrollable()&&n.performAction(action)){
   h.postDelayed(()->{AccessibilityNodeInfo after=a.getRootInActiveWindow();if(after!=null&&pkg.equals(String.valueOf(after.getPackageName()))&&!before.equals(signature(after)))reply.accept("Scroll accepted; screen changed.");else swipeScroll(a,forward,pkg,before,reply);},1000);return;
  }
  swipeScroll(a,forward,pkg,before,reply);
 }

 static void drag(String from,String to,Consumer<String> reply){
  FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return;}
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null||self(root)){reply.accept("No external app screen available.");return;}
  List<AccessibilityNodeInfo> nodes=new ArrayList<>();walk(root,nodes,0);List<AccessibilityNodeInfo> src=new ArrayList<>(),dst=new ArrayList<>();
  for(AccessibilityNodeInfo n:nodes)if(usable(n)){String label=norm(label(n));if(label.equals(norm(from)))src.add(n);if(label.equals(norm(to)))dst.add(n);}
  if(src.size()!=1||dst.size()!=1){reply.accept("Drag source or destination is not unique; no gesture sent.");return;}
  Rect x=new Rect(),y=new Rect();src.get(0).getBoundsInScreen(x);dst.get(0).getBoundsInScreen(y);
  if(x.isEmpty()||y.isEmpty()||x.equals(y)){reply.accept("Invalid drag bounds; no gesture sent.");return;}
  Path p=new Path();p.moveTo(x.exactCenterX(),x.exactCenterY());p.lineTo(x.exactCenterX(),x.exactCenterY()+8);p.lineTo(y.exactCenterX(),y.exactCenterY());
  boolean ok=a.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,650)).build(),new AccessibilityService.GestureResultCallback(){public void onCompleted(GestureDescription g){reply.accept("Drag gesture completed; verify the item moved in the app.");}public void onCancelled(GestureDescription g){reply.accept("Drag gesture cancelled.");}},h);
  if(!ok)reply.accept("Android rejected the drag gesture.");
 }


 static boolean focusNavigate(String direction,Consumer<String> reply){
  FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}
  AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null||self(root)){reply.accept("No external app screen available.");return true;}
  List<AccessibilityNodeInfo> all=new ArrayList<>();walk(root,all,0);List<AccessibilityNodeInfo> nodes=new ArrayList<>();
  for(AccessibilityNodeInfo n:all)if(usable(n)&&n.isFocusable()){Rect b=new Rect();n.getBoundsInScreen(b);if(!b.isEmpty())nodes.add(n);}
  if(nodes.isEmpty()){reply.accept("No visible focusable controls on this screen.");return true;}
  nodes.sort((x,y)->{Rect a1=new Rect(),b1=new Rect();x.getBoundsInScreen(a1);y.getBoundsInScreen(b1);int d=Integer.compare(a1.centerY(),b1.centerY());return d!=0?d:Integer.compare(a1.centerX(),b1.centerX());});
  AccessibilityNodeInfo current=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);if(current==null)current=root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
  int index=-1;for(int i=0;i<nodes.size();i++)if(current!=null&&nodes.get(i).equals(current)){index=i;break;}
  AccessibilityNodeInfo target=null;
  if(direction.equals("next"))target=nodes.get(index<0?0:Math.min(nodes.size()-1,index+1));
  else if(direction.equals("previous"))target=nodes.get(index<0?nodes.size()-1:Math.max(0,index-1));
  else if(current!=null){Rect cb=new Rect();current.getBoundsInScreen(cb);double best=Double.MAX_VALUE;
   for(AccessibilityNodeInfo n:nodes){if(n.equals(current))continue;Rect b=new Rect();n.getBoundsInScreen(b);int dx=b.centerX()-cb.centerX(),dy=b.centerY()-cb.centerY();boolean eligible=direction.equals("left")?dx<0:direction.equals("right")?dx>0:direction.equals("up")?dy<0:dy>0;if(!eligible)continue;double score=Math.hypot(dx,dy)+Math.abs(direction.equals("left")||direction.equals("right")?dy:dx)*1.4;if(score<best){best=score;target=n;}}
  }else target=nodes.get(0);
  if(target==null){reply.accept("No focusable control in that direction.");return true;}
  boolean ok=target.performAction(AccessibilityNodeInfo.ACTION_FOCUS);if(!ok)ok=target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
  reply.accept(ok?"Focus moved "+direction+".":"Android rejected the focus navigation.");return true;
 }
 static boolean route(String command,Consumer<String> reply){
  String q=command.trim().replaceAll("\\s+"," ");
  java.util.regex.Matcher sessionStart=java.util.regex.Pattern.compile("(?i)^start screen session(?: for (10|30|60) minutes?)?$").matcher(q);
  if(sessionStart.matches()){MainActivity a=MainActivity.current;if(a==null){reply.accept("Open FRIDAY to start a screen session.");return true;}if(FridayVision.active){reply.accept("A screen session is already active.");return true;}int mins=sessionStart.group(1)==null?30:Integer.parseInt(sessionStart.group(1));FridayVision.requestedDurationMs=mins*60L*1000L;a.toggleVision();reply.accept("Requesting screen permission for a "+mins+" minute session.");return true;}
  if(q.matches("(?i)^pause screen session$|^resume screen session$|^stop screen session$")){
   if(!FridayVision.active){reply.accept("No screen session is active.");return true;}String action=q.toLowerCase(Locale.ROOT).startsWith("pause")?"pause":q.toLowerCase(Locale.ROOT).startsWith("resume")?"resume":"stop";MainActivity a=MainActivity.current;if(a!=null){a.startService(new android.content.Intent(a,FridayVision.class).setAction(action));if(action.equals("stop"))a.setScreenKeepAwake(false);}if(action.equals("stop"))FridayVision.requestedDurationMs=0;reply.accept("Screen session "+action+" requested.");return true;
  }
  if(q.matches("(?i)^mute (?:the )?microphone$|^mute mic$|^unmute (?:the )?microphone$|^unmute mic$")){
   if(!FridayVoice.active){reply.accept("FRIDAY voice service is not active.");return true;}boolean mute=q.toLowerCase(Locale.ROOT).startsWith("mute");MainActivity a=MainActivity.current;if(a!=null)a.startService(new android.content.Intent(a,FridayVoice.class).setAction(mute?FridayVoice.MUTE:FridayVoice.UNMUTE));reply.accept(mute?"Microphone muted.":"Microphone unmuted.");return true;
  }
  if(q.matches("(?i)^(keep screen awake|prevent screen sleep)$")){if(FridayVision.active){reply.accept("Screen session already keeps the display awake across apps.");}else reply.accept("Start a screen session to keep the display awake while using other apps.");return true;}
  if(q.matches("(?i)^(allow screen sleep|stop keeping screen awake)$")){MainActivity a=MainActivity.current;if(a!=null)a.setScreenKeepAwake(false);reply.accept("Normal screen timeout restored.");return true;}
  if(q.matches("(?i)^(analyze screen with ai|ask ai about (the )?screen|what is happening on (the )?screen)$")){FridayVision.analyzeLatest(reply);return true;}
  if(q.matches("(?i)^(clear|delete) saved screen frame$")){MainActivity a=MainActivity.current;boolean ok=a!=null&&FridayVision.clearSavedFrame(a);reply.accept(ok?"Saved screen frame deleted from this device.":"Could not delete the saved screen frame.");return true;}
  if(q.matches("(?i)^(tab|next field|focus next|next control)$"))return focusNavigate("next",reply);
  if(q.matches("(?i)^(shift tab|previous field|focus previous|previous control)$"))return focusNavigate("previous",reply);
  if(q.matches("(?i)^arrow (up|down|left|right)$"))return focusNavigate(q.substring(6),reply);
  if(q.matches("(?i)^press enter$|^hit enter$")){FridayAccess a=FridayAccess.active;AccessibilityNodeInfo root=a==null?null:a.getRootInActiveWindow();AccessibilityNodeInfo field=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);boolean ok=field!=null&&field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());reply.accept(ok?"Enter key action sent.":"No focused field accepted Enter.");return true;}
  if(q.matches("(?i)^(show|enable|turn on) (ai )?(screen )?(annotations|labels)$|^annotate (the )?(screen|this screen)$")){
   FridayAccess a=FridayAccess.active;
   if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}
   FridayScreenOverlay.showAnnotations(a);reply.accept("Local screen annotations shown for visible buttons and input fields.");return true;
  }
  if(q.matches("(?i)^(hide|clear|turn off) (screen )?(annotations|labels)$|^hide annotations$")){
   FridayScreenOverlay.hide();reply.accept("Screen annotations hidden.");return true;
  }
  java.util.regex.Matcher cursor=java.util.regex.Pattern.compile("(?i)^(?:move (?:the )?(?:ai )?cursor to|point (?:the )?cursor at|highlight) (.+)$").matcher(q);
  if(cursor.matches()){
   FridayAccess a=FridayAccess.active;
   if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}
   boolean ok=FridayScreenOverlay.moveCursorTo(a,cursor.group(1).trim());
   reply.accept(ok?"AI cursor moved to the unique matching screen element.":"Cursor target was not unique or visible; no action taken.");return true;
  }

  java.util.regex.Matcher arrow=java.util.regex.Pattern.compile("(?i)^draw arrow from (.+?) to (.+)$").matcher(q);
  if(arrow.matches()){FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}boolean ok=FridayScreenOverlay.arrowBetween(a,arrow.group(1).trim(),arrow.group(2).trim());reply.accept(ok?"Arrow annotation drawn.":"Arrow targets were not unique or visible.");return true;}
  java.util.regex.Matcher circle=java.util.regex.Pattern.compile("(?i)^(?:draw )?circle around (.+)$").matcher(q);
  if(circle.matches()){FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY Accessibility first.");return true;}boolean ok=FridayScreenOverlay.circleAround(a,circle.group(1).trim());reply.accept(ok?"Circle annotation drawn.":"Circle target was not unique or visible.");return true;}
  if(q.matches("(?i)^(clear|erase) (screen )?(drawings|annotations)$")){FridayScreenOverlay.clearMarks();reply.accept("Drawing annotations cleared.");return true;}
  java.util.regex.Matcher dragMatch=java.util.regex.Pattern.compile("(?i)^drag (.+?) to (.+)$").matcher(q);
  if(dragMatch.matches()){drag(dragMatch.group(1).trim(),dragMatch.group(2).trim(),reply);return true;}

  if(q.matches("(?i)^(describe (the )?(screen|this screen)|what is on (my |the )?screen|read (the |my )?screen)$")){describe(reply);return true;}
  if(q.matches("(?i)^(back|go back|home|go home|open notifications|show notifications|open quick settings|show quick settings|open recent apps|show recent apps)$")){
   FridayAccess a=FridayAccess.active;
   if(a==null){reply.accept("Enable FRIDAY Accessibility in Android Settings first.");return true;}
   String action=q.toLowerCase(Locale.ROOT);
   boolean ok=a.control(action);
   reply.accept(ok?"System navigation action accepted: "+action+".":"Android rejected the system navigation action.");
   return true;
  }
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:tap|click) (?:on )?(.+)$").matcher(q);
  if(m.matches()){tap(m.group(1),reply);return true;}
  if(q.matches("(?i)^scroll (down|up)$")){scroll(q.toLowerCase(Locale.ROOT).endsWith("down"),reply);return true;}
  return false;
 }
}