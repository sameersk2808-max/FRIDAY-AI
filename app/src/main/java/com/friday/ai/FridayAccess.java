package com.friday.ai;
import android.accessibilityservice.AccessibilityService;import android.view.accessibility.*;
public class FridayAccess extends AccessibilityService {

 public static FridayAccess active;

 static boolean executeRankedSearch(android.content.Context ctx,String command,java.util.function.Consumer<String> reply){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:open\\s+)?(youtube|chrome|google|spotify|play\\s*store|maps)\\s+(?:and\\s+)?(?:search|find)(?:\\s+(?:for|about))?\\s+(.+?)\\s+(?:and\\s+)?(?:open|play)\\s+(?:the\\s+)?(first|1st|second|2nd|third|3rd)\\s+(result|video|link|song|app|place)$").matcher(command.trim());
  if(!m.matches()){
   java.util.regex.Matcher single=java.util.regex.Pattern.compile("(?i)^open (youtube|chrome|google|play\\s*store) and search(?: for)? (.+)$").matcher(command.trim());
   if(!single.matches())return searchInstalled(ctx,command,reply);
   String spokenApp=single.group(1).toLowerCase(java.util.Locale.ROOT);String term=single.group(2).trim();
   if(spokenApp.startsWith("play")){String url="market://search?q="+android.net.Uri.encode(term)+"&c=apps";try{ctx.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)).setPackage("com.android.vending").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));reply.accept("Opened Play Store search for "+term+".");}catch(Exception ex){reply.accept("Could not open Play Store search.");}return true;}
   String app=spokenApp.equals("youtube")?"youtube":"chrome";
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
  else if(app.equals("spotify"))i=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("spotify:search:"+e)).setPackage("com.spotify.music");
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
   if(token!=generation)return;
   if(ocrPending){if(android.os.SystemClock.uptimeMillis()>=end){generation++;ocrPending=false;diagnosticSummary="OCR timed out; no verified result.";done.accept(false);return;}handler.postDelayed(this,400);return;}
   if(ocrClicked){actionAccepted=true;ocrClicked=false;}
   AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root!=null)diagnosticSummary="screen="+root.getPackageName()+" expected="+pkg; if(root!=null&&pkg.contentEquals(root.getPackageName())){
    if(app.equals("chrome")){latestAddress=address(root);if(!actionAccepted&&!latestAddress.isEmpty())beforeAddress=latestAddress;}
    if(!actionAccepted)samplePixels();
    if(actionAccepted){latestScreen=app+" root="+root.getClassName()+"; "+pixelSummary;if(verifyDestination(root,app,term)){diagnosticSummary=app.equals("youtube")&&expectedTitle.isEmpty()?"YouTube player screen opened; title and playback not verified":"Verified matching destination title in "+app+" after result "+rank;generation++;done.accept(true);return;}}
    else if(clickFirst(root,app,term,rank,last,stable,attempts,firstYoutubeTitle,youtubeScrolls)){actionAccepted=true;}
    else if(app.equals("youtube")&&rank==1&&attempts[0]==0&&!ocrAttempted&&android.os.SystemClock.uptimeMillis()+8000<end&&android.os.SystemClock.uptimeMillis()>=end-16000){ocrAttempted=true;tryYoutubeOcr(token);}
   }
   if(android.os.SystemClock.uptimeMillis()>=end){diagnosticSummary=actionAccepted?"Click accepted but destination not verified in "+app+"; addressChanged="+(!beforeAddress.isEmpty()&&!latestAddress.isEmpty()&&!beforeAddress.equals(latestAddress))+"; "+latestScreen:"No verified result row in "+app+"; no click after repeated checks; "+diagnosticSummary; diagnostic(app+" timeout");generation++;done.accept(false);return;}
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

 public static volatile boolean dictationMode=false;
 public static boolean insertText(android.content.Context context,String text,java.util.function.Consumer<String> reply){
  if(text==null||text.isEmpty()){reply.accept("There is no text to enter.");return false;}
  FridayAccess service=active;if(service==null){reply.accept("Enable FRIDAY Accessibility before typing.");return false;}
  AccessibilityNodeInfo root=service.getRootInActiveWindow();if(root==null){reply.accept("No active app text field found.");return false;}
  AccessibilityNodeInfo field=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
  if(field==null||!field.isEditable()||!field.isVisibleToUser()||!field.isEnabled()){reply.accept("Focus a text field first.");return false;}
  if(field.isPassword()){reply.accept("For privacy, FRIDAY will not type into password fields.");return false;}
  android.os.Bundle args=new android.os.Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);
  boolean ok=field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
  if(!ok){android.content.ClipboardManager clipboard=(android.content.ClipboardManager)context.getSystemService(android.content.Context.CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("FRIDAY text",text));ok=field.performAction(AccessibilityNodeInfo.ACTION_PASTE);}
  if(ok){reply.accept("Text entered.");return true;}
  reply.accept("This app does not allow FRIDAY to insert text here.");return false;
 }
 public String readVisibleText(String expectedPackage,int maxChars){
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null||root.getPackageName()==null||!expectedPackage.contentEquals(root.getPackageName()))return "";
  StringBuilder out=new StringBuilder();
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();
  collect(root,nodes,0);
  java.util.HashSet<String> seen=new java.util.HashSet<>();
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser())continue;
   CharSequence value=n.getText();if(value==null||value.length()==0)value=n.getContentDescription();
   if(value==null)continue;
   String s=value.toString().replaceAll("\\s+"," ").trim();
   if(s.length()<2||!seen.add(s))continue;
   if(out.length()>0)out.append("\\n");
   if(out.length()+s.length()>maxChars){out.append(s,0,Math.max(0,maxChars-out.length()));break;}
   out.append(s);
  }
  return out.toString();
 }
 public void onServiceConnected(){super.onServiceConnected();android.accessibilityservice.AccessibilityServiceInfo info=getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;setServiceInfo(info);active=this;} public void onAccessibilityEvent(AccessibilityEvent e){} public void onInterrupt(){generation++;handler.removeCallbacksAndMessages(null);} public void onDestroy(){generation++;handler.removeCallbacksAndMessages(null);if(active==this)active=null;super.onDestroy();}

 public boolean socialGesture(String expectedPackage,String direction){
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null||root.getPackageName()==null||!expectedPackage.contentEquals(root.getPackageName()))return false;
  android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
  float x=dm.widthPixels*0.5f;
  boolean next="next".equals(direction);
  float y1=dm.heightPixels*(next?0.80f:0.28f),y2=dm.heightPixels*(next?0.25f:0.78f);
  android.graphics.Path path=new android.graphics.Path();path.moveTo(x,y1);path.lineTo(x,y2);
  return dispatchGesture(new android.accessibilityservice.GestureDescription.Builder().addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path,0,360)).build(),null,null);
 }
 public boolean socialClick(String expectedPackage,String action){
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null||root.getPackageName()==null||!expectedPackage.contentEquals(root.getPackageName()))return false;
  java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(root,nodes,0);
  java.util.ArrayList<AccessibilityNodeInfo> matches=new java.util.ArrayList<>();
  for(AccessibilityNodeInfo n:nodes){
   if(!n.isVisibleToUser()||!n.isEnabled())continue;
   String label=normalized(n.getContentDescription());
   if(label.isEmpty())label=normalized(n.getText());
   boolean match=false;
   if("like".equals(action))match=label.equals("like")||label.equals("like this post")||label.equals("like this video");
   else if("save".equals(action))match=label.equals("save")||label.equals("save this post")||label.equals("save video")||label.equals("add to saved");
   else if("comment".equals(action))match=label.equals("comment")||label.equals("view comments")||label.equals("view all comments");
   else if("pause".equals(action))match=label.equals("pause")||label.equals("pause video");
   else if("play".equals(action))match=label.equals("play")||label.equals("play video");
   if(!match)continue;
   AccessibilityNodeInfo target=n;
   for(int depth=0;depth<4&&target!=null&&!target.isClickable();depth++)target=target.getParent();
   if(target!=null&&target.isClickable()&&target.isVisibleToUser()&&!matches.contains(target))matches.add(target);
  }
  if(matches.size()!=1)return false;
  return matches.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
 }
 public void copyFirstInstagramReelLink(java.util.function.Consumer<String> reply){
  final int token=++generation;final long deadline=android.os.SystemClock.uptimeMillis()+25000L;
  handler.postDelayed(new Runnable(){int stage=0;boolean clickedReel=false;public void run(){
   if(token!=generation)return;
   AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root==null||root.getPackageName()==null||!"com.instagram.android".contentEquals(root.getPackageName())){
    if(android.os.SystemClock.uptimeMillis()>=deadline){reply.accept("Instagram screen not available. No link copied.");return;}
    handler.postDelayed(this,500);return;
   }
   java.util.ArrayList<AccessibilityNodeInfo> nodes=new java.util.ArrayList<>();collect(root,nodes,0);
   if(stage==0){
    java.util.ArrayList<AccessibilityNodeInfo> reels=new java.util.ArrayList<>();
    for(AccessibilityNodeInfo n:nodes){if(!n.isVisibleToUser()||!n.isEnabled())continue;String label=(String.valueOf(n.getContentDescription())+" "+String.valueOf(n.getText())).toLowerCase(java.util.Locale.ROOT);if(!label.matches("(?s).*\\breel\\b.*"))continue;AccessibilityNodeInfo target=n;for(int d=0;d<5&&target!=null&&!target.isClickable();d++)target=target.getParent();if(target!=null&&target.isClickable()&&target.isVisibleToUser()&&!reels.contains(target))reels.add(target);}
    if(!reels.isEmpty()){java.util.Collections.sort(reels,(x,y)->{android.graphics.Rect bx=new android.graphics.Rect(),by=new android.graphics.Rect();x.getBoundsInScreen(bx);y.getBoundsInScreen(by);return Integer.compare(bx.top,by.top);});if(reels.size()==1||reels.size()>1){clickedReel=reels.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);if(clickedReel)stage=1;}}
   }else if(stage==1){
    java.util.ArrayList<AccessibilityNodeInfo> share=new java.util.ArrayList<>();
    for(AccessibilityNodeInfo n:nodes){if(!n.isVisibleToUser()||!n.isEnabled())continue;String label=(String.valueOf(n.getContentDescription())+" "+String.valueOf(n.getText())).trim().toLowerCase(java.util.Locale.ROOT);if(label.equals("share")||label.equals("share reel")||label.equals("send")){AccessibilityNodeInfo target=n;for(int d=0;d<5&&target!=null&&!target.isClickable();d++)target=target.getParent();if(target!=null&&target.isClickable()&&target.isVisibleToUser()&&!share.contains(target))share.add(target);}}
    if(share.size()==1&&share.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK))stage=2;
   }else if(stage==2){
    java.util.ArrayList<AccessibilityNodeInfo> copy=new java.util.ArrayList<>();
    for(AccessibilityNodeInfo n:nodes){if(!n.isVisibleToUser()||!n.isEnabled())continue;String label=(String.valueOf(n.getContentDescription())+" "+String.valueOf(n.getText())).trim().toLowerCase(java.util.Locale.ROOT);if(label.equals("copy link")||label.equals("copy url")){AccessibilityNodeInfo target=n;for(int d=0;d<5&&target!=null&&!target.isClickable();d++)target=target.getParent();if(target!=null&&target.isClickable()&&target.isVisibleToUser()&&!copy.contains(target))copy.add(target);}}
    if(copy.size()==1&&copy.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK)){stage=3;handler.postDelayed(()->{if(token!=generation)return;try{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);android.content.ClipData clip=cm==null?null:cm.getPrimaryClip();String value=clip!=null&&clip.getItemCount()>0?String.valueOf(clip.getItemAt(0).coerceToText(FridayAccess.this)):"";if(value.matches("(?i)^https?://(?:www\\.)?instagram\\.com/(?:reel|reels)/.+"))reply.accept("First visible Reel link copied and verified in clipboard.");else reply.accept("Instagram's Copy link option was selected, but clipboard verification failed. Check the clipboard; no link was confirmed.");}catch(Exception e){reply.accept("Copy link was selected, but FRIDAY could not verify the clipboard.");}},700);return;}
   }
   if(android.os.SystemClock.uptimeMillis()>=deadline){reply.accept(stage==0?"Could not identify a visible Reel safely. No link copied.":stage==1?"Reel opened, but its Share control was not uniquely identified. No link copied.": "Share menu opened, but Copy link was not uniquely identified. No link copied.");return;}
   handler.postDelayed(this,450);
  }},900);
 }
 public boolean control(String q){
  String v=q==null?"":q.toLowerCase(java.util.Locale.ROOT).trim().replaceAll("\\s+"," ");
  if(v.matches("open notifications|show notifications|notifications"))return performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
  if(v.matches("open quick settings|show quick settings|quick settings|open quick panel|show quick panel|control center"))return performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
  if(v.matches("open recent apps|show recent apps|recent apps"))return performGlobalAction(GLOBAL_ACTION_RECENTS);
  if(v.equals("back")||v.equals("go back"))return performGlobalAction(GLOBAL_ACTION_BACK);
  if(v.equals("home")||v.equals("go home"))return performGlobalAction(GLOBAL_ACTION_HOME);
  int action=v.equals("scroll down")?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:v.equals("scroll up")?AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD:0;
  if(action==0)return false;
  if(scroll(getRootInActiveWindow(),action,0))return true;
  android.util.DisplayMetrics dm=getResources().getDisplayMetrics();float x=dm.widthPixels*0.5f,y1=dm.heightPixels*(v.equals("scroll down")?0.78f:0.30f),y2=dm.heightPixels*(v.equals("scroll down")?0.28f:0.78f);
  android.graphics.Path path=new android.graphics.Path();path.moveTo(x,y1);path.lineTo(x,y2);
  return dispatchGesture(new android.accessibilityservice.GestureDescription.Builder().addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path,0,380)).build(),null,null);
 }
 private boolean scroll(AccessibilityNodeInfo n,int a,int d){if(n==null||d>30)return false;if(n.isScrollable()&&n.isEnabled()&&n.isVisibleToUser()&&n.performAction(a))return true;for(int i=0;i<n.getChildCount();i++)if(scroll(n.getChild(i),a,d+1))return true;return false;}
}
