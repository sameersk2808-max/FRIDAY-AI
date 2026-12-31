package com.friday.ai;
import android.accessibilityservice.AccessibilityService;import android.view.accessibility.*;
public class FridayAccess extends AccessibilityService {

 public static FridayAccess active;

 public static boolean searchCommand(android.content.Context ctx,String command,java.util.function.Consumer<String> reply){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?(youtube|chrome|google|spotify|play\\s*store|maps)\\s+(?:and\\s+)?(?:search|find)(?:\\s+(?:for|about))?\\s+(.+?)\\s+(?:and\\s+)?(?:open|play)\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd)\\s+(result|video|link|song|app|place)$").matcher(command.trim());
  if(!m.matches())return false;
  String app=m.group(1).toLowerCase(java.util.Locale.ROOT).replace(" ","");if(app.equals("google"))app="chrome";
  String term=m.group(2).trim();int rank=m.group(3).equalsIgnoreCase("second")||m.group(3).equalsIgnoreCase("2nd")?2:m.group(3).equalsIgnoreCase("third")||m.group(3).equalsIgnoreCase("3rd")?3:1;FridayAccess service=active;
  if(service==null){reply.accept("Enable FRIDAY accessibility to open the first result.");return true;}
  String e=android.net.Uri.encode(term);android.content.Intent i;
  if(app.equals("youtube"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://www.youtube.com/results?search_query="+e)).setPackage("com.google.android.youtube");
  else if(app.equals("chrome"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://www.google.com/search?q="+e)).setPackage("com.android.chrome");
  else if(app.equals("spotify"))i=new android.content.Intent(android.content.Intent.ACTION_SEARCH).setPackage("com.spotify.music").putExtra(android.app.SearchManager.QUERY,term);
  else if(app.equals("playstore"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("market://search?q="+e)).setPackage("com.android.vending");
  else i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+e)).setPackage("com.google.android.apps.maps");
  try{ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Searching "+app);service.openFirst(app,term,rank,ok->{if(!ok)reply.accept("Diagnostic: "+service.diagnosticSummary);});}catch(Exception ex){reply.accept("Search unavailable in "+app);}
  return true;
 }
 private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private int generation;
 private String diagnosticSummary="no matching app screen";
 private void diagnostic(String msg){android.util.Log.i("FridayDiagnostic",msg);}
 public void openFirst(String app,String term,int rank,java.util.function.Consumer<Boolean> done){
  final String pkg=app.equals("youtube")?"com.google.android.youtube":app.equals("chrome")?"com.android.chrome":app.equals("spotify")?"com.spotify.music":app.equals("playstore")?"com.android.vending":"com.google.android.apps.maps";
  diagnosticSummary="waiting for app screen"; final int token=++generation; final long end=android.os.SystemClock.uptimeMillis()+12000;
  Runnable poll=new Runnable(){public void run(){
   if(token!=generation){done.accept(false);return;}
   AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root!=null)diagnosticSummary="screen="+root.getPackageName()+" expected="+pkg; if(root!=null&&pkg.contentEquals(root.getPackageName())&&clickFirst(root,app,term,rank)){diagnostic(app+" result clicked");done.accept(true);return;}
   if(android.os.SystemClock.uptimeMillis()>=end){diagnostic(app+" timeout root="+(root==null?"null":root.getPackageName()));done.accept(false);return;}
   handler.postDelayed(this,400);
  }};handler.postDelayed(poll,700);
 }
 private boolean clickFirst(AccessibilityNodeInfo root,String app,String term,int rank){
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();
  collect(root,nodes,0);
  if(nodes.isEmpty())diagnostic(app+" no nodes");
  java.util.ArrayList<AccessibilityNodeInfo> candidates=new java.util.ArrayList<>();
  for(AccessibilityNodeInfo n:nodes){
   CharSequence dc=n.getClassName();String di=n.getViewIdResourceName();android.util.Log.d("FridayDiagnosticNode",String.valueOf(dc)+" id="+di+" clickable="+n.isClickable());
   CharSequence t=n.getText(),c=n.getContentDescription();String text=((t==null?"":t.toString())+" "+(c==null?"":c.toString())).trim();
   String id=n.getViewIdResourceName();id=id==null?"":id.toLowerCase(java.util.Locale.ROOT);
   boolean match;
   if(app.equals("youtube"))match=id.endsWith("/video_title")||text.toLowerCase(java.util.Locale.ROOT).startsWith("video ");
   else if(app.equals("chrome"))match=n.getClassName()!=null&&n.getClassName().toString().contains("Link")&&!text.isEmpty()&&!text.matches("(?i)^(videos|images|news|shopping|maps|more|all)$");
   else if(app.equals("spotify"))match=(id.endsWith("/track_title")||id.endsWith("/item_title"))&&!text.isEmpty();
   else if(app.equals("playstore"))match=(id.endsWith("/li_title")||id.endsWith("/app_title"))&&!text.isEmpty();
   else match=id.endsWith("/place_name")&&!text.isEmpty();
   if(!match||text.isEmpty()||text.length()<2)continue;
   String lower=text.toLowerCase(java.util.Locale.ROOT);
   if(app.equals("youtube")){
    String[] words=term.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{N}]+");
    boolean relevant=false;for(String w:words)if(w.length()>2&&lower.contains(w)){relevant=true;break;}
    if(!relevant)continue;
   }
   if(app.equals("chrome")&&lower.matches("(?i)^(all|videos|images|news|shopping|maps|more|tools|sign in|settings|feedback|about|privacy|terms|people also ask|see more|next|previous)$"))continue;
   AccessibilityNodeInfo target=n;
   for(int j=0;j<4&&target!=null&&!target.isClickable();j++)target=target.getParent();
   if(target!=null&&target.isVisibleToUser()&&target.isEnabled()&&!candidates.contains(target))candidates.add(target);
  }
  diagnosticSummary="screen="+app+" nodes="+nodes.size()+" matches="+candidates.size(); if(candidates.isEmpty())return false;
  candidates.sort((x,y)->{android.graphics.Rect a=new android.graphics.Rect(),b=new android.graphics.Rect();x.getBoundsInScreen(a);y.getBoundsInScreen(b);int v=Integer.compare(a.top,b.top);return v!=0?v:Integer.compare(a.left,b.left);});
  if(candidates.size()<rank)return false; boolean clicked=candidates.get(rank-1).performAction(AccessibilityNodeInfo.ACTION_CLICK);diagnosticSummary+=", click="+clicked;return clicked;
 }
 private void collect(AccessibilityNodeInfo n,java.util.List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30||out.size()>1200)return;out.add(n);for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);}

 public void onServiceConnected(){super.onServiceConnected();android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;setServiceInfo(info);active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){} public void onDestroy(){active=null;super.onDestroy();}
 public boolean control(String q){if(q.equals("back")||q.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);if(q.equals("home")||q.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);int a=q.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:q.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;return a!=0&&scroll(getRootInActiveWindow(),a,0);}
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}
}