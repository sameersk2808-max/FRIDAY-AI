package com.friday.ai;
import android.accessibilityservice.*;
import android.view.accessibility.*;
import android.graphics.*;
import android.os.*;
import java.util.*;
import java.util.function.Consumer;
public final class FridayScreen {
 static final Handler h=new Handler(Looper.getMainLooper());
 static String norm(CharSequence s){return s==null?"":s.toString().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]"," ").replaceAll("\\s+"," ").trim();}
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
  if(matches.size()!=1){reply.accept(matches.isEmpty()?"No exact screen match for "+target:"Multiple screen matches; no tap performed.");return;}
  String pkg=String.valueOf(root.getPackageName()),before=signature(root);boolean ok=click(matches.get(0));if(!ok){reply.accept("Screen tap rejected.");return;}
  h.postDelayed(()->{AccessibilityNodeInfo after=a.getRootInActiveWindow();if(after!=null&&!self(after)&&(!pkg.equals(String.valueOf(after.getPackageName()))||!before.equals(signature(after))))reply.accept("Tap accepted; screen changed.");else reply.accept("Tap accepted; screen change not verified.");},1000);
 }
 static String signature(AccessibilityNodeInfo root){List<AccessibilityNodeInfo> ns=new ArrayList<>();walk(root,ns,0);StringBuilder b=new StringBuilder();for(AccessibilityNodeInfo n:ns)if(n.isVisibleToUser())b.append(n.getViewIdResourceName()).append('|').append(label(n)).append(';');return b.toString();}
 static void scroll(boolean forward,Consumer<String> reply){FridayAccess a=FridayAccess.active;if(a==null){reply.accept("Enable FRIDAY accessibility first.");return;}AccessibilityNodeInfo root=a.getRootInActiveWindow();if(root==null||self(root)){reply.accept("No external app screen available.");return;}List<AccessibilityNodeInfo> ns=new ArrayList<>();walk(root,ns,0);String before=signature(root);int action=forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;for(AccessibilityNodeInfo n:ns)if(usable(n)&&n.isScrollable()&&n.performAction(action)){h.postDelayed(()->{AccessibilityNodeInfo r=a.getRootInActiveWindow();reply.accept(r!=null&&!before.equals(signature(r))?"Scroll accepted; screen changed.":"Scroll accepted; change not verified.");},800);return;}reply.accept("No scrollable element accepted the action.");}
 static boolean route(String command,Consumer<String> reply){String q=command.trim().replaceAll("\\s+"," ");if(q.matches("(?i)^(describe (the )?(screen|this screen)|what is on (my |the )?screen|read (the |my )?screen)$")){describe(reply);return true;}java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:tap|click) (?:on )?(.+)$").matcher(q);if(m.matches()){tap(m.group(1),reply);return true;}if(q.matches("(?i)^scroll (down|up)$")){scroll(q.toLowerCase(Locale.ROOT).endsWith("down"),reply);return true;}return false;}
}