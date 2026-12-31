package com.friday.ai;
import android.accessibilityservice.AccessibilityService;import android.view.accessibility.*;
public class FridayAccess extends AccessibilityService {

 public static FridayAccess active;

 static boolean executeRankedSearch(android.content.Context ctx,String command,java.util.function.Consumer<String> reply){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?(youtube|chrome|google|spotify|play\\s*store|maps)\\s+(?:and\\s+)?(?:search|find)(?:\\s+(?:for|about))?\\s+(.+?)\\s+(?:and\\s+)?(?:open|play)\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd)\\s+(result|video|link|song|app|place)$").matcher(command.trim());
  if(!m.matches()){
   java.util.regex.Matcher single=java.util.regex.Pattern.compile("(?i)^open (youtube|chrome|google) and search(?: for)? (.+)$").matcher(command.trim());
   if(!single.matches())return searchInstalled(ctx,command,reply);
   String app=single.group(1).equalsIgnoreCase("youtube")?"youtube":"chrome";String term=single.group(2).trim();
   java.util.regex.Matcher trailing=java.util.regex.Pattern.compile("(?i)^(.+?)\\s+(?:and\\s+)?(?:open|play)\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd)\\s+(result|video|link|song|app|place)$").matcher(term);
   if(trailing.matches())return executeRankedSearch(ctx,"open "+app+" and search "+trailing.group(1).trim()+" play "+trailing.group(2)+" "+trailing.group(3),reply);
   String e=android.net.Uri.encode(term);
   android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(app.equals("youtube")?"https://www.youtube.com/results?search_query="+e:"https://www.google.com/search?q="+e)).setPackage(app.equals("youtube")?"com.google.android.youtube":"com.android.chrome");
   try{ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Search requested in "+app+"; results not verified.");}catch(Exception ex){reply.accept("Search unavailable in "+app);}return true;
  }
  String app=m.group(1).toLowerCase(java.util.Locale.ROOT).replace(" ","");if(app.equals("google"))app="chrome";
  String type=m.group(4).toLowerCase(java.util.Locale.ROOT);if(!validResultType(app,type)){reply.accept("Unsupported result type for "+app+"; no action taken.");return true;}
  String term=m.group(2).trim();int rank=m.group(3).equalsIgnoreCase("second")||m.group(3).equalsIgnoreCase("2nd")?2:m.group(3).equalsIgnoreCase("third")||m.group(3).equalsIgnoreCase("3rd")?3:1;FridayAccess service=active;
  if(service==null){reply.accept("Enable FRIDAY accessibility to open the first result.");return true;}
  String e=android.net.Uri.encode(term);android.content.Intent i;
  if(app.equals("youtube"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://www.youtube.com/results?search_query="+e)).setPackage("com.google.android.youtube");
  else if(app.equals("chrome"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://www.google.com/search?q="+e)).setPackage("com.android.chrome");
  else if(app.equals("spotify"))i=new android.content.Intent(android.content.Intent.ACTION_SEARCH).setPackage("com.spotify.music").putExtra(android.app.SearchManager.QUERY,term);
  else if(app.equals("playstore"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("market://search?q="+e)).setPackage("com.android.vending");
  else i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("geo:0,0?q="+e)).setPackage("com.google.android.apps.maps");
  try{ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Searching "+app);service.openFirst(app,term,rank,ok->{reply.accept(service.diagnosticSummary);});}catch(Exception ex){reply.accept("Search unavailable in "+app);}
  return true;
 }
 static boolean searchInstalled(android.content.Context ctx,String command,java.util.function.Consumer<String> reply){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^open (.+?) and search(?: for)? (.+)$").matcher(command.trim());
  if(!m.matches())return false;
  android.content.pm.PackageManager pm=ctx.getPackageManager();
  android.content.Intent launch=new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER);
  java.util.List<android.content.pm.ResolveInfo> matches=new java.util.ArrayList<>();
  for(android.content.pm.ResolveInfo r:pm.queryIntentActivities(launch,0))if(r.loadLabel(pm).toString().equalsIgnoreCase(m.group(1).trim()))matches.add(r);
  if(matches.size()!=1){reply.accept("Installed app not uniquely identified; no action taken.");return true;}
  String pkg=matches.get(0).activityInfo.packageName;FridayAccess service=active;
  if(service==null){reply.accept("Enable FRIDAY accessibility first.");return true;}
  android.content.Intent i=pm.getLaunchIntentForPackage(pkg);if(i==null){reply.accept("Cannot launch app.");return true;}
  try{ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));service.inputSearch(pkg,m.group(2).trim(),reply);}catch(Exception e){reply.accept("Cannot launch app.");}
  return true;
 }
 private void inputSearch(String pkg,String term,java.util.function.Consumer<String> reply){
  final int token=++generation;final long end=android.os.SystemClock.uptimeMillis()+12000;
  handler.postDelayed(new Runnable(){boolean opened=false;public void run(){
   if(token!=generation)return;
   AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root!=null&&pkg.contentEquals(root.getPackageName())){
    java.util.ArrayList<AccessibilityNodeInfo> all=new java.util.ArrayList<>();collect(root,all,0);
    java.util.ArrayList<AccessibilityNodeInfo> fields=new java.util.ArrayList<>(),buttons=new java.util.ArrayList<>();
    for(AccessibilityNodeInfo n:all){if(!n.isVisibleToUser()||!n.isEnabled())continue;
     if(n.isEditable()&&n.getActionList().stream().anyMatch(a->a.getId()==AccessibilityNodeInfo.ACTION_SET_TEXT))fields.add(n);
     String id=n.getViewIdResourceName();String desc=String.valueOf(n.getContentDescription());
     if(n.isClickable()&&((id!=null&&id.endsWith(":id/search"))||desc.equalsIgnoreCase("search")))buttons.add(n);
    }
    if(fields.size()==1){AccessibilityNodeInfo field=fields.get(0);android.os.Bundle args=new android.os.Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,term);
     if(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args)){if(field.getActionList().stream().anyMatch(a->a.getId()==AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())&&field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()))reply.accept("Search submitted.");else reply.accept("Text entered; submit manually.");}else reply.accept("Text entry failed; no action taken.");return;
    }
    if(!opened&&buttons.size()==1){opened=buttons.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);}
   }
   if(android.os.SystemClock.uptimeMillis()>=end){reply.accept("Search field not uniquely identified; no text entered.");return;}handler.postDelayed(this,400);
  }},500);
 }
 private static boolean validResultType(String app,String type){
  if(type.equals("result"))return true;
  return app.equals("youtube")&&type.equals("video")||app.equals("chrome")&&type.equals("link")||app.equals("spotify")&&type.equals("song")||app.equals("playstore")&&type.equals("app")||app.equals("maps")&&type.equals("place");
 }
 private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 private int generation;
 private boolean actionAccepted;
 private boolean ocrPending,ocrAttempted,ocrClicked;
 private String clickedFingerprint="";
 private String beforeAddress="";
 private String latestAddress="";
 private String latestScreen="";
 private String expectedTitle="";
 private long lastPixelSample;
 private long pixelHash;
 private String pixelSummary="not sampled";
 private boolean pixelAvailable;
 private static final String[][] PACKAGES={{"youtube","com.google.android.youtube"},{"chrome","com.android.chrome"},{"spotify","com.spotify.music"},{"playstore","com.android.vending"},{"maps","com.google.android.apps.maps"}};
 private String diagnosticSummary="no matching app screen";
 private void diagnostic(String msg){android.util.Log.i("FridayDiagnostic",msg);}
 public void openFirst(String app,String term,int rank,java.util.function.Consumer<Boolean> done){
  final String pkg=app.equals("youtube")?"com.google.android.youtube":app.equals("chrome")?"com.android.chrome":app.equals("spotify")?"com.spotify.music":app.equals("playstore")?"com.android.vending":"com.google.android.apps.maps";
  diagnosticSummary="waiting for app screen"; actionAccepted=false; ocrPending=false;ocrAttempted=false;ocrClicked=false; clickedFingerprint=""; beforeAddress=""; latestAddress=""; latestScreen=""; expectedTitle=""; pixelAvailable=false; lastPixelSample=0; pixelSummary="not sampled"; final String[] last={""}; final int[] stable={0}; final int[] attempts={0}; final String[] firstYoutubeTitle={""}; final int[] youtubeScrolls={0}; final int token=++generation; final long end=android.os.SystemClock.uptimeMillis()+20000;
  Runnable poll=new Runnable(){public void run(){
   if(token!=generation){done.accept(false);return;}
   if(ocrPending){handler.postDelayed(this,400);return;}
   if(ocrClicked){actionAccepted=true;ocrClicked=false;}
   AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root!=null)diagnosticSummary="screen="+root.getPackageName()+" expected="+pkg; if(root!=null&&pkg.contentEquals(root.getPackageName())){
    if(app.equals("chrome")){latestAddress=address(root);if(!actionAccepted&&!latestAddress.isEmpty())beforeAddress=latestAddress;}
    if(!actionAccepted)samplePixels();
    if(actionAccepted){latestScreen=app+" root="+root.getClassName()+"; "+pixelSummary;if(verifyDestination(root,app,term)){diagnosticSummary=app.equals("youtube")&&expectedTitle.isEmpty()?"YouTube player screen opened; title and playback not verified":"Verified matching destination title in "+app+" after result "+rank;done.accept(true);return;}}
    else if(clickFirst(root,app,term,rank,last,stable,attempts,firstYoutubeTitle,youtubeScrolls)){actionAccepted=true;}
    else if(app.equals("youtube")&&rank==1&&attempts[0]==0&&!ocrAttempted&&android.os.SystemClock.uptimeMillis()+8000<end&&android.os.SystemClock.uptimeMillis()>=end-16000){ocrAttempted=true;tryYoutubeOcr(token);}
   }
   if(android.os.SystemClock.uptimeMillis()>=end){diagnosticSummary=actionAccepted?"Click accepted but destination not verified in "+app+"; addressChanged="+(!beforeAddress.isEmpty()&&!latestAddress.isEmpty()&&!beforeAddress.equals(latestAddress))+"; "+latestScreen:"No verified result row in "+app+"; no click after repeated checks; "+diagnosticSummary; diagnostic(app+" timeout");done.accept(false);return;}
   handler.postDelayed(this,400);
  }};handler.postDelayed(poll,700);
 }
 private boolean clickFirst(AccessibilityNodeInfo root,String app,String term,int rank,String[] last,int[] stable,int[] attempts,String[] firstYoutubeTitle,int[] youtubeScrolls){
  java.util.ArrayList<AccessibilityNodeInfo> candidates=new java.util.ArrayList<>();
  collectCandidates(root,app,candidates);
  StringBuilder fingerprint=new StringBuilder();
  for(AccessibilityNodeInfo n:candidates){android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);fingerprint.append(n.getViewIdResourceName()).append("|").append(n.getText()).append("|").append(n.getContentDescription()).append("|").append(b.toShortString()).append(";");}
  String signature=fingerprint.toString(); if(!signature.isEmpty()&&signature.equals(last[0]))stable[0]++;else{last[0]=signature;stable[0]=1;}
  int targetIndex=rank-1;
   if(app.equals("youtube")&&rank==2){
    if(firstYoutubeTitle[0].isEmpty()&&!candidates.isEmpty())firstYoutubeTitle[0]=resultTitle(candidates.get(0),app);
    targetIndex=-1;
    if(!firstYoutubeTitle[0].isEmpty()){
     for(int i=0;i<candidates.size();i++){String title=resultTitle(candidates.get(i),app);if(!title.isEmpty()&&!title.equals(firstYoutubeTitle[0])&&(i>0||youtubeScrolls[0]>0)){targetIndex=i;break;}}
     if(targetIndex<0&&stable[0]>=3&&youtubeScrolls[0]<2){
      java.util.ArrayList<AccessibilityNodeInfo> scrollNodes=new java.util.ArrayList<>();collect(root,scrollNodes,0);
      for(AccessibilityNodeInfo n:scrollNodes){String id=n.getViewIdResourceName();if(id!=null&&id.endsWith(":id/results")&&n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)){youtubeScrolls[0]++;last[0]="";stable[0]=0;diagnosticSummary="Scrolled YouTube results to find second organic video";return false;}}
     }
    }
   }
   if(targetIndex>=0&&targetIndex<candidates.size()&&stable[0]>=3&&attempts[0]<2){
   attempts[0]++;
   AccessibilityNodeInfo target=candidates.get(targetIndex);
   expectedTitle=resultTitle(target,app);
   if(app.equals("chrome")&&expectedTitle.isEmpty()){java.util.ArrayList<AccessibilityNodeInfo> tmp=new java.util.ArrayList<>();collect(target,tmp,0);for(AccessibilityNodeInfo h:tmp)if(h.isHeading()&&h.getText()!=null){expectedTitle=normalized(h.getText());break;}}
   if(expectedTitle.isEmpty()){diagnosticSummary="Candidate "+targetIndex+" has no readable video title; no click.";return false;}
   boolean ok;
   if(app.equals("chrome")){AccessibilityNodeInfo heading=chromeHeading(target);ok=heading!=null&&tapNode(heading);if(!ok)ok=target.performAction(AccessibilityNodeInfo.ACTION_CLICK);}
   else if(app.equals("youtube")){ok=tapYoutubeResult(target);}
   else ok=target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
   if(ok){clickedFingerprint=signature;diagnosticSummary="Click accepted; verifying "+app+" destination"+(" ("+pixelSummary+")");return true;}
  }
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();
  collect(root,nodes,0);
  java.util.ArrayList<String> sample=new java.util.ArrayList<>();
  int visible=0,scrollable=0;
  java.util.ArrayList<String> classes=new java.util.ArrayList<>();
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser())continue;
   visible++;
   if(n.isScrollable())scrollable++;
   String id=n.getViewIdResourceName();
   String cls=String.valueOf(n.getClassName());
   String c=cls.substring(cls.lastIndexOf('.')+1); if(!classes.contains(c)&&classes.size()<20)classes.add(c);
   if(id==null||id.isEmpty()){if(sample.size()<16){String desc=String.valueOf(n.getContentDescription());sample.add("no-id:"+c+(n.isClickable()?":C":"")+":"+desc.substring(0,Math.min(45,desc.length())));}continue;}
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
  diagnosticSummary="Result not verified for "+app+"; no automatic click; nodes="+nodes.size()+"; visible="+visible+"; scrollable="+scrollable+"; stable="+stable[0]+"; candidates="+candidates.size()+"; classes="+android.text.TextUtils.join(",",classes)+"; resultRoles="+android.text.TextUtils.join(",",sample);
  return false;
 }
 private boolean tapYoutubeResult(AccessibilityNodeInfo row){
  if(android.os.Build.VERSION.SDK_INT<24||resultTitle(row,"youtube").isEmpty())return false;
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(row,nodes,0);
  android.graphics.Rect rb=new android.graphics.Rect();row.getBoundsInScreen(rb);
  AccessibilityNodeInfo best=null;int bestArea=0;
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser())continue;
   String id=String.valueOf(n.getViewIdResourceName()).toLowerCase(java.util.Locale.ROOT);
   if(!(id.endsWith(":id/thumbnail")||id.endsWith(":id/thumbnail_image")||id.endsWith(":id/video_thumbnail")))continue;
   android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);
   if(b.isEmpty()||!rb.contains(b)||b.width()<80||b.height()<45)continue;
   int area=b.width()*b.height();if(area>bestArea){best=n;bestArea=area;}
  }
  if(best==null){boolean clicked=row.isClickable()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK);diagnosticSummary=clicked?"YouTube video row click accepted; verifying player":"No thumbnail ID and video row click rejected.";return clicked;}
  return tapNode(best);
 }
 private boolean tapNode(AccessibilityNodeInfo n){
 if(android.os.Build.VERSION.SDK_INT<24)return false;
 android.graphics.Rect b=new android.graphics.Rect();n.getBoundsInScreen(b);if(b.isEmpty())return false;
 android.graphics.Path p=new android.graphics.Path();p.moveTo(b.exactCenterX(),b.exactCenterY());
 return dispatchGesture(new android.accessibilityservice.GestureDescription.Builder().addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(p,0,80)).build(),null,null);
}
private void tryYoutubeOcr(int token){
  if(android.os.Build.VERSION.SDK_INT<30)return;
  ocrPending=true;
  try{takeScreenshot(android.view.Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
   public void onFailure(int code){if(token==generation){ocrPending=false;diagnosticSummary="YouTube screenshot unavailable: "+code;}}
   public void onSuccess(ScreenshotResult result){
    android.graphics.Bitmap hw=null,copy=null;
    try{
     hw=android.graphics.Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(),result.getColorSpace());
     if(hw!=null)copy=hw.copy(android.graphics.Bitmap.Config.ARGB_8888,false);
    }finally{if(hw!=null)hw.recycle();result.getHardwareBuffer().close();}
    if(copy==null){if(token==generation)ocrPending=false;return;}
    final android.graphics.Bitmap bitmap=copy;
    final int width=bitmap.getWidth(),height=bitmap.getHeight();
    com.google.mlkit.vision.text.TextRecognizer recognizer=com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS);
    recognizer.process(com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap,0))
     .addOnSuccessListener(text->{
      if(token!=generation)return;
      java.util.ArrayList<com.google.mlkit.vision.text.Text.Line> lines=new java.util.ArrayList<>();
      for(com.google.mlkit.vision.text.Text.TextBlock block:text.getTextBlocks())lines.addAll(block.getLines());
      lines.sort((a,b)->Integer.compare(a.getBoundingBox()==null?Integer.MAX_VALUE:a.getBoundingBox().top,b.getBoundingBox()==null?Integer.MAX_VALUE:b.getBoundingBox().top));
      java.util.regex.Pattern duration=java.util.regex.Pattern.compile("(?<![0-9])[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?(?![0-9])");
      for(int i=0;i<lines.size();i++){
       com.google.mlkit.vision.text.Text.Line d=lines.get(i);android.graphics.Rect db=d.getBoundingBox();
       if(db==null||db.top<height*0.15||db.top>height*0.88||!duration.matcher(d.getText()).find())continue;
       boolean sponsored=false;com.google.mlkit.vision.text.Text.Line title=null;int best=Integer.MAX_VALUE;
       for(com.google.mlkit.vision.text.Text.Line l:lines){
        android.graphics.Rect b=l.getBoundingBox();if(b==null)continue;
        int delta=b.top-db.bottom;
        if(Math.abs(delta)>height*0.16)continue;
        String t=normalized(l.getText());
        if(t.contains("sponsored")||t.equals("ad"))sponsored=true;
        if(delta>=-height*0.03&&delta<best&&b.left>width*0.30&&t.length()>4&&!duration.matcher(t).matches()){title=l;best=delta;}
       }
       if(sponsored||title==null)continue;
       android.graphics.Rect b=title.getBoundingBox();float x=b.exactCenterX(),y=b.exactCenterY();
       android.graphics.Path path=new android.graphics.Path();path.moveTo(x,y);
       boolean sent=dispatchGesture(new android.accessibilityservice.GestureDescription.Builder().addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path,0,80)).build(),null,null);
       diagnosticSummary=sent?"OCR result tap dispatched; verifying player":"OCR result gesture rejected";
       if(sent){expectedTitle="";ocrClicked=true;}break;
      }
      if(!ocrClicked)diagnosticSummary="OCR did not identify a duration and nearby result title; no tap";
     }).addOnFailureListener(e->{if(token==generation)diagnosticSummary="OCR failed; no tap";})
     .addOnCompleteListener(t->{bitmap.recycle();recognizer.close();if(token==generation)ocrPending=false;});
   }
  });}catch(Exception e){ocrPending=false;diagnosticSummary="OCR screenshot failed; no tap";}
 }
 private void samplePixels(){
  if(android.os.Build.VERSION.SDK_INT<30||android.os.SystemClock.uptimeMillis()-lastPixelSample<1500)return;
  lastPixelSample=android.os.SystemClock.uptimeMillis();
  try{takeScreenshot(android.view.Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
   public void onSuccess(ScreenshotResult result){
    android.graphics.Bitmap bmp=null;
    try{bmp=android.graphics.Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(),result.getColorSpace());
     if(bmp!=null){android.graphics.Bitmap copy=bmp.copy(android.graphics.Bitmap.Config.ARGB_8888,false);try{android.graphics.Bitmap small=android.graphics.Bitmap.createScaledBitmap(copy,32,32,true);try{long hash=1;for(int y=0;y<32;y+=4)for(int x=0;x<32;x+=4)hash=31*hash+small.getPixel(x,y);pixelHash=hash;pixelAvailable=true;pixelSummary="local pixel sample available";}finally{if(small!=copy)small.recycle();}}finally{copy.recycle();}}
    }catch(Exception ignored){}finally{if(bmp!=null)bmp.recycle();result.getHardwareBuffer().close();}
   }
   public void onFailure(int code){pixelAvailable=false;pixelSummary="screenshot unavailable";}
  });}catch(Exception ignored){pixelAvailable=false;}
 }
 private String packageFor(String app){return app.equals("youtube")?"com.google.android.youtube":app.equals("chrome")?"com.android.chrome":app.equals("spotify")?"com.spotify.music":app.equals("playstore")?"com.android.vending":"com.google.android.apps.maps";}
 private String normalized(CharSequence text){return text==null?"":text.toString().trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," ");}
 private boolean identityId(String app,String id){
  if(id==null)return false;
  if(app.equals("youtube"))return id.endsWith(":id/video_title");
  if(app.equals("spotify"))return id.endsWith(":id/track_info_view_title");
  if(app.equals("playstore"))return id.endsWith(":id/li_title");
  if(app.equals("maps"))return id.endsWith(":id/place_name");
  return false;
 }
 private String resultTitle(AccessibilityNodeInfo row,String app){
  if(app.equals("chrome")){AccessibilityNodeInfo h=chromeHeading(row);return h==null?"":normalized(h.getText());}
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(row,nodes,0);
  for(AccessibilityNodeInfo n:nodes){String id=n.getViewIdResourceName();if(identityId(app,id)&&n.getText()!=null&&!normalized(n.getText()).isEmpty())return normalized(n.getText());}
  
  if(app.equals("youtube")){for(AccessibilityNodeInfo n:nodes){CharSequence desc=n.getContentDescription();if(!isYoutubeDescription(desc))continue;String d=normalized(desc).replaceFirst("^video\\s+","");String first=d.split("\\s*[|•]\\s*|,")[0].trim();if(first.length()>=3)return first;}}
  return "";
 }
 private boolean verifyDestination(AccessibilityNodeInfo root,String app,String term){
  if(app.equals("chrome")){
   String current=address(root);
   if(current.isEmpty()||beforeAddress.isEmpty()||current.equals(beforeAddress))return false;
   String url=current.toLowerCase(java.util.Locale.ROOT);
   if(url.contains("google.")&&(url.contains("/search")||url.contains("/url?")))return false;
   return true;
  }
  if(expectedTitle.isEmpty()&&!app.equals("youtube"))return false;
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(root,nodes,0);
  boolean marker=false,exact=false;
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser())continue;
   if(app.equals("youtube")&&!expectedTitle.isEmpty()&&(normalized(n.getText()).equals(expectedTitle)||normalized(n.getContentDescription()).contains(expectedTitle)))exact=true;
   String id=n.getViewIdResourceName();if(id==null||!id.startsWith(packageFor(app)+":id/"))continue;
   if(app.equals("youtube")&&(id.endsWith(":id/player_view")||id.endsWith(":id/watch_player")||id.endsWith(":id/player_overlay")||id.endsWith(":id/player_fragment")||id.endsWith(":id/watch_layout"))){marker=true; if(!expectedTitle.isEmpty()&&normalized(n.getContentDescription()).equals(expectedTitle))exact=true;}
   if(app.equals("spotify")&&id.endsWith(":id/track_info_view_title")&&normalized(n.getText()).equals(expectedTitle)){marker=true;exact=true;}
   if(app.equals("playstore")&&(id.endsWith(":id/install_button")||id.endsWith(":id/uninstall_button")))marker=true;
   if(app.equals("playstore")&&id.endsWith(":id/title_title")&&normalized(n.getText()).equals(expectedTitle))exact=true;
   if(app.equals("maps")&&id.endsWith(":id/place_page_title")&&normalized(n.getText()).equals(expectedTitle)){marker=true;exact=true;}
  }
  return marker&&(exact||(app.equals("youtube")&&expectedTitle.isEmpty()));
 }
 private String address(AccessibilityNodeInfo root){
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(root,nodes,0);
  for(AccessibilityNodeInfo n:nodes){String id=n.getViewIdResourceName();if(id!=null&&id.endsWith(":id/url_bar")){if(n.getText()!=null&&!n.getText().toString().trim().isEmpty())return n.getText().toString().trim();if(n.getContentDescription()!=null)return n.getContentDescription().toString().trim();}}
  return "";
 }
 private boolean isYoutubeDescription(CharSequence value){
 String d=normalized(value);
 if(d.isEmpty()||d.startsWith("navigate up")||d.contains("go to channel")||d.contains("action menu")||d.contains("more options")||d.contains("sponsored")||d.contains("advertisement")||d.startsWith("shorts")||d.startsWith("playlist"))return false;
 boolean duration=java.util.regex.Pattern.compile("(?:^|[^0-9])(?:\\d{1,2}:)?\\d{1,3}:\\d{2}(?:[^0-9]|$)").matcher(d).find();
 boolean metadata=java.util.regex.Pattern.compile("\\b(views?|view count|premiered|streamed|uploaded|years? ago|months? ago|weeks? ago|days? ago|hours? ago)\\b").matcher(d).find();
 String first=d.replaceFirst("^video\\s+","").split("\\s*[|•]\\s*|,")[0].trim();
  boolean separated=d.matches(".*[|•].*");
  return first.length()>=8&&(duration||metadata||separated||d.startsWith("video "));
}
private void collectCandidates(AccessibilityNodeInfo root,String app,java.util.List<AccessibilityNodeInfo> out){
  java.util.ArrayList<AccessibilityNodeInfo> all=new java.util.ArrayList<>();collect(root,all,0);
  String container=app.equals("youtube")?"results":app.equals("spotify")?"tracks_carousel_view":null;
  for(AccessibilityNodeInfo n:all){
   if(!n.isVisibleToUser()||!n.isEnabled())continue;
   String id=n.getViewIdResourceName();String cls=String.valueOf(n.getClassName());
   if(!app.equals("chrome")&&!app.equals("youtube")&&(id==null||!id.startsWith(packageFor(app)+":id/")))continue;
   boolean title=app.equals("youtube")&&((id!=null&&(id.endsWith(":id/video_title")||id.endsWith(":id/video_info")||id.endsWith(":id/video_metadata"))&&n.getText()!=null)||(n.getContentDescription()!=null&&n.isClickable()&&isYoutubeDescription(n.getContentDescription())))||
    app.equals("spotify")&&id!=null&&id.endsWith(":id/track_info_view_title")||
    app.equals("playstore")&&id!=null&&id.endsWith(":id/li_title")||
    app.equals("maps")&&id!=null&&(id.endsWith(":id/place_name")||id.endsWith(":id/title"))&&insideClass(n,"RecyclerView")||
    app.equals("chrome")&&n.isHeading()&&n.getText()!=null&&n.getText().length()>2;
   if(!title)continue;
   // YouTube accessibility rows may omit resource IDs and vary by app version.
   // The active root package is checked before candidate collection.
   boolean youtubeDescribed=app.equals("youtube")&&isYoutubeDescription(n.getContentDescription());
   if(container!=null&&!app.equals("youtube")&&!inside(n,container))continue;
   
   AccessibilityNodeInfo row=n;
   for(int j=0;j<4&&row!=null&&!row.isClickable();j++)row=row.getParent();
   if(row==null||!row.isClickable()||!row.isEnabled()||!row.isVisibleToUser())continue;
   if(app.equals("chrome")){
    if(!insideClass(n,"WebView"))continue;
    // A heading may itself expose ACTION_CLICK, or its enclosing link may.
    
    String t=normalized(n.getText());
    if(t.equals("search results")||t.equals("images")||t.equals("videos")||t.equals("news")||t.equals("people also ask")||t.equals("related searches"))continue;
   }
   if(row==root)continue;
   
   if(!out.contains(row))out.add(row);
  }
  if(app.equals("youtube"))java.util.Collections.sort(out,(a,b)->{android.graphics.Rect x=new android.graphics.Rect(),y=new android.graphics.Rect();a.getBoundsInScreen(x);b.getBoundsInScreen(y);int c=Integer.compare(x.top,y.top);return c!=0?c:Integer.compare(x.left,y.left);});
 }
 private AccessibilityNodeInfo chromeHeading(AccessibilityNodeInfo row){java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(row,nodes,0);for(AccessibilityNodeInfo n:nodes)if(n.isHeading()&&n.getText()!=null)return n;return null;}
 private boolean inside(AccessibilityNodeInfo n,String suffix){for(AccessibilityNodeInfo p=n;p!=null;p=p.getParent()){String id=p.getViewIdResourceName();if(id!=null&&id.endsWith(":id/"+suffix))return true;}return false;}
 private boolean insideClass(AccessibilityNodeInfo n,String cls){for(AccessibilityNodeInfo p=n;p!=null;p=p.getParent())if(String.valueOf(p.getClassName()).endsWith(cls))return true;return false;}
 private void collect(AccessibilityNodeInfo n,java.util.List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30||out.size()>1200)return;out.add(n);for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);}

 public void onServiceConnected(){super.onServiceConnected();android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;setServiceInfo(info);active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){} public void onDestroy(){active=null;super.onDestroy();}
 public boolean control(String q){if(q.equals("back")||q.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);if(q.equals("home")||q.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);int a=q.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:q.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;return a!=0&&scroll(getRootInActiveWindow(),a,0);}
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}

  return "";
 }
 private boolean verifyDestination(AccessibilityNodeInfo root,String app,String term){
  if(app.equals("chrome")){
   String current=address(root);
   if(current.isEmpty()||beforeAddress.isEmpty()||current.equals(beforeAddress))return false;
   String url=current.toLowerCase(java.util.Locale.ROOT);
   if(url.contains("google.")&&(url.contains("/search")||url.contains("/url?")))return false;
   return true;
  }
  if(expectedTitle.isEmpty()&&!app.equals("youtube"))return false;
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(root,nodes,0);
  boolean marker=false,exact=false;
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser())continue;
   if(app.equals("youtube")&&!expectedTitle.isEmpty()&&(normalized(n.getText()).equals(expectedTitle)||normalized(n.getContentDescription()).contains(expectedTitle)))exact=true;
   String id=n.getViewIdResourceName();if(id==null||!id.startsWith(packageFor(app)+":id/"))continue;
   if(app.equals("youtube")&&(id.endsWith(":id/player_view")||id.endsWith(":id/watch_player")||id.endsWith(":id/player_overlay")||id.endsWith(":id/player_fragment")||id.endsWith(":id/watch_layout"))){marker=true; if(!expectedTitle.isEmpty()&&normalized(n.getContentDescription()).equals(expectedTitle))exact=true;}
   if(app.equals("spotify")&&id.endsWith(":id/track_info_view_title")&&normalized(n.getText()).equals(expectedTitle)){marker=true;exact=true;}
   if(app.equals("playstore")&&(id.endsWith(":id/install_button")||id.endsWith(":id/uninstall_button")))marker=true;
   if(app.equals("playstore")&&id.endsWith(":id/title_title")&&normalized(n.getText()).equals(expectedTitle))exact=true;
   if(app.equals("maps")&&id.endsWith(":id/place_page_title")&&normalized(n.getText()).equals(expectedTitle)){marker=true;exact=true;}
  }
  return marker&&(exact||(app.equals("youtube")&&expectedTitle.isEmpty()));
 }
 private String address(AccessibilityNodeInfo root){
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(root,nodes,0);
  for(AccessibilityNodeInfo n:nodes){String id=n.getViewIdResourceName();if(id!=null&&id.endsWith(":id/url_bar")){if(n.getText()!=null&&!n.getText().toString().trim().isEmpty())return n.getText().toString().trim();if(n.getContentDescription()!=null)return n.getContentDescription().toString().trim();}}
  return "";
 }
 private boolean isYoutubeDescription(CharSequence value){
 String d=normalized(value);
 if(d.isEmpty()||d.startsWith("navigate up")||d.contains("go to channel")||d.contains("action menu")||d.contains("more options")||d.contains("sponsored")||d.contains("advertisement")||d.startsWith("shorts")||d.startsWith("playlist"))return false;
 boolean duration=java.util.regex.Pattern.compile("(?:^|[^0-9])(?:\\d{1,2}:)?\\d{1,3}:\\d{2}(?:[^0-9]|$)").matcher(d).find();
 boolean metadata=java.util.regex.Pattern.compile("\\b(views?|view count|premiered|streamed|uploaded|years? ago|months? ago|weeks? ago|days? ago|hours? ago)\\b").matcher(d).find();
 String first=d.replaceFirst("^video\\s+","").split("\\s*[|•]\\s*|,")[0].trim();
  boolean separated=d.matches(".*[|•].*");
  return first.length()>=8&&(duration||metadata||separated||d.startsWith("video "));
}
private void collectCandidates(AccessibilityNodeInfo root,String app,java.util.List<AccessibilityNodeInfo> out){
  java.util.ArrayList<AccessibilityNodeInfo> all=new java.util.ArrayList<>();collect(root,all,0);
  String container=app.equals("youtube")?"results":app.equals("spotify")?"tracks_carousel_view":null;
  for(AccessibilityNodeInfo n:all){
   if(!n.isVisibleToUser()||!n.isEnabled())continue;
   String id=n.getViewIdResourceName();String cls=String.valueOf(n.getClassName());
   if(!app.equals("chrome")&&!app.equals("youtube")&&(id==null||!id.startsWith(packageFor(app)+":id/")))continue;
   boolean title=app.equals("youtube")&&((id!=null&&(id.endsWith(":id/video_title")||id.endsWith(":id/video_info")||id.endsWith(":id/video_metadata"))&&n.getText()!=null)||(n.getContentDescription()!=null&&n.isClickable()&&isYoutubeDescription(n.getContentDescription())))||
    app.equals("spotify")&&id!=null&&id.endsWith(":id/track_info_view_title")||
    app.equals("playstore")&&id!=null&&id.endsWith(":id/li_title")||
    app.equals("maps")&&id!=null&&(id.endsWith(":id/place_name")||id.endsWith(":id/title"))&&insideClass(n,"RecyclerView")||
    app.equals("chrome")&&n.isHeading()&&n.getText()!=null&&n.getText().length()>2;
   if(!title)continue;
   // YouTube accessibility rows may omit resource IDs and vary by app version.
   // The active root package is checked before candidate collection.
   boolean youtubeDescribed=app.equals("youtube")&&isYoutubeDescription(n.getContentDescription());
   if(container!=null&&!app.equals("youtube")&&!inside(n,container))continue;
   
   AccessibilityNodeInfo row=n;
   for(int j=0;j<4&&row!=null&&!row.isClickable();j++)row=row.getParent();
   if(row==null||!row.isClickable()||!row.isEnabled()||!row.isVisibleToUser())continue;
   if(app.equals("chrome")){
    if(!insideClass(n,"WebView"))continue;
    // A heading may itself expose ACTION_CLICK, or its enclosing link may.
    
    String t=normalized(n.getText());
    if(t.equals("search results")||t.equals("images")||t.equals("videos")||t.equals("news")||t.equals("people also ask")||t.equals("related searches"))continue;
   }
   if(row==root)continue;
   
   if(!out.contains(row))out.add(row);
  }
  if(app.equals("youtube"))java.util.Collections.sort(out,(a,b)->{android.graphics.Rect x=new android.graphics.Rect(),y=new android.graphics.Rect();a.getBoundsInScreen(x);b.getBoundsInScreen(y);int c=Integer.compare(x.top,y.top);return c!=0?c:Integer.compare(x.left,y.left);});
 }
 private AccessibilityNodeInfo chromeHeading(AccessibilityNodeInfo row){java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(row,nodes,0);for(AccessibilityNodeInfo n:nodes)if(n.isHeading()&&n.getText()!=null)return n;return null;}
 private boolean inside(AccessibilityNodeInfo n,String suffix){for(AccessibilityNodeInfo p=n;p!=null;p=p.getParent()){String id=p.getViewIdResourceName();if(id!=null&&id.endsWith(":id/"+suffix))return true;}return false;}
 private boolean insideClass(AccessibilityNodeInfo n,String cls){for(AccessibilityNodeInfo p=n;p!=null;p=p.getParent())if(String.valueOf(p.getClassName()).endsWith(cls))return true;return false;}
 private void collect(AccessibilityNodeInfo n,java.util.List<AccessibilityNodeInfo> out,int depth){if(n==null||depth>30||out.size()>1200)return;out.add(n);for(int i=0;i<n.getChildCount();i++)collect(n.getChild(i),out,depth+1);}

 public void onServiceConnected(){super.onServiceConnected();android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;setServiceInfo(info);active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){} public void onDestroy(){active=null;super.onDestroy();}
 public boolean control(String q){if(q.equals("back")||q.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);if(q.equals("home")||q.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);int a=q.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:q.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;return a!=0&&scroll(getRootInActiveWindow(),a,0);}
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}
}