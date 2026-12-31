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
  try{ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Searching "+app);service.openFirst(app,term,rank,ok->{if(!ok)reply.accept(service.diagnosticSummary);});}catch(Exception ex){reply.accept("Search unavailable in "+app);}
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
  // Spotify only: exact normalized title, expected row parent and no guessing.
  if(app.equals("spotify")){
   java.util.ArrayList<AccessibilityNodeInfo> all=new java.util.ArrayList<>();
   collect(root,all,0);
   java.util.ArrayList<AccessibilityNodeInfo> rows=new java.util.ArrayList<>();
   for(AccessibilityNodeInfo node:all){
    String id=node.getViewIdResourceName();
    if(!"com.spotify.music:id/track_info_view_title".equals(id)||!node.isVisibleToUser())continue;
    String title=node.getText()==null?"":node.getText().toString().trim();
    if(!title.equalsIgnoreCase(term.trim()))continue;
    AccessibilityNodeInfo row=node.getParent();
    if(row==null||!row.isClickable()||!row.isEnabled()||!row.isVisibleToUser())continue;
    if(!rows.contains(row))rows.add(row);
   }
   // Only first result can be verified by exact query title; ranks beyond
   // first need a complete ordered list, which is not available here.
   if(rank==1&&rows.size()==1){
    boolean ok=rows.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
    diagnosticSummary=ok?"Spotify exact song opened":"Spotify click failed";
    return ok;
   }
   diagnosticSummary="Result not verified for spotify; no automatic click";
   return false;
  }

  // Fail closed: arbitrary text nodes and clickable ancestors do not prove
  // result identity or ranking. Do not tap until an app-specific result
  // adapter has been validated on the current UI.
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();
  collect(root,nodes,0);
  java.util.ArrayList<String> sample=new java.util.ArrayList<>();
  int visible=0,scrollable=0;
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser())continue;
   visible++;
   if(n.isScrollable())scrollable++;
   String id=n.getViewIdResourceName();
   String cls=String.valueOf(n.getClassName());
   if(id==null||id.isEmpty())continue;
   String shortId=id.substring(id.lastIndexOf('/')+1);
   String lower=shortId.toLowerCase(java.util.Locale.ROOT);
   if(!lower.matches(".*(result|video|track|song|title|item|card|place|link|listing).*"))continue;
   String shortClass=cls.substring(cls.lastIndexOf('.')+1);
   AccessibilityNodeInfo p=n.getParent();
   String parent=p==null?"none":String.valueOf(p.getClassName());
   parent=parent.substring(parent.lastIndexOf('.')+1);
   String entry=shortId+":"+shortClass+">"+parent+(n.isClickable()?":C":"")+(n.isHeading()?":H":"");
   if(!sample.contains(entry))sample.add(entry);
   if(sample.size()>=16)break;
  }
  diagnosticSummary="Result not verified for "+app+"; nodes="+nodes.size()+"; visible="+visible+"; scrollable="+scrollable+"; resultRoles="+android.text.TextUtils.join(",",sample);
  return false;
 }
 private void collect(AccessibilityNodeInfo n,java.util.List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30||out.size()>1200)return;out.add(n);for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);}

 public void onServiceConnected(){super.onServiceConnected();android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;setServiceInfo(info);active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){} public void onDestroy(){active=null;super.onDestroy();}
 public boolean control(String q){if(q.equals("back")||q.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);if(q.equals("home")||q.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);int a=q.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:q.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;return a!=0&&scroll(getRootInActiveWindow(),a,0);}
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}
}