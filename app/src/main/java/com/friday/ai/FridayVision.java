package com.friday.ai;
import android.app.*;import android.content.*;import android.os.*;import android.hardware.display.*;import android.media.*;import android.media.projection.*;import android.graphics.Bitmap;import java.io.*;import java.net.HttpURLConnection;import java.net.URL;
public class FridayVision extends Service {
 static volatile boolean active=false,paused=false;static volatile long requestedDurationMs=0;static volatile long framesCaptured=0;
 MediaProjection projection;VirtualDisplay display;ImageReader reader;Handler handler=new Handler(Looper.getMainLooper());Runnable timeout;android.os.PowerManager.WakeLock screenLock;static volatile long lastFrameSavedAt=0;
 static void report(String message){MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->{a.visionOn=active;a.reply(message);});}

 void refreshNotification(){
  Intent stop=new Intent(this,FridayVision.class).setAction("stop");PendingIntent pi=PendingIntent.getService(this,9,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Intent mic=new Intent(this,FridayVoice.class).setAction(FridayVoice.UNMUTE);PendingIntent micPi=PendingIntent.getService(this,10,mic,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"vision"):new Notification.Builder(this);
  Notification n=b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("FRIDAY screen session").setContentText(paused?"Screen capture paused":"Screen capture active").addAction(new Notification.Action.Builder(null,"Unmute mic",micPi).build()).addAction(new Notification.Action.Builder(null,"Stop",pi).build()).setOngoing(true).build();getSystemService(NotificationManager.class).notify(72,n);
 }
 void keepScreenAwake(long duration){
  try{android.os.PowerManager pm=(android.os.PowerManager)getSystemService(POWER_SERVICE);screenLock=pm.newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK|android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP,"FRIDAY:ScreenSession");screenLock.setReferenceCounted(false);if(duration>0)screenLock.acquire(duration+10000L);else screenLock.acquire();}catch(Exception e){report("Screen-awake lock unavailable: "+e.getClass().getSimpleName());}
 }
 void saveFrame(Image image){
  long now=System.currentTimeMillis();if(now-lastFrameSavedAt<5000)return;
  try{Image.Plane plane=image.getPlanes()[0];int width=image.getWidth(),height=image.getHeight(),rowPixels=plane.getRowStride()/plane.getPixelStride();Bitmap padded=Bitmap.createBitmap(rowPixels,height,Bitmap.Config.ARGB_8888);java.nio.ByteBuffer buffer=plane.getBuffer();buffer.rewind();padded.copyPixelsFromBuffer(buffer);Bitmap cropped=Bitmap.createBitmap(padded,0,0,width,height);padded.recycle();File file=new File(getFilesDir(),"latest_screen.jpg");try(FileOutputStream out=new FileOutputStream(file)){cropped.compress(Bitmap.CompressFormat.JPEG,72,out);out.flush();}cropped.recycle();lastFrameSavedAt=now;}catch(Exception ignored){}
 }
 public static boolean clearSavedFrame(Context context){File f=new File(context.getFilesDir(),"latest_screen.jpg");return !f.exists()||f.delete();}
 public static void analyzeLatest(java.util.function.Consumer<String> reply){
  MainActivity a=MainActivity.current;if(a==null){reply.accept("Open FRIDAY and connect Gemini first.");return;}String key=a.getPreferences(0).getString("gemini_key","");if(key.isEmpty()){reply.accept("Connect Gemini in FRIDAY AI settings to analyze the saved screen frame.");return;}
  File frame=new File(a.getFilesDir(),"latest_screen.jpg");if(!frame.isFile()||frame.length()<1000){reply.accept("No saved screen frame yet. Start a screen session and wait a few seconds.");return;}reply.accept("Sending the latest saved screen frame to Gemini…");
  new Thread(()->{HttpURLConnection c=null;String answer="Gemini screen analysis failed.";try{
   byte[] bytes;try(FileInputStream in=new FileInputStream(frame);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);bytes=out.toByteArray();}
   String encoded=android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP);org.json.JSONArray parts=new org.json.JSONArray().put(new org.json.JSONObject().put("text","Describe what is visibly on this Android screen. Identify the app, visible text and controls, and explain the current screen state. Do not claim to have clicked or changed anything. If text is unclear, say so."));parts.put(new org.json.JSONObject().put("inline_data",new org.json.JSONObject().put("mime_type","image/jpeg").put("data",encoded)));
   org.json.JSONObject body=new org.json.JSONObject().put("contents",new org.json.JSONArray().put(new org.json.JSONObject().put("parts",parts)));c=(HttpURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent").openConnection();c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("x-goog-api-key",key);c.setConnectTimeout(15000);c.setReadTimeout(45000);c.setDoOutput(true);try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes("UTF-8"));}
   int status=c.getResponseCode();InputStream stream=status>=200&&status<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream raw=new ByteArrayOutputStream();try(InputStream in=stream){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)raw.write(buf,0,n);}org.json.JSONObject json=new org.json.JSONObject(raw.toString("UTF-8"));
   if(status==200){org.json.JSONArray candidates=json.optJSONArray("candidates");if(candidates!=null&&candidates.length()>0){org.json.JSONArray outParts=candidates.getJSONObject(0).getJSONObject("content").optJSONArray("parts");StringBuilder out=new StringBuilder();if(outParts!=null)for(int i=0;i<outParts.length();i++)out.append(outParts.optJSONObject(i)==null?"":outParts.optJSONObject(i).optString("text",""));if(out.length()>0)answer=out.toString();}}
   else{org.json.JSONObject err=json.optJSONObject("error");answer="Gemini screen analysis failed (HTTP "+status+"): "+(err==null?"provider error":err.optString("message","provider error"));}
  }catch(Exception e){answer="Gemini screen analysis failed: "+e.getClass().getSimpleName();}finally{if(c!=null)c.disconnect();}final String result=answer;new Handler(Looper.getMainLooper()).post(()->{MainActivity current=MainActivity.current;if(current!=null)current.reply(result);else reply.accept(result);});}).start();
 }
 public int onStartCommand(Intent intent,int flags,int id){
  try{
   if(intent==null){stopSelf();return START_NOT_STICKY;}
   String action=intent.getAction();
   if("stop".equals(action)){stopSelf();return START_NOT_STICKY;}
   if("pause".equals(action)){if(active&&!paused){paused=true;if(display!=null)display.setSurface(null);refreshNotification();report("Screen session paused.");}return START_NOT_STICKY;}
   if("resume".equals(action)){if(active&&paused){paused=false;if(display!=null&&reader!=null)display.setSurface(reader.getSurface());refreshNotification();report("Screen session resumed.");}return START_NOT_STICKY;}
   if(Build.VERSION.SDK_INT>=26){NotificationChannel ch=new NotificationChannel("vision","Screen session",NotificationManager.IMPORTANCE_LOW);getSystemService(NotificationManager.class).createNotificationChannel(ch);}
   Intent stop=new Intent(this,FridayVision.class).setAction("stop");PendingIntent pi=PendingIntent.getService(this,9,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   Intent mic=new Intent(this,FridayVoice.class).setAction(FridayVoice.UNMUTE);PendingIntent micPi=PendingIntent.getService(this,10,mic,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
   Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,"vision"):new Notification.Builder(this);
   Notification n=b.setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("FRIDAY screen session").setContentText("Local screen capture active. Latest frame saved privately.").addAction(new Notification.Action.Builder(null,"Unmute mic",micPi).build()).addAction(new Notification.Action.Builder(null,"Stop",pi).build()).setOngoing(true).build();
   if(Build.VERSION.SDK_INT>=29)startForeground(72,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);else startForeground(72,n);
   if(projection!=null)return START_NOT_STICKY;
   Intent data=intent.getParcelableExtra("data");if(data==null){report("Screen capture permission data missing.");stopSelf();return START_NOT_STICKY;}
   MediaProjectionManager pm=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
   projection=pm.getMediaProjection(intent.getIntExtra("code",Activity.RESULT_OK),data);
   if(projection==null){report("Screen capture unavailable.");stopSelf();return START_NOT_STICKY;}
   active=true;paused=false;framesCaptured=0;long duration=intent.getLongExtra("duration_ms",0);keepScreenAwake(duration);report("Screen session active. Latest frame is saved locally every 5 seconds; say Analyze screen with AI to send it to Gemini.");
   projection.registerCallback(new MediaProjection.Callback(){public void onStop(){stopSelf();}},handler);
   android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
   reader=ImageReader.newInstance(dm.widthPixels,dm.heightPixels,android.graphics.PixelFormat.RGBA_8888,3);
   reader.setOnImageAvailableListener(r->{try(Image image=r.acquireLatestImage()){if(image!=null&&!paused){framesCaptured++;saveFrame(image);}}catch(Exception ignored){}},handler);
   display=projection.createVirtualDisplay("FRIDAY",dm.widthPixels,dm.heightPixels,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
   if(duration>0){timeout=()->{report("FRIDAY screen session time limit reached.");stopSelf();};handler.postDelayed(timeout,duration);}
  }catch(Exception e){report("Screen session failed: "+e.getClass().getSimpleName());stopSelf();}
  return START_NOT_STICKY;
 }
 public void onDestroy(){
  boolean was=active;active=false;paused=false;if(timeout!=null)handler.removeCallbacks(timeout);
  if(was)report("Screen session stopped. Frames captured: "+framesCaptured+". Latest frame remains saved privately on this device.");
  if(reader!=null)reader.setOnImageAvailableListener(null,null);
  if(display!=null){display.release();display=null;}if(reader!=null){reader.close();reader=null;}
  if(projection!=null){MediaProjection p=projection;projection=null;try{p.stop();}catch(Exception ignored){}}
  if(screenLock!=null&&screenLock.isHeld()){try{screenLock.release();}catch(Exception ignored){}screenLock=null;}
  MainActivity a=MainActivity.current;if(a!=null)a.runOnUiThread(()->{a.visionOn=false;a.setScreenKeepAwake(false);});
  super.onDestroy();
 }
 public IBinder onBind(Intent i){return null;}
}