package com.friday.ai;
import android.accessibilityservice.AccessibilityService;import android.view.accessibility.*;
public class FridayAccess extends AccessibilityService {

 public static FridayAccess active;
 private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private int generation;
 public void openFirst(String app,java.util.function.Consumer<Boolean> done){
  final String pkg=app.equals("youtube")?"com.google.android.youtube":app.equals("chrome")?"com.android.chrome":app.equals("spotify")?"com.spotify.music":app.equals("playstore")?"com.android.vending":"com.google.android.apps.maps";
  final int token=++generation; final long end=android.os.SystemClock.uptimeMillis()+12000;
  Runnable poll=new Runnable(){public void run(){
   if(token!=generation){done.accept(false);return;}
   AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root!=null&&pkg.contentEquals(root.getPackageName())&&clickFirst(root,app)){done.accept(true);return;}
   if(android.os.SystemClock.uptimeMillis()>=end){done.accept(false);return;}
   handler.postDelayed(this,400);
  }};handler.postDelayed(poll,700);
 }
 private boolean clickFirst(AccessibilityNodeInfo root,String app){
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();
  collect(root,nodes,0);
  java.util.ArrayList<AccessibilityNodeInfo> candidates=new java.util.ArrayList<>();
  for(AccessibilityNodeInfo n:nodes){
   CharSequence t=n.getText(),c=n.getContentDescription();String text=((t==null?"":t.toString())+" "+(c==null?"":c.toString())).trim();
   String id=n.getViewIdResourceName();id=id==null?"":id.toLowerCase(java.util.Locale.ROOT);
   boolean match;
   if(app.equals("youtube"))match=id.endsWith("/video_title")||text.toLowerCase(java.util.Locale.ROOT).startsWith("video ");
   else if(app.equals("chrome"))match=n.getClassName()!=null&&n.getClassName().toString().contains("Link")&&!text.isEmpty()&&!text.matches("(?i)^(videos|images|news|shopping|maps|more|all)$");
   else if(app.equals("spotify"))match=id.endsWith("/title")||id.endsWith("/track_title")||id.endsWith("/item_title");
   else if(app.equals("playstore"))match=id.endsWith("/li_title")||id.endsWith("/app_title")||id.endsWith("/title");
   else match=id.endsWith("/title")||id.endsWith("/place_name");
   if(!match||text.isEmpty())continue;
   AccessibilityNodeInfo target=n;
   for(int j=0;j<4&&target!=null&&!target.isClickable();j++)target=target.getParent();
   if(target!=null&&target.isVisibleToUser()&&target.isEnabled()&&!candidates.contains(target))candidates.add(target);
  }
  if(candidates.isEmpty())return false;
  candidates.sort((x,y)->{android.graphics.Rect a=new android.graphics.Rect(),b=new android.graphics.Rect();x.getBoundsInScreen(a);y.getBoundsInScreen(b);int v=Integer.compare(a.top,b.top);return v!=0?v:Integer.compare(a.left,b.left);});
  return candidates.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
 }
 private void collect(AccessibilityNodeInfo n,java.util.List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30||out.size()>1200)return;out.add(n);for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);}

 public void onServiceConnected(){active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){} public void onDestroy(){active=null;super.onDestroy();}
 public boolean control(String q){if(q.equals("back")||q.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);if(q.equals("home")||q.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);int a=q.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:q.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;return a!=0&&scroll(getRootInActiveWindow(),a,0);}
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}
}